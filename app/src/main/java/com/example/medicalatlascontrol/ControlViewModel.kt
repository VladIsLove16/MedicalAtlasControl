package com.example.medicalatlascontrol

import android.app.Application
import android.net.Uri
import com.example.medicalatlascontrol.data.*
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.Observer
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.example.medicalatlascontrol.network.*
import com.example.medicalatlascontrol.domain.*
import java.util.concurrent.Executors

enum class Screen { Connect, Catalog, Detail, Remote, Journal, Settings, Performance }
private class PairingStorageError(cause: Exception) : Exception(cause)
data class CommandRecord(val event: ScenarioEvent, val scenario: String, val time: Long,
                         val ok: Boolean, val demo: Boolean = true) {
    val resultLabel: String get() = if (demo) {
        if (ok) "Демо: принято" else "Демо: ошибка"
    } else {
        if (ok) "Unity: подтверждено" else "Unity: не подтверждено"
    }
}
data class ControlState(
    val screen: Screen = Screen.Connect,
    val ip: String = "",
    val port: String = "8080",
    val connected: Boolean = false,
    val demo: Boolean = false,
    val busy: Boolean = false,
    val roomName: String = "",
    val roomId: String? = null,
    val discovery: DiscoverySnapshot = DiscoverySnapshot(),
    val endpoint: RoomEndpoint? = null,
    val catalog: List<Scenario> = emptyList(),
    val selected: Scenario? = null,
    val active: Scenario? = null,
    val run: RunState = RunState.Ready,
    val favorites: Set<String> = emptySet(),
    val marks: List<MarkRow> = emptyList(),
    val cachedAt: Long? = null,
    val offline: Boolean = false,
    val query: String = "",
    val onlyFavorites: Boolean = false,
    val records: List<CommandRecord> = emptyList(),
    val notice: String = "",
    val pending: ScenarioEvent? = null,
    val note: String = "",
    val failNext: Boolean = false
)

internal fun ControlState.withCatalog(items: List<Scenario>, updatedAt: Long): ControlState {
    val byId = items.associateBy { it.id }
    val detail = byId[selected?.id]
    val current = byId[active?.id]
    // Keep the station's order for existing cards. Room relations have no defined order.
    val previousIds = catalog.mapTo(mutableSetOf()) { it.id }
    val ordered = catalog.mapNotNull { byId[it.id] } + items.filterNot { it.id in previousIds }
    return copy(catalog = ordered, cachedAt = updatedAt, selected = detail, active = current,
        pending = pending.takeIf { current == active && current != null },
        screen = if (screen == Screen.Detail && detail == null) Screen.Catalog else screen)
}

class ControlViewModel(application: Application) : AndroidViewModel(application) {
    var state by mutableStateOf(ControlState())
        private set
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var closed = false
    private var foreground = false
    private var api: AtlasApi? = null
    private val store = AtlasStore(application)
    private val photos = PhotoFiles(application)
    private var scope = "demo"
    private var syncTarget: CatalogTarget? = null
    private val workManager = WorkManager.getInstance(application)
    private val syncInfo = workManager.getWorkInfosForUniqueWorkLiveData(CatalogSyncWorker.NOW)
    private var observedSyncId: java.util.UUID? = null
    private var catalogJob: Job? = null

    // Both one-time and periodic workers commit rows and metadata in one transaction.
    private fun observeCatalog(key: String) {
        catalogJob?.cancel()
        catalogJob = viewModelScope.launch {
            store.observeCatalog(key).filterNotNull()
                .map { cache -> cache.meta.updatedAt to cache.rows.map { it.scenario() } }
                .flowOn(Dispatchers.Default)
                .collect { (time, items) ->
                    if (scope == key && !closed) state = state.withCatalog(items, time)
                }
        }
    }

