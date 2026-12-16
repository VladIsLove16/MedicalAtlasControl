# Лабораторная работа № 7

**Дисциплина:** Алгоритмы и методы оптимизации мобильных приложений

**Тема:** Использование гайдлайнов при разработке дизайна мобильного приложения

**Проект:** Medical Atlas Control — «Пульт ведущего»

**Исполнитель:** Перевозчиков Владислав Юрьевич

**Год:** 2026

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
| Доступность | Текстовые кнопки, описания изображений и видимый фокус в прототипе |
| Адаптивность | В узком окне прототип выводит выбор сценария над карточкой, в широком — рядом с ней |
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

Указанные изменения перенесены в Android в AnatomyIllustrationPanel и Detail. Рекомендация Google — область касания не менее 48 × 48 dp; наличие компонента Material 3 не заменяет проверку реального размера и TalkBack. Источник: https://developer.android.com/develop/ui/compose/accessibility/api-defaults. В Chromium проверены ширины окна 360, 412, 768 и 1024 CSS-пикселя. Ширина документа совпала с шириной окна. Минимальная высота видимых кнопок, списка выбора и ссылок панели в исходном состоянии составила 48 CSS-пикселей. Эти измерения относятся к HTML. В Android отдельно не измерялись контраст и масштаб шрифта, проверка TalkBack не проводилась.

[FIG:opt-07-before.png|Рисунок 1 — Режим «До» в HTML-прототипе]
[FIG:opt-07-after.png|Рисунок 2 — Режим «После» с прокруткой к рисунку]
[FIG:opt-07-android.png|Рисунок 3 — Начало карточки Android]
[FIG:opt-07-zoom.png|Рисунок 4 — Увеличение в 1.0.4]
### Видео и исходный код
[Демонстрация прототипа](evidence/prototype-demo.mp4) записана 16 декабря в Chromium. Файл MP4 имеет разрешение 1024 × 900 пикселей и длительность 24,27 с. Показаны переключение версий макета, прокрутка, выбор сценариев с рисунком и без него, открытие и закрытие диалога, добавление в избранное, переход к пульту, запуск и пауза. При смене сценария отметка «Требует проверки» хранится отдельно для каждого случая.

Листинг 1 — отображение рисунка и диалог в версии 1.0.4.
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
            Text("OpenStax College · CC BY 3.0. Уменьшено и преобразовано в WebP. Справочный рисунок нормальной анатомии, не модель текущей патологии.",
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
        Dialog(onDismissRequest = { expanded = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.padding(8.dp)) {
                Column(Modifier.fillMaxWidth().padding(8.dp)) {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        Text(illustration.title, style = MaterialTheme.typography.titleLarge)
                        Image(image.asImageBitmap(), contentDescription = illustration.title,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            contentScale = ContentScale.FillWidth)
                    }
                    TextButton(onClick = { expanded = false }) { Text("Закрыть") }
                }
            }
        }
    }
}
```

Полный файл: [AnatomyIllustration.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/b00d3045025af20ae3de0b563fb8e1fe830e70bc/app/src/main/java/com/example/medicalatlascontrol/ui/AnatomyIllustration.kt). [ControlApp.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/b00d3045025af20ae3de0b563fb8e1fe830e70bc/app/src/main/java/com/example/medicalatlascontrol/ui/ControlApp.kt) вызывает панель в Detail.

## 4. Выводы
Основное действие расположено перед иллюстрацией. Изображение и описание источника отделены от пользовательской отметки. В прототипе проверена смена четырёх сценариев, а в нативном интерфейсе — переходы между карточкой, диалогом и пультом. Фактическое отображение WebP приведено в работе № 6.
