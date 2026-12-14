package com.example.medicalatlascontrol

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.example.medicalatlascontrol.network.*
import com.example.medicalatlascontrol.domain.*
import java.util.concurrent.Executors

enum class Screen { Connect, Catalog, Detail, Remote, Journal, Settings }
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
    val query: String = "",
    val onlyFavorites: Boolean = false,
    val records: List<CommandRecord> = emptyList(),
    val notice: String = "",
    val pending: ScenarioEvent? = null,
    val note: String = "",
    val failNext: Boolean = false
)

class ControlViewModel(application: Application) : AndroidViewModel(application) {
    var state by mutableStateOf(ControlState())
        private set
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var closed = false
    private var foreground = false
    private var api: AtlasApi? = null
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
        if (value && state.connected && !state.demo && !state.busy) refreshCatalog()
    }
    private fun syncDiscovery() {
        if (foreground && state.screen == Screen.Connect) roomDiscovery.start()
        else roomDiscovery.stop()
    }
    fun navigate(screen: Screen) {
        if (state.busy && screen == Screen.Connect) return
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
                }
            }
        }
    }

    private fun errorText(error: Throwable): String = when {
        error is AtlasHttpError && error.code == 401 -> "Неверный код доступа."
        error is AtlasHttpError && error.code == 429 -> "Слишком много попыток. Попробуйте позже."
        error is AtlasHttpError && error.code == 409 -> "Состояние комнаты изменилось."
        error is AtlasHttpError -> "Станция вернула HTTP " + error.code + "."
        error is IllegalArgumentException || error is org.json.JSONException ->
            "Некорректный адрес или несовместимый ответ станции."
        else -> "Нет ответа от станции. Проверьте локальную сеть."
    }

    fun pair(code: String) {
        val endpoint = state.endpoint ?: return
        if (state.busy || state.discovery.resolving != null || state.screen != Screen.Connect) return
        if (code.length != 6 || code.any { it !in '0'..'9' }) {
            state = state.copy(notice = "Ошибка: введите шесть цифр кода комнаты.")
            return
        }
        work(task = {
            val client = AtlasApi(endpoint, code)
            client to client.load()
        }) { result ->
            result.onSuccess { (client, data) ->
                api = client
                state = state.copy(connected = true, demo = false, screen = Screen.Catalog,
                    roomName = data.status.roomName, roomId = data.status.roomId, catalog = data.scenarios,
                    selected = null, active = data.scenarios.find { it.id == data.status.activeScenarioId },
                    run = data.status.state, records = emptyList(), note = "", query = "",
                    onlyFavorites = false, failNext = false, notice = "")
                syncDiscovery()
            }.onFailure { error ->
                api = null
                state = state.copy(connected = false, notice = "Ошибка: " + errorText(error))
            }
        }
    }

    override fun onCleared() {
        closed = true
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
    fun toggleFavorite(id: String) {
        val f = state.favorites
        state = state.copy(favorites = if (id in f) f - id else f + id)
    }
    fun connectDemo() {
        if (state.busy) return
        api = null
        state = state.copy(connected = true, demo = true, screen = Screen.Catalog,
            notice = "", endpoint = null, roomId = null, roomName = "", catalog = demoScenarios,
            active = null, selected = null, run = RunState.Ready, records = emptyList(),
            note = "", query = "", onlyFavorites = false, failNext = false)
        syncDiscovery()
    }
    fun disconnect() {
        if (state.busy) return
        api = null
        state = state.copy(connected = false, demo = false, pending = null, roomId = null,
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
            state = state.copy(notice = "Демонстрационный каталог обновлён локально.")
            return
        }
        val client = api ?: return
        val roomId = state.roomId ?: return
        work(task = { client.load(roomId) }) { result ->
            result.onSuccess { data ->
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
            state = state.copy(records = (listOf(record) + state.records).take(100),
                run = if (ok) ScenarioRules.next(state.run, event) else state.run,
                failNext = false, notice = if (ok) "Демо: команда принята локально."
                else "Ошибка: имитация отсутствия подтверждения.")
            return
        }
        val client = api ?: return
        val roomId = state.roomId ?: return
        val previous = state.run
        work(task = { client.command(roomId, scenario.id, event, previous) }) { result ->
            val record = CommandRecord(event, scenario.title, System.currentTimeMillis(),
                result.isSuccess, demo = false)
            state = state.copy(records = (listOf(record) + state.records).take(100))
            result.onSuccess { ack ->
                state = state.copy(run = ack.state, notice = "Команда подтверждена Unity.")
            }.onFailure { error ->
                state = state.copy(connected = false,
                    notice = "Ошибка: " + errorText(error) +
                        " Выполнение команды не подтверждено. Обновите состояние; не повторяйте команду вслепую.")
            }
        }
    }
    fun toggleFailure() { if (state.demo) state = state.copy(failNext = !state.failNext) }
    fun note(value: String) { state = state.copy(note = value.take(2048)) }
    fun saveNote() { state = state.copy(notice = "Заметка сохранена в текущем сеансе.") }
    fun clearJournal() { state = state.copy(records = emptyList(), notice = "Журнал очищен.") }
}
