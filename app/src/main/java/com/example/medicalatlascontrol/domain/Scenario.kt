package com.example.medicalatlascontrol.domain

enum class ScenarioEvent(val title: String, val requiresConfirmation: Boolean = false) {
    Start("Запуск"), Pause("Пауза"), Resume("Продолжение"),
    Restart("Перезапуск", true), Stop("Завершение", true),
    VesselDamage("Повреждение сосуда", true),
    BloodPressureIncrease("Повышение давления", true),
    BloodPressureDecrease("Снижение давления", true),
    Arrhythmia("Нарушение ритма", true)
}

enum class RunState(val title: String) {
    Ready("Готов к запуску"), Running("Выполняется"),
    Paused("Приостановлен"), Finished("Завершён")
}

data class Scenario(
    val id: String, val title: String, val description: String,
    val icon: String, val events: List<ScenarioEvent>
)

val demoScenarios = listOf(
    Scenario("cardiac", "Кардиохирургический случай",
        "Учебный пример: патологически изменённое сердце.", "♡",
        listOf(ScenarioEvent.VesselDamage, ScenarioEvent.BloodPressureIncrease,
            ScenarioEvent.BloodPressureDecrease, ScenarioEvent.Arrhythmia)),
    Scenario("orientation", "Анатомическая ориентация",
        "Поиск ключевых структур и оценка ориентации.", "◎",
        listOf(ScenarioEvent.VesselDamage, ScenarioEvent.Arrhythmia)),
    Scenario("variation", "Вариант строения сердца",
        "Демонстрация анатомической вариативности.", "◇",
        listOf(ScenarioEvent.BloodPressureIncrease, ScenarioEvent.BloodPressureDecrease))
)

object ScenarioRules {
    fun validEndpoint(ip: String, port: String): Boolean {
        val parts = ip.split('.')
        return parts.size == 4 && parts.all {
            it.length in 1..3 && it.all { c -> c in '0'..'9' } &&
                it.toIntOrNull() in 0..255
        } && port.isNotEmpty() && port.all { it in '0'..'9' } &&
            (port.toIntOrNull() ?: 0) in 1..65535
    }

    fun allowed(state: RunState, scenario: Scenario?, connected: Boolean,
                event: ScenarioEvent): Boolean {
        if (!connected || scenario == null) return false
        return when (event) {
            ScenarioEvent.Start -> state == RunState.Ready || state == RunState.Finished
            ScenarioEvent.Pause -> state == RunState.Running
            ScenarioEvent.Resume -> state == RunState.Paused
            ScenarioEvent.Restart, ScenarioEvent.Stop ->
                state == RunState.Running || state == RunState.Paused
            else -> state == RunState.Running && event in scenario.events
        }
    }

    fun next(state: RunState, event: ScenarioEvent): RunState = when (event) {
        ScenarioEvent.Start, ScenarioEvent.Resume, ScenarioEvent.Restart -> RunState.Running
        ScenarioEvent.Pause -> RunState.Paused
        ScenarioEvent.Stop -> RunState.Finished
        else -> state
    }

    fun filter(scenarios: List<Scenario>, query: String, favorites: Set<String>,
               onlyFavorites: Boolean): List<Scenario> = scenarios.filter {
        (!onlyFavorites || it.id in favorites) &&
            (it.title + " " + it.description).contains(query.trim(), ignoreCase = true)
    }
}