    private fun stopObservingCatalog() {
        catalogJob?.cancel()
        catalogJob = null
        observedSyncId = null
    }
    private val syncObserver = Observer<List<WorkInfo>> { infos ->
        val completed = infos?.firstOrNull { it.id == observedSyncId && it.state.isFinished }
        if (completed != null) {
            observedSyncId = null
            if (!state.busy && syncTarget?.scope == scope) {
                val updated = completed.state == WorkInfo.State.SUCCEEDED &&
                    completed.outputData.getBoolean("updated", false)
                state = state.copy(notice = if (updated) "Фоновое обновление завершено."
                    else "Ошибка: фоновое обновление не выполнено. Сохранённый каталог не удалён.")
            }
        }
    }
    init { syncInfo.observeForever(syncObserver) }
    private var pendingPhoto: Triple<String, String, Uri>? = null

    private fun applyLocal(snapshot: LocalSnapshot, loadNote: Boolean = true) {
        state = state.copy(favorites = snapshot.marks.filter { it.favorite }.map { it.scenarioId }.toSet(),
            marks = snapshot.marks, records = snapshot.records,
            note = if (loadNote) snapshot.note else state.note,
            cachedAt = if (loadNote || state.demo) snapshot.meta?.updatedAt else state.cachedAt)
    }
    private fun local(action: () -> Unit, message: String = "") {
        val key = scope
        work(task = { action(); store.snapshot(key) }) { result ->
            result.onSuccess { applyLocal(it, false); state = state.copy(notice = message) }
                .onFailure { state = state.copy(notice = "Ошибка локального хранилища.") }
        }
    }
    fun toggleReview(id: String) { val key = scope; local({ store.toggleReview(key, id) }) }
    fun attachPhoto(id: String, uri: Uri) {
        val key = scope
        if (state.busy) { pendingPhoto = Triple(key, id, uri); return }
        local({
            val name = photos.import(uri)
            try { photos.delete(store.photo(key, id, name)) }
            catch (e: Exception) { photos.delete(name); throw e }
        }, "Фото сохранено на устройстве.")
    }
    fun removePhoto(id: String) { val key = scope; local({ photos.delete(store.photo(key, id, null)) }) }
    fun openCache() {
        if (state.busy) return
        work(task = { store.latestRemote()?.let { it.scope to store.snapshot(it.scope) } }) { result ->
            result.onSuccess { data ->
                if (data == null) { state = state.copy(notice = "Сохранённого сетевого каталога пока нет."); return@onSuccess }
                scope = data.first
                api = null
                // Viewing the cached catalog does not cancel scheduled background work.
                syncTarget = null
                state = state.copy(screen = Screen.Catalog, offline = true, demo = false, connected = false,
                    roomId = null, roomName = data.second.meta?.name.orEmpty(), catalog = data.second.catalog,
                    active = null, selected = null, run = RunState.Ready, query = "", onlyFavorites = false)
                applyLocal(data.second)
                observeCatalog(scope)
                syncDiscovery()
            }.onFailure { state = state.copy(notice = "Ошибка чтения кэша.") }
        }
    }
    fun syncNow() {
        val target = syncTarget ?: return
        if (target.scope != scope) return
        observedSyncId = CatalogSyncWorker.now(getApplication(), target)
        state = state.copy(notice = "Фоновое обновление поставлено в очередь.")
    }
    private val roomDiscovery = RoomDiscovery(application,
        onSnapshot = { snapshot ->
            val selected = state.endpoint
            state = state.copy(discovery = snapshot,
                endpoint = if (!state.busy && state.screen == Screen.Connect &&
                    selected != null && selected.name != MANUAL_ROOM &&
                    snapshot.searching && snapshot.rooms.none { it.name == selected.name }) null else selected)
        },
        onResolved = { endpoint ->
            if (!state.busy && state.screen == Screen.Connect) {
                state = state.copy(endpoint = endpoint, ip = endpoint.host,
                    port = endpoint.port.toString(), notice = "")
            }
        })

