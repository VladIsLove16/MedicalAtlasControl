package com.example.medicalatlascontrol.domain

import java.text.Normalizer
import java.util.Locale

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
) + listOf(
    Scenario("demo_aorta", "Обзор аорты",
        "Знакомство с расположением крупных артериальных ветвей.", "◎",
        listOf(ScenarioEvent.VesselDamage)),
    Scenario("demo_coronary", "Коронарные артерии",
        "Демонстрация пространственных связей коронарных сосудов.", "◇",
        listOf(ScenarioEvent.Arrhythmia)),
    Scenario("demo_ventricles", "Желудочки сердца",
        "Обзор взаимного расположения камер сердца.", "♡",
        listOf(ScenarioEvent.BloodPressureIncrease)),
    Scenario("demo_atria", "Предсердия",
        "Ориентация в области предсердий и прилегающих структур.", "◎",
        listOf(ScenarioEvent.BloodPressureDecrease)),
    Scenario("demo_valves", "Клапанный аппарат",
        "Учебный обзор расположения клапанов.", "◇",
        listOf(ScenarioEvent.VesselDamage)),
    Scenario("demo_pulmonary", "Лёгочный ствол",
        "Поиск лёгочного ствола и его ветвей на модели.", "♡",
        listOf(ScenarioEvent.Arrhythmia)),
    Scenario("demo_vena_cava", "Полые вены",
        "Обзор крупных венозных сосудов.", "◎",
        listOf(ScenarioEvent.BloodPressureIncrease)),
    Scenario("demo_arch", "Дуга аорты",
        "Распознавание ветвей дуги аорты на учебной модели.", "◇",
        listOf(ScenarioEvent.BloodPressureDecrease)),
    Scenario("demo_septum", "Межжелудочковая перегородка",
        "Определение положения перегородки относительно камер.", "♡",
        listOf(ScenarioEvent.VesselDamage)),
    Scenario("demo_surface", "Поверхность сердца",
        "Изучение внешних ориентиров модели.", "◎",
        listOf(ScenarioEvent.Arrhythmia)),
    Scenario("demo_cross_section", "Поперечное сечение",
        "Демонстрация пространственной ориентации на условном срезе.", "◇",
        listOf(ScenarioEvent.BloodPressureIncrease)),
    Scenario("demo_venous", "Венозный отток",
        "Обзор расположения венозных структур.", "♡",
        listOf(ScenarioEvent.BloodPressureDecrease)),
    Scenario("demo_arterial", "Артериальные ветви",
        "Сопоставление направлений артериальных ветвей.", "◎",
        listOf(ScenarioEvent.VesselDamage)),
    Scenario("demo_landmarks", "Пространственные ориентиры",
        "Упражнение на распознавание анатомических областей.", "◇",
        listOf(ScenarioEvent.Arrhythmia)),
    Scenario("demo_review", "Итоговый обзор",
        "Повторение изученных областей учебной модели.", "♡",
        listOf(ScenarioEvent.BloodPressureIncrease))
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
               onlyFavorites: Boolean): List<Scenario> {
        val tokens = normalize(query).split(Regex("\\s+")).filter { it.isNotBlank() }
        return scenarios.filter {
            (!onlyFavorites || it.id in favorites) &&
                (tokens.isEmpty() || normalize(it.title + " " + it.description).let { text ->
                    tokens.all { token -> token in text }
                })
        }
    }

    private fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
            .replace('ё', 'е').trim()
}
