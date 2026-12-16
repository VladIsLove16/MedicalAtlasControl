# Лабораторная работа № 4

**Дисциплина:** Алгоритмы и методы оптимизации мобильных приложений

**Тема:** Разработка основных модулей мобильного приложения

**Проект:** Medical Atlas Control — «Пульт ведущего»

**Исполнитель:** Перевозчиков Владислав Юрьевич

**Год:** 2026

## Оглавление

1. Цель работы.
2. Задание на лабораторную работу.
3. Выполнение задания.
4. Выводы.

## 1. Цель работы
Изучить понятие микросервиса и применимость модульного разделения при разработке основных компонентов.

## 2. Задание на лабораторную работу
Разработать основные модули, описать средства разработки и функции, приложить скриншоты и исходный код.

## 3. Выполнение задания
Средства: Android Studio, Kotlin, Jetpack Compose Material 3, Gradle, Android SDK, Room, WorkManager, NsdManager; Unity 6.3 и C# в серверной части учебного стенда.
```mermaid
flowchart LR
 UI["Compose UI"] --> VM["ControlViewModel"]
 VM --> D["ScenarioRules"]
 VM <--> DB["Room"]
 VM --> HTTP["AtlasApi"]
 HTTP <--> U["Unity HTTP API"]
 N["NsdManager"] --> VM
 W["WorkManager"] --> HTTP
 W --> DB
```
| Модуль | Функция | Исходный код |
| --- | --- | --- |
| UI | Экраны и состояние | ui/ControlApp.kt |
| ViewModel | Координация действий и данных | ControlViewModel.kt |
| Домен | Модель, переходы и фильтры | domain/Scenario.kt |
| Сеть | HTTP, подтверждения | network/AtlasApi.kt |
| Обнаружение | Поиск станций | network/RoomDiscovery.kt |
| Данные | Room, локальные фото | data/AtlasDatabase.kt, data/PhotoFiles.kt |
| Синхронизация | Фоновый Worker | data/CatalogSyncWorker.kt |
| Медиа | Справочный рисунок и увеличение | ui/AnatomyIllustration.kt |
| Измерения | Column/LazyColumn | ui/PerformanceScreen.kt |
Отдельный Android-клиент не является микросервисом. Фактическая архитектура клиент-серверная, распределённая и модульная; Unity предоставляет сетевой API. Независимое развертывание нескольких серверных микросервисов не реализовано и для данного учебного масштаба не требуется. При расширении можно выделить каталог, управление сценариями и телеметрию в отдельные сервисы при наличии обоснования.
[Схема архитектуры (SVG)](evidence/diagrams/opt-04-architecture.svg)

[FIG:opt-04-architecture.png|Рисунок 1 — Архитектура]
[FIG:opt-04-modules.png|Рисунок 2 — Основные экраны]
В демонстрационном режиме на эмуляторе выбран сценарий «Коронарные артерии». Команда запуска изменила состояние пульта. При завершении потребовалось подтверждение. В журнале видны обе принятые команды.

[FIG:opt-04-confirm.png|Рисунок 3 — Подтверждение завершения]
[FIG:opt-04-finish.png|Рисунок 4 — История демокоманд]

### 3.1 Исходный код основных модулей

Листинг 1 — модель и правила состояния.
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

data class Scenario(
    val id: String, val title: String, val description: String,
    val icon: String, val events: List<ScenarioEvent>
)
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

Листинг 2 — получение каталога из API.
```kotlin
    fun catalog(expectedRoomId: String): List<Scenario> {
        val json = request("scenarios")
        require(room(json) == expectedRoomId)
        val items = json.getJSONArray("scenarios")
        require(items.length() <= 1000)
        val scenarios = (0 until items.length()).map { i ->
            val item = items.getJSONObject(i)
            val events = item.getJSONArray("events")
            val allowed = (0 until events.length()).map { n ->
                ScenarioEvent.valueOf(events.getString(n)).also { require(it in trainingEvents) }
            }.distinct()
            Scenario(item.getString("id").also { require(it.isNotBlank()) },
                item.getString("title").also { require(it.isNotBlank()) },
                item.getString("description"), item.getString("icon"), allowed)
        }
        require(scenarios.map { it.id }.distinct().size == scenarios.size)
        return scenarios
    }
```