    fun setForeground(value: Boolean) {
        foreground = value
        syncDiscovery()
        if (value && state.roomId != null && !state.demo && !state.busy) refreshCatalog()
    }
    private fun syncDiscovery() {
        if (foreground && state.screen == Screen.Connect) roomDiscovery.start()
        else roomDiscovery.stop()
    }
    fun navigate(screen: Screen) {
        if (state.busy && screen == Screen.Connect) return
        Log.d("AtlasNavigation", state.screen.name + " -> " + screen.name)
        state = state.copy(screen = screen, notice = if (!state.connected && state.roomId != null)
            state.notice else "", pending = null)
        syncDiscovery()
    }
    fun refreshRooms() {
        if (state.busy) return
        state = state.copy(endpoint = null, notice = "")
        if (foreground && state.screen == Screen.Connect) roomDiscovery.refresh()
    }
    fun chooseRoom(name: String) {
        if (state.busy) return
        state = state.copy(endpoint = null, notice = "")
        roomDiscovery.select(name)
    }
    fun useManualAddress() {
        if (state.busy) return
        if (!ScenarioRules.validEndpoint(state.ip.trim(), state.port.trim())) {
            state = state.copy(notice = "Ошибка: проверьте IP-адрес и порт.")
            return
        }
        state = state.copy(endpoint = RoomEndpoint(MANUAL_ROOM, state.ip.trim(), state.port.trim().toInt()),
            notice = "")
    }

    private fun <T> work(task: () -> T, done: (Result<T>) -> Unit) {
        if (closed || state.busy) return
        state = state.copy(busy = true, pending = null, notice = "")
        worker.execute {
            val result = runCatching(task)
            main.post {
                if (!closed) {
                    state = state.copy(busy = false)
                    done(result)
                    if (!state.busy) {
                        val photo = pendingPhoto
                        pendingPhoto = null
                        if (photo != null && photo.first == scope) attachPhoto(photo.second, photo.third)
                    }
                }
            }
        }
    }

    private fun errorText(error: Throwable): String = when {
        error is AtlasHttpError && error.code == 401 -> "Неверный код доступа."
        error is AtlasHttpError && error.code == 429 -> "Слишком много попыток. Попробуйте позже."
        error is AtlasHttpError && error.code == 409 -> "Состояние комнаты изменилось."
        error is AtlasHttpError -> "Станция вернула HTTP " + error.code + "."
        error is PairingStorageError -> "Станция ответила, но не удалось сохранить каталог."
        error is AtlasTransportError -> {
            val route = when (error.route) { "status" -> "статус"; "scenarios" -> "каталог"; else -> "команда" }
            val step = when (error.phase) {
                "response headers" -> "ожидание ответа"
                "response body" -> "чтение ответа"
                "send body" -> "отправка команды"
                else -> "соединение"
            }
            val reason = if (error.cause is java.net.SocketTimeoutException) "Истекло время ожидания" else "Сбой сетевого обмена"
            "$reason ($route, $step)."
        }
        error is IllegalArgumentException || error is org.json.JSONException ->
            "Некорректный адрес или несовместимый ответ станции."
        else -> "Нет ответа от станции. Проверьте локальную сеть."
    }

