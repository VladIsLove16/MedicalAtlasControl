# Проверка 16.12.2026

Исходники Android в 21a4d24 совпадают с 7d466a8 в каталоге app. JDK 21.0.7, Medium Phone API 36, 1080 × 2400. Через dumpsys package и в интерфейсе установленного приложения подтверждена версия 1.0.2 (3). Испытания проходили во временном профиле Android. Время Logcat указано в UTC.

## Сборка и тесты

- [Сборка и модульные тесты](gradle.txt) выполнены командой `gradlew.bat assembleDebug test --rerun-tasks --console=plain`. Локально собранный APK занимает 11 395 044 байта. SHA-256 равен `1799750033D7AECCB434A10DD016AEA065AADFB9100769727771ED0292BE11D1`. Совпадение хеша с установленным APK не проверялось.
- [Debug](testDebugUnitTest/) и [release](testReleaseUnitTest/) содержат XML Gradle без атрибута hostname. В каждом варианте прошли 49 проверок ScenarioRulesTest и один пример. Ошибок и пропусков нет.
- [Сборка тестового APK](test-apk.txt) выполнена задачей assembleDebugAndroidTest. Тестовый APK установлен через adb install в профиль испытаний. Запуск через `adb shell am instrument --user 10 -w -r com.example.medicalatlascontrol.test/androidx.test.runner.AndroidJUnitRunner` дал [13 успешных результатов](instrumentation.txt). Профиль 10 был временным.
- [Навигация](navigation.txt) фиксирует переходы между экранами и открытие системного диалога.

## Room и изображение

Через adb exec-out run-as прочитаны файлы SQLite и WAL. В репозитории сохранены выборки до остановки процесса ([before](before.txt)), после холодного запуска ([reopen](reopen.txt)) и после удаления изображения и снятия отметки ([remove](remove.txt)). Последняя строка данных marks в remove.txt содержит scenarioId, needsReview и результат photo IS NOT NULL для demo. [Контрольные суммы](photo.txt) проверены после перезапуска. В качестве Atlas.png использована копия interfaces-04-icon.png.

## HTTP и фоновые задачи

Для стенда .NET использованы неизменённые RemoteProtocol.cs и AtlasLocalHttpServer.cs из Unity f2780b1. Временный процесс на loopback создал RemoteRoomSession. Клиент подключался вручную через псевдоним хоста эмулятора. [Сервер](server.txt) и [Logcat](network.txt) фиксируют получение трёх сценариев и ручное обновление. Режим empty означает очистку словаря тестовой комнаты. CatalogJson перебирает фиксированные ключи, поэтому тест вызвал KeyNotFoundException и HTTP 503. После восстановления словаря повтор прошёл успешно. Интеграция со сценой, повторный POST и корректный HTTP 200 с пустым массивом в этой серии не проверялись.

[Состояние WorkManager](work.txt) получено из WorkSpec и WorkName. Для периодической задачи period_count равен 2, состояние 0 (ENQUEUED). Разовая задача после RETRY завершилась в состоянии 2 (SUCCEEDED). После выбора деморежима периодическая задача получила состояние 5 (CANCELLED). [Дата последней сетевой записи](cache-utc.txt) извлечена через datetime(updatedAt/1000,'unixepoch') из catalog_meta. На [экране](../screenshots/mos-07-cache.png) время осталось прежним. Отдельно не проверялись отключение сети, обновление изменившегося списка и выполнение после уничтожения процесса.
