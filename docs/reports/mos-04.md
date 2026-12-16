# Лабораторная работа № 4

**Дисциплина:** Мобильные операционные системы

**Тема:** Загрузка товаров из открытого API

**Проект:** Medical Atlas Control — «Пульт ведущего»

**Исполнитель:** Перевозчиков Владислав Юрьевич

**Год:** 2026

## Цель и задание
Получить данные из внешнего API, отобразить каталог, состояния загрузки, пустого результата и ошибки, реализовать обновление по запросу пользователя. Вместо публичного каталога товаров используется внешний по отношению к Android-приложению локальный HTTP API Unity. Каталог доступен без PIN в доверенной LAN, но это не публичный интернет-API; такое отличие от формулировки задания необходимо согласовать при защите.

## Ход работы
NsdManager обнаруживает станцию по DNS-SD/mDNS; выбранная комната разрешается в IPv4 и порт. Сопряжение запрашивает GET /api/v1/status с шестизначным кодом, затем GET /api/v1/scenarios без кода. AtlasApi использует HttpURLConnection, JSON, таймауты 4 и 5 с, ограничение адресов LAN и размера ответа. Проверяются protocolVersion, идентификатор комнаты, поля сценария и уникальность ID. Операции выполняются в фоновом потоке; ViewModel показывает индикатор, ошибки и повторное обновление, пустой список обрабатывается интерфейсом. Пагинация не реализована (дополнительное задание).

## Листинг 1 — получение внешнего каталога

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

## Листинг 2 — запросы при подключении

```kotlin
fun load(expectedRoomId: String? = null): AtlasCatalog {
        val status = status()
        if (expectedRoomId != null) require(status.roomId == expectedRoomId)
        val scenarios = catalog(status.roomId)
        require(status.activeScenarioId == null || scenarios.any { it.id == status.activeScenarioId })
        return AtlasCatalog(status, scenarios)
    }
```

## Проверка и результат
15.12.2026 на Android 1.0.2 были зафиксированы GET status: HTTP 200, 154 байта, 399 мс до полного чтения; GET scenarios: HTTP 200, 818 байт, 57 мс. Каталог Unity содержал три сценария. В последующих запросах возникали ProtocolException при чтении тела, в том числе после HTTP 200. Серверный транспорт был дополнительно исправлен в Unity-коммите f2780b1; пользователь сообщил, что работа восстановилась. Полная выгрузка после последнего исправления не предоставлена. Проверка пустого ответа и ручного обновления отдельным протоколом не подтверждена.

[FIG:mos-04-rooms.png|Рисунок 1 — Обнаружение учебной станции]

[FIG:mos-04-live-catalog.png|Рисунок 2 — Каталог, полученный от Unity]

[FIG:mos-04-http.png|Рисунок 3 — Журнал успешного HTTP-обмена]

## Вывод
Получение каталога из внешней системы по HTTP подтверждено. Реализована обработка ошибок; стабильность всех граничных случаев не подтверждена отдельной серией. Источник данных локальный.

## Исходный код и контракт
[AtlasApi.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/network/AtlasApi.kt); [RoomDiscovery.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/network/RoomDiscovery.kt); [контракт v1.1](../UNITY_INTEGRATION.md); [журнал наблюдений](evidence/integration.md).