    fun pair(code: String) {
        val endpoint = state.endpoint ?: return
        if (state.busy || state.discovery.resolving != null || state.screen != Screen.Connect) return
        if ((getApplication<Application>().applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) {
            state = state.copy(notice = "Ошибка: локальный HTTP разрешён только в отладочной сборке.")
            return
        }
        if (code.length != 6 || code.any { it !in '0'..'9' }) {
            state = state.copy(notice = "Ошибка: введите шесть цифр кода комнаты.")
            return
        }
        Log.i("AtlasPair", "Pairing started: ${endpoint.host}:${endpoint.port}")
        work(task = {
            val client = AtlasApi(endpoint, code)
            val data = client.load()
            val key = "lan:" + endpoint.host + ":" + endpoint.port
            Log.i("AtlasPair", "HTTP status and catalog received; saving local catalog")
            val local = try {
                store.saveCatalog(key, data.status.roomName, data.scenarios)
                store.snapshot(key)
            } catch (e: Exception) {
                Log.w("AtlasPair", "Local catalog failure: ${e.javaClass.simpleName}")
                throw PairingStorageError(e)
            }
            Triple(client, data, key to local)
        }) { result ->
            result.onSuccess { (client, data, localData) ->
                Log.i("AtlasPair", "Pairing succeeded; catalog size=${data.scenarios.size}")
                scope = localData.first
                val target = CatalogTarget(endpoint.host, endpoint.port, data.status.roomId, data.status.roomName)
                syncTarget = target
                CatalogSyncWorker.cancel(getApplication())
                CatalogSyncWorker.schedule(getApplication(), target)
                api = client
                state = state.copy(connected = true, demo = false, offline = false, screen = Screen.Catalog,
                    roomName = data.status.roomName, roomId = data.status.roomId, catalog = data.scenarios,
                    selected = null, active = data.scenarios.find { it.id == data.status.activeScenarioId },
                    run = data.status.state, records = emptyList(), note = "", query = "",
                    onlyFavorites = false, failNext = false, notice = "")
                applyLocal(localData.second)
                observeCatalog(scope)
                syncDiscovery()
            }.onFailure { error ->
                Log.w("AtlasPair", "Pairing failed: ${error.javaClass.simpleName}" +
                    if (error is AtlasHttpError) " HTTP ${error.code}" else "")
                api = null
                state = state.copy(connected = false, notice = "Ошибка: " + errorText(error))
            }
        }
    }

    override fun onCleared() {
        closed = true
        stopObservingCatalog()
        syncInfo.removeObserver(syncObserver)
        api = null
        roomDiscovery.close()
        worker.shutdownNow()
        main.removeCallbacksAndMessages(null)
        super.onCleared()
    }
    companion object { const val MANUAL_ROOM = "Ручное подключение" }
    fun setIp(value: String) { if (!state.busy) state = state.copy(ip = value, endpoint = null) }
    fun setPort(value: String) { if (!state.busy) state = state.copy(port = value, endpoint = null) }
    fun search(value: String) { state = state.copy(query = value) }
    fun favoritesOnly(value: Boolean) { state = state.copy(onlyFavorites = value) }
    fun toggleFavorite(id: String) { val key = scope; local({ store.toggleFavorite(key, id) }) }
    fun connectDemo() {
        if (state.busy) return
        stopObservingCatalog()
        api = null
        syncTarget = null
        CatalogSyncWorker.cancel(getApplication())
        work(task = { store.saveCatalog("demo", "Демонстрация", demoScenarios); store.snapshot("demo") }) { result ->
            result.onSuccess {
                scope = "demo"
                state = state.copy(connected = true, demo = true, offline = false, screen = Screen.Catalog,
                    notice = "", endpoint = null, roomId = null, roomName = "", catalog = demoScenarios,
                    active = null, selected = null, run = RunState.Ready,
                    query = "", onlyFavorites = false, failNext = false)
                applyLocal(it)
                syncDiscovery()
            }.onFailure { state = state.copy(notice = "Ошибка открытия демонстрационного каталога.") }
        }
    }
    fun disconnect() {
        if (state.busy) return
        stopObservingCatalog()
        api = null
        syncTarget = null
        CatalogSyncWorker.cancel(getApplication())
        state = state.copy(connected = false, demo = false, offline = false, pending = null, roomId = null,
            roomName = "", endpoint = null, active = null, selected = null, run = RunState.Ready,
            catalog = emptyList(), screen = Screen.Connect, notice = "")
        syncDiscovery()
    }
    fun detail(scenario: Scenario) {
        if (!state.busy) state = state.copy(selected = scenario, screen = Screen.Detail, notice = "")
    }
    fun prepare() {
        if (state.busy) return
        val s = state.selected ?: return
        if (state.run in listOf(RunState.Running, RunState.Paused) && state.active?.id != s.id) {
            state = state.copy(screen = Screen.Remote, notice = "Сначала завершите текущую сессию.")
            return
        }
        state = state.copy(active = s, screen = Screen.Remote, notice = "",
            run = if (state.demo && state.run == RunState.Finished) RunState.Ready else state.run)
    }
    fun refreshCatalog() {
        if (state.busy) return
        if (state.demo) {
            local({ store.saveCatalog("demo", "Демонстрация", demoScenarios) }, "Демонстрационный каталог обновлён.")
            return
        }
        val client = api ?: return
        val roomId = state.roomId ?: return
        val key = scope
        work(task = {
            val data = client.load(roomId)
            store.saveCatalog(key, data.status.roomName, data.scenarios)
            data to store.snapshot(key)
        }) { result ->
            result.onSuccess { (data, saved) ->
                applyLocal(saved, false)
                val active = data.scenarios.find { it.id == data.status.activeScenarioId }
                val prepared = data.scenarios.find { it.id == state.active?.id }
                state = state.copy(connected = true, catalog = data.scenarios,
                    roomName = data.status.roomName, run = data.status.state,
                    active = active ?: prepared,
                    selected = data.scenarios.find { it.id == state.selected?.id },
                    screen = if (state.screen == Screen.Detail &&
                        data.scenarios.none { it.id == state.selected?.id }) Screen.Catalog else state.screen,
                    notice = "Состояние и каталог обновлены.")
            }.onFailure { error ->
                state = state.copy(connected = false, pending = null,
                    notice = "Ошибка: " + errorText(error) + " Команды заблокированы; обновите связь или выберите комнату снова.")
            }
        }
    }
    fun request(event: ScenarioEvent) {
        if (state.busy || !ScenarioRules.allowed(state.run, state.active, state.connected, event)) return
        if (event.requiresConfirmation) state = state.copy(pending = event) else send(event)
    }
    fun confirm() { val e = state.pending ?: return; cancel(); send(e) }
    fun cancel() { state = state.copy(pending = null) }

    private fun send(event: ScenarioEvent) {
        val scenario = state.active ?: return
        if (state.busy || !ScenarioRules.allowed(state.run, scenario, state.connected, event)) return
        if (state.demo) {
            val ok = !state.failNext
            val record = CommandRecord(event, scenario.title, System.currentTimeMillis(), ok)
            state = state.copy(run = if (ok) ScenarioRules.next(state.run, event) else state.run,
                failNext = false)
            val key = scope
            local({ store.log(key, record) }, if (ok) "Демо: команда принята локально."
                else "Ошибка: имитация отсутствия подтверждения.")
            return
        }
        val client = api ?: return
        val roomId = state.roomId ?: return
        val previous = state.run
        val key = scope
        work(task = {
            val reply = runCatching { client.command(roomId, scenario.id, event, previous) }
            val record = CommandRecord(event, scenario.title, System.currentTimeMillis(), reply.isSuccess, demo = false)
            val saved = runCatching { store.log(key, record); store.snapshot(key) }
            reply to saved
        }) { combined ->
            val (result, saved) = combined.getOrElse {
                state = state.copy(connected = false, notice = "Ошибка: результат неизвестен. Обновите состояние.")
                return@work
            }
            saved.onSuccess { applyLocal(it, false) }
            result.onSuccess { ack ->
                state = state.copy(run = ack.state, notice = if (saved.isSuccess) "Команда подтверждена Unity." else "Команда подтверждена Unity, но запись журнала не сохранена.")
            }.onFailure { error ->
                state = state.copy(connected = false,
                    notice = "Ошибка: " + errorText(error) +
                        " Выполнение команды не подтверждено. Обновите состояние; не повторяйте команду вслепую.")
            }
        }
    }
    fun toggleFailure() { if (state.demo) state = state.copy(failNext = !state.failNext) }
    fun note(value: String) { state = state.copy(note = value.take(2048)) }
    fun saveNote() { val key = scope; val text = state.note; local({ store.note(key, text) }, "Заметка сохранена.") }
    fun clearJournal() { val key = scope; local({ store.clear(key) }, "Журнал очищен.") }
}
