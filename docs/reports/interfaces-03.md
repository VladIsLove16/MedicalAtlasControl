# Практическое занятие № 3

**Дисциплина:** Интерфейсы мобильных приложений

**Тема:** Реализация мобильного приложения

**Проект:** Medical Atlas Control — «Пульт ведущего»

**Исполнитель:** Перевозчиков Владислав Юрьевич

**Год:** 2026

## Цель и задание
Выбрать среду разработки и реализовать приложение на основе ранее разработанного прототипа.

## Реализация
Использованы Android Studio, Kotlin и Jetpack Compose/Material 3. Приложение построено на одной Activity, ControlViewModel, моделях Scenario и ScenarioEvent, слое Room и сетевом AtlasApi. Состояние интерфейса зависит от выбранного сценария, связи и допустимых переходов. Основные экраны: обнаружение и сопряжение, каталог, подробная карточка, пульт, журнал и настройки. Сохранены светлые поверхности, бирюзовые действия, текстовые индикаторы состояния и подтверждения критических команд. По итогам интеграции основным способом подключения стал поиск комнаты по mDNS и код, ручной адрес перенесён в расширенные настройки.

## Листинг 1 — команды и состояния

```kotlin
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
```

## Листинг 2 — правило доступности

```kotlin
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
```

## Проверка и результат
16 декабря в версии 1.0.2 (3) открыт каталог из 18 сценариев. После команды «Запуск» пульт перешёл в состояние выполнения, а в журнале появилась запись «Демо: принято». Отметка и изображение сохранились после перезапуска. В сетевом режиме 15.12.2026 успешно получены статус и каталог, команда Start получила HTTP 200 и полный ACK. При повторном обмене выявлены ProtocolException, после исправления Unity f2780b1 пользователь сообщил «ок, работает». Это подтверждение ручной работоспособности, а не полный протокол всех команд. Unity отображает состояние и полученное событие на учебной отладочной панели, не моделирует физиологию для этой курсовой.

[FIG:interfaces-03-connect.png|Рисунок 1 — Экран подключения]

[FIG:interfaces-03-catalog.png|Рисунок 2 — Каталог]

[FIG:interfaces-03-control.png|Рисунок 3 — Пульт ведущего]

[FIG:interfaces-03-journal.png|Рисунок 4 — Журнал]

## Вывод
Прототип перенесён в работающее Android-приложение; реализованы нативные экраны, состояние, локальные данные и управление учебным стендом. Все четыре снимка получены на эмуляторе с версией 1.0.2 (3).

## Исходный код
[MainActivity.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/MainActivity.kt); [ControlApp.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/ui/ControlApp.kt); [ControlViewModel.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/ControlViewModel.kt).
