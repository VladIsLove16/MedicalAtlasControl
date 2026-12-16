# Лабораторная работа № 7

**Дисциплина:** Алгоритмы и методы оптимизации мобильных приложений

**Тема:** Использование гайдлайнов при разработке дизайна мобильного приложения

**Проект:** Medical Atlas Control — «Пульт ведущего»

**Исполнитель:** Перевозчиков Владислав Юрьевич

**Год:** 2026

> Рабочий текст отчёта. Фактические результаты и рисунки добавляются после проверки. Группа и направление подготовки требуют подтверждения.

## Оглавление

1. Цель работы.
2. Задание на лабораторную работу.
3. Выполнение задания.
4. Выводы.

## 1. Цель работы
Изучить гайдлайны UI и применить их к мобильному Android-приложению.

## 2. Задание на лабораторную работу
На основе гайдлайнов Apple и/или Google доработать дизайн в приложении для прототипирования, записать видео демонстрации, перенести дизайн в мобильное приложение.

## 3. Выполнение задания
Выбраны гайдлайны Google Material Design 3, поскольку реализуется Android-клиент. Исходная база — интерактивный HTML-прототип Medical Atlas Control из предыдущих практических занятий. Сопоставление принципов и реализации:
| Принцип | Применение |
| --- | --- |
| Иерархия действий | Выделенная основная команда, вторичные действия менее заметны |
| Понятные состояния | Текст состояния и соединения, индикатор загрузки, ошибка |
| Предотвращение ошибок | Блокировка неподходящих команд и подтверждение критических действий |
| Согласованность | Повторное применение компонентов Material 3 |
| Доступность | Проверить контраст, масштаб шрифта, размеры областей касания и описания изображений |
| Адаптивность | Проверить компоновку на разных размерах экранов |
Источники: https://m3.material.io/ и https://developer.android.com/develop/ui/compose/designsystems/material3.
Для демонстрации доработки создан [кликабельный HTML-прототип](prototype/index.html) с переключателем «До / После». «До» — реконструкция карточки 1.0.2 на основе исходного кода, не исторический скриншот. «После» — добавленная панель учебной иллюстрации. Можно выбрать один из четырёх сценариев, увеличить изображение, вернуться в карточку, отметить избранное и перейти к демонстрационному пульту. Встроены оригинальные ресурсы OpenStax; при неизвестном сценарии панель скрывается.

| Изменение | До | После |
| --- | --- | --- |
| Учебный контекст | Только текст и события | Отдельная справочная иллюстрация с названием |
| Иерархия | Основная команда и локальные отметки | Основная команда остаётся выше изображения; учебный материал не мешает управлению |
| Читаемость | Нет анатомического рисунка | Fit, увеличение в диалоге, подпись, источник |
| Обратная связь | Базовая карточка | Отдельный статус загрузки изображения и закрытие диалога |
| Доступность | Текстовые кнопки | ContentDescription изображения; Material 3 TextButton; в HTML минимальная высота целей 48 px и видимый focus |
| Атрибуция | Не требуется | OpenStax College, CC BY 3.0, ссылки |

Указанные изменения перенесены в Android в AnatomyIllustrationPanel и Detail. Рекомендация Google — область касания не менее 48 × 48 dp; наличие компонента Material 3 не заменяет проверку реального размера и TalkBack. Источник: https://developer.android.com/develop/ui/compose/accessibility/api-defaults. Оценки контраста и масштабирования должны подтверждаться отдельной проверкой. Видео записать при локальном запуске прототипа: «До», «После», выбор сценария, увеличение рисунка, закрытие, открытие пульта. HTML-подход ранее использовался в проекте, но его принятие в качестве инструмента прототипирования по данной дисциплине отдельно не подтверждено.
[FIG:opt-07-before.png|Рисунок 1 — Исходный макет]
[FIG:opt-07-after.png|Рисунок 2 — Доработанный макет]
[FIG:opt-07-android.png|Рисунок 3 — Перенесённый дизайн в Android]
### Видео и исходный код
Исходный код Android:
```kotlin
    var linkFailed by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Учебная иллюстрация", style = MaterialTheme.typography.titleMedium)
            Text(illustration.title, style = MaterialTheme.typography.bodyMedium)
            val image = bitmap
            if (image != null) {
                Image(image.asImageBitmap(), contentDescription = illustration.title,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                    contentScale = ContentScale.Fit)
                TextButton(onClick = { expanded = true }) { Text("Увеличить") }
            } else {
                Text("Подготовка изображения…", style = MaterialTheme.typography.bodySmall)
            }
            Text("OpenStax College · CC BY 3.0. Масштабировано для мобильного экрана. Справочный рисунок нормальной анатомии, не модель текущей патологии.",
                style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
                linkFailed = runCatching { uriHandler.openUri(illustration.source) }.isFailure
            }) { Text("Источник изображения") }
            TextButton(onClick = {
                linkFailed = runCatching { uriHandler.openUri("https://creativecommons.org/licenses/by/3.0/") }.isFailure
            }) { Text("Лицензия CC BY 3.0") }
            if (linkFailed) Text("Не удалось открыть ссылку.", color = MaterialTheme.colorScheme.error)
        }
    }
    if (expanded) bitmap?.let { image ->
        AlertDialog(onDismissRequest = { expanded = false },
            title = { Text(illustration.title) },
            text = { Image(image.asImageBitmap(), contentDescription = illustration.title,
                modifier = Modifier.fillMaxWidth().heightIn(max = 500.dp), contentScale = ContentScale.Fit) },
            confirmButton = { TextButton(onClick = { expanded = false }) { Text("Закрыть") } })
    }
}
```
Полный файл: [AnatomyIllustration.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/2f29b68c8799db04af2c548183ff7faa9a1e5340/app/src/main/java/com/example/medicalatlascontrol/ui/AnatomyIllustration.kt). [ControlApp.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/2f29b68c8799db04af2c548183ff7faa9a1e5340/app/src/main/java/com/example/medicalatlascontrol/ui/ControlApp.kt) вызывает панель в Detail. Запись MP4 ещё не получена; необходимы действительные снимки прототипа «До / После», видео и скриншот Android 1.0.3 (4).
## 4. Выводы
Material 3 выбран как подходящая дизайн-система. Реализована доработка интерактивного прототипа и соответствующая панель Android. Требуется записать демонстрацию и проверить перенос на эмуляторе, прежде чем считать работу завершённой.