Листинг 3 — фоновое обновление каталога и обработка ошибок.
```kotlin
class CatalogSyncWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val target = CatalogTarget.from(inputData)
            ?: return Result.failure(workDataOf("reason" to "station_required"))
        return try {
            val client = AtlasApi(RoomEndpoint(target.roomName, target.host, target.port))
            // GET scenarios only: no status, no command, no PIN.
            val scenarios = client.catalog(target.roomId)
            if (isStopped) return Result.failure(workDataOf("reason" to "stopped"))
            AtlasStore(applicationContext).saveCatalog(target.scope, target.roomName, scenarios)
            Log.i("AtlasSync", "Catalog refresh completed")
            Result.success(workDataOf("updated" to true))
        } catch (e: AtlasHttpError) {
            Log.w("AtlasSync", "HTTP " + e.code)
            if (e.code >= 500 || e.code == 429) Result.retry()
            else Result.failure(workDataOf("reason" to "http_" + e.code))
        } catch (e: IOException) {
            Log.w("AtlasSync", "Network error; retry scheduled")
            Result.retry()
        } catch (_: Exception) {
            Log.w("AtlasSync", "Incompatible or restarted station; select again")
            Result.failure(workDataOf("reason" to "incompatible_station"))
        }
    }
    companion object {
        const val PERIODIC = "atlas-catalog-periodic"
        const val NOW = "atlas-catalog-now"
        private fun constraints() = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED).build()
        fun schedule(context: Context, target: CatalogTarget) {
            val request = PeriodicWorkRequestBuilder<CatalogSyncWorker>(15, TimeUnit.MINUTES)
                .setInputData(target.data()).setConstraints(constraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC,
                ExistingPeriodicWorkPolicy.UPDATE, request)
        }
        fun now(context: Context, target: CatalogTarget): UUID {
            val request = OneTimeWorkRequestBuilder<CatalogSyncWorker>()
                .setInputData(target.data()).setConstraints(constraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
            return request.id
        }
        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
            WorkManager.getInstance(context).cancelUniqueWork(NOW)
        }
    }
}
```

Листинг 4 — подключение иллюстрации в карточке.
```kotlin
    key(scenario.id) { AnatomyIllustrationPanel(scenario.id) }
internal fun illustrationForScenario(id: String): AnatomyIllustration? = when (id) {
    "cardiac", "orientation", "variation", "demo_ventricles", "demo_atria", "demo_valves", "demo_septum", "demo_cross_section" -> AnatomyIllustration.HEART
    "demo_coronary" -> AnatomyIllustration.CORONARY
    "demo_aorta", "demo_arch" -> AnatomyIllustration.AORTA
    else -> null
}
```

### 3.2 Связь между синхронизацией и экраном
В версии 1.0.3 после фоновой записи Room возвращала две строки, но пользователь видел одну. В версии 1.0.4 экран получает список и время из одной транзакции. Поток ограничен выбранной станцией. Когда пользователь отключается или переходит в демо, ViewModel отменяет подписку. При изменении данных обновляются также выбранная и активная карточки. Сравнение двух версий приведено в работе № 8.

Листинг 5 — наблюдение за каталогом в ControlViewModel.

```kotlin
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
```

[ControlViewModel.kt](../../app/src/main/java/com/example/medicalatlascontrol/ControlViewModel.kt) и [AtlasDatabase.kt](../../app/src/main/java/com/example/medicalatlascontrol/data/AtlasDatabase.kt) содержат подписку и транзакционный запрос.

Ссылки на полные файлы: [Scenario.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/b00d3045025af20ae3de0b563fb8e1fe830e70bc/app/src/main/java/com/example/medicalatlascontrol/domain/Scenario.kt); [AtlasApi.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/b00d3045025af20ae3de0b563fb8e1fe830e70bc/app/src/main/java/com/example/medicalatlascontrol/network/AtlasApi.kt); [CatalogSyncWorker.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/b00d3045025af20ae3de0b563fb8e1fe830e70bc/app/src/main/java/com/example/medicalatlascontrol/data/CatalogSyncWorker.kt); [AnatomyIllustration.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/b00d3045025af20ae3de0b563fb8e1fe830e70bc/app/src/main/java/com/example/medicalatlascontrol/ui/AnatomyIllustration.kt); [ControlApp.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/b00d3045025af20ae3de0b563fb8e1fe830e70bc/app/src/main/java/com/example/medicalatlascontrol/ui/ControlApp.kt).

## 4. Выводы
Room передаёт обновлённый каталог в ViewModel. После завершения фоновой записи Compose выводит актуальный список без переподключения к станции.
