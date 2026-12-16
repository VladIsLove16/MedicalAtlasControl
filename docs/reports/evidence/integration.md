# Наблюдения интеграции 15.12.2026

Это архив наблюдений. [Следующая серия 16.12.2026](checks/README.md) содержит новые результаты Android, HTTP и WorkManager.

Android 1.0.2 (3), коммит 7d466a88f83fb0610a7314535a262d5432dc1add; сервер после последнего ремонта Unity f2780b1. Ниже фрагменты пользовательского журнала до финального ремонта сервера; код комнаты не включён.

```text
18:47:43.273 GET status status=200 elapsedMs=352
18:47:43.320 GET status complete bytes=154 elapsedMs=399
18:47:43.379 GET scenarios status=200 elapsedMs=41
18:47:43.389 GET scenarios complete bytes=818 elapsedMs=57
18:47:48.962 GET scenarios failed phase=response body status=200 type=ProtocolException elapsedMs=54
18:48:08.792 POST commands status=200 elapsedMs=263
18:48:08.796 POST commands complete bytes=183 elapsedMs=267
18:48:19.137 GET scenarios failed phase=response body status=200 type=ProtocolException elapsedMs=42
18:48:26.079 POST commands failed phase=response body status=200 type=ProtocolException elapsedMs=59
```

Unity регистрировала успешную обработку обоих POST: HTTP 200, 250 и 43 мс. Это не подтверждало полное получение ACK клиентом. В последующем коммите f2780b1 объединены заголовки и тело в один буфер, изменено закрытие соединения, добавлены транспортные тесты. После обновления пользователь сообщил: «ок, работает». Новая полная выгрузка не предоставлена. Причина ProtocolException окончательно не доказана.

Ранний результат Gradle: сборка и unit-задача успешны, 13/13 инструментальных тестов на API 36. Это данные пользователя о прежнем прогоне; XML/HTML финальной версии не приложены.

Исходные файлы производительности: пользовательские performance-layout.txt и lazy-1-meminfo.zip (внутри обе серии eager/lazy). CSV в этой папке — извлечённые числа, а не повторные измерения. Пропущены номера попыток 36–37, поскольку в журнале их нет.
