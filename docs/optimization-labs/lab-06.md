# Лабораторная работа № 6

**Дисциплина:** Алгоритмы и методы оптимизации мобильных приложений

**Тема:** Использование медиаконтента в мобильном приложении

**Проект:** Medical Atlas Control — «Пульт ведущего»

**Исполнитель:** Перевозчиков Владислав Юрьевич

**Год:** 2026

## Оглавление
1. Цель работы.
2. Задание.
3. Выполнение задания.
4. Выводы.

## 1. Цель работы
Использовать в мобильном приложении подготовленный ранее медиаконтент.

## 2. Задание
Подключить медиаконтент из лабораторной № 5, описать функции, приложить скриншоты экранов и исходный код.

## 3. Выполнение задания
Три учебные иллюстрации OpenStax помещены в app/src/main/res/drawable-nodpi: atlas_heart, atlas_coronary и atlas_aorta. Они хранятся локально и не требуют сети. По устойчивым идентификаторам сценариев отдельный компонент AnatomyIllustrationPanel выбирает соответствующий ресурс; для неизвестного ID панель не показывается. Справочная иллюстрация не подменяет пользовательское фото замечания, не изменяет каталог Unity и не интерпретируется как изображение текущей патологии. В карточке добавлены заголовок, ContentDescription, увеличение в диалоге, подпись и ссылки лицензии. Заголовок карточки и основное действие сохранены.

### Листинг 1 — привязка изображений
```kotlin
internal fun illustrationForScenario(id: String): AnatomyIllustration? = when (id) {
    "cardiac", "orientation", "variation", "demo_ventricles", "demo_atria", "demo_valves", "demo_septum", "demo_cross_section" -> AnatomyIllustration.HEART
    "demo_coronary" -> AnatomyIllustration.CORONARY
    "demo_aorta", "demo_arch" -> AnatomyIllustration.AORTA
    else -> null
}


```

### Листинг 2 — декодирование
```kotlin
    val bitmap by produceState<Bitmap?>(null, illustration, resources) {
        value = withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
            BitmapFactory.decodeResource(resources, illustration.resource, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1280) sample *= 2
            BitmapFactory.decodeResource(resources, illustration.resource,
                BitmapFactory.Options().apply { inSampleSize = sample; inScaled = false })
        }
    }

```

### Проверка
Добавлены четыре модульных теста сопоставления сценариев с ресурсами. Сборка, фактическое отображение и результаты новых тестов ещё не выполнены в доступной среде. На эмуляторе и телефоне проверить сценарии «Кардиохирургический случай», «Коронарные артерии» и «Обзор аорты», увеличение, открытие ссылки при наличии сети, офлайн-просмотр, сохранность пользовательского фото и поведение без соответствующего ресурса.

[FIG:opt-06-heart.png|Рисунок 1 — Иллюстрация сердца в карточке]

[FIG:opt-06-coronary.png|Рисунок 2 — Коронарные сосуды]

[FIG:opt-06-aorta.png|Рисунок 3 — Аорта]

Полные исходники: app/src/main/java/com/example/medicalatlascontrol/ui/AnatomyIllustration.kt, ui/ControlApp.kt, app/src/test/java/com/example/medicalatlascontrol/ui/AnatomyIllustrationTest.kt.

## 4. Выводы
Реализовано подключение трёх локальных учебных ресурсов к существующему нативному интерфейсу. Независимость от API и пользовательских фотографий сохранена. Фактические скриншоты и результат сборки необходимо приложить после запуска версии 1.0.3 (4).
