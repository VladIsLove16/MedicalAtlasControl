# Лабораторная работа № 7

**Дисциплина:** Мобильные операционные системы

**Тема:** Фоновое обновление каталога товаров

**Проект:** Medical Atlas Control — «Пульт ведущего»

**Исполнитель:** Перевозчиков Владислав Юрьевич

**Год:** 2026

## Цель и задание
Освоить WorkManager: периодическую загрузку внешнего каталога, сохранение в Room, обновление интерфейса, обработку сетевых ошибок и повтор, проверку сворачивания, закрытия и недоступности сети.

## Ход работы
CatalogSyncWorker получает адрес, порт, ID и имя станции из WorkManager Data. Для фоновой операции используется открытый в LAN GET scenarios; PIN не хранится на диске. При успехе сохраняется кэш Room. IOException и временные HTTP-ошибки приводят к retry, несовместимая/перезапущенная станция — к failure. Уникальная периодическая задача настроена на 15 минут, ограничение NetworkType.CONNECTED, экспоненциальную задержку от 30 секунд. Разовая задача запускается из настроек. При явном отключении или выборе демо периодическая задача отменяется. После обычного уничтожения процесса Worker может запускаться по расписанию с сохранённым адресом, но Force stop и системные ограничения могут приостановить выполнение до запуска приложения. После изменения roomId требуется новое сопряжение. WorkManager не гарантирует точное время запуска.

## Листинг 1 — фоновая операция и планирование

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

## Проверка и результат
16 декабря периодическая задача завершилась успешно в 09:24:01 и 09:39:01 UTC. В обоих случаях WorkManager указал один идентификатор. В базе WorkSpec зафиксированы интервал 900 000 мс, period_count = 2 и состояние ENQUEUED для следующего запуска.

Разовая синхронизация из настроек в 09:26:45 получила HTTP 503 при искусственной ошибке тестовой комнаты. Worker вернул RETRY. После восстановления сервера та же задача завершилась с SUCCESS в 09:27:16. Проверка моделировала отказ сервера. Отключение сети и запуск после уничтожения процесса в эту серию не входили.

[FIG:mos-07-workmanager.png|Рисунок 1 — Выборка из WorkSpec и WorkName после двух циклов]

[FIG:mos-07-sync.png|Рисунок 2 — Логи завершения фонового обновления]

После второго цикла в catalog_meta зафиксировано 09:39:01 UTC. На открытом экране по-прежнему отображалось время ручного обновления 09:27. Наблюдатель разовой задачи в ControlViewModel меняет cachedAt и уведомление, но не присваивает новый список полю catalog. Состав серверного каталога на успешных запросах не менялся, поэтому отображение изменённых карточек отдельно не проверено.

[FIG:mos-07-cache.png|Рисунок 3 — Время на экране после второго цикла]

## Вывод
Подтверждены периодическое обновление Room и повтор после HTTP 503. На открытом экране время кэша после периодической записи осталось прежним.

## Исходный код
[CatalogSyncWorker.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/data/CatalogSyncWorker.kt); [ControlViewModel.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/ControlViewModel.kt); [CatalogSyncWorkerTest.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/androidTest/java/com/example/medicalatlascontrol/CatalogSyncWorkerTest.kt).
