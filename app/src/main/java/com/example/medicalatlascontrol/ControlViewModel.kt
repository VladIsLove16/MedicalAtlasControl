package com.example.medicalatlascontrol

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.medicalatlascontrol.domain.*

enum class Screen { Connect, Catalog, Detail, Remote, Journal, Settings }
data class CommandRecord(val event: ScenarioEvent, val scenario: String, val time: Long, val ok: Boolean)
data class ControlState(
    val screen: Screen = Screen.Connect,
    val ip: String = "192.168.1.10",
    val port: String = "8080",
    val connected: Boolean = false,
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

class ControlViewModel : ViewModel() {
    var state by mutableStateOf(ControlState())
        private set

    fun navigate(screen: Screen) { state = state.copy(screen = screen, notice = "", pending = null) }
    fun setIp(value: String) { state = state.copy(ip = value) }
    fun setPort(value: String) { state = state.copy(port = value) }
    fun search(value: String) { state = state.copy(query = value) }
    fun favoritesOnly(value: Boolean) { state = state.copy(onlyFavorites = value) }
    fun toggleFavorite(id: String) {
        val f = state.favorites
        state = state.copy(favorites = if (id in f) f - id else f + id)
    }
    fun connectDemo() {
        if (!ScenarioRules.validEndpoint(state.ip, state.port)) {
            state = state.copy(notice = "Ошибка: проверьте IP-адрес и порт.")
            return
        }
        // Local demonstration, not a network request.
        state = state.copy(connected = true, screen = Screen.Catalog, notice = "")
    }
    fun disconnect() { state = state.copy(connected = false, pending = null, notice = "Демо-связь отключена.") }
    fun detail(scenario: Scenario) { state = state.copy(selected = scenario, screen = Screen.Detail, notice = "") }
    fun prepare() {
        val s = state.selected ?: return
        if (state.run in listOf(RunState.Running, RunState.Paused) && state.active?.id != s.id) {
            state = state.copy(screen = Screen.Remote, notice = "Сначала завершите текущую сессию.")
            return
        }
        state = state.copy(active = s, screen = Screen.Remote, notice = "",
            run = if (state.run == RunState.Finished) RunState.Ready else state.run)
    }
    fun refreshDemo() { state = state.copy(notice = "Демонстрационный каталог обновлён локально.") }
    fun request(event: ScenarioEvent) {
        if (!ScenarioRules.allowed(state.run, state.active, state.connected, event)) return
        if (event.requiresConfirmation) state = state.copy(pending = event) else sendDemo(event)
    }
    fun confirm() { val e = state.pending ?: return; cancel(); sendDemo(e) }
    fun cancel() { state = state.copy(pending = null) }
    private fun sendDemo(event: ScenarioEvent) {
        val scenario = state.active ?: return
        if (!ScenarioRules.allowed(state.run, scenario, state.connected, event)) return
        val ok = !state.failNext
        val record = CommandRecord(event, scenario.title, System.currentTimeMillis(), ok)
        state = state.copy(records = (listOf(record) + state.records).take(100),
            run = if (ok) ScenarioRules.next(state.run, event) else state.run,
            failNext = false, notice = if (ok) "Демо: команда принята локально."
            else "Ошибка: имитация отсутствия подтверждения.")
    }
    fun toggleFailure() { state = state.copy(failNext = !state.failNext) }
    fun note(value: String) { state = state.copy(note = value.take(2048)) }
    fun saveNote() { state = state.copy(notice = "Заметка сохранена в текущем сеансе.") }
    fun clearJournal() { state = state.copy(records = emptyList(), notice = "Журнал очищен.") }
}
