# Лабораторная работа № 2

**Дисциплина:** Мобильные операционные системы

**Тема:** Разработка интерфейса каталога товаров

**Проект:** Medical Atlas Control — «Пульт ведущего»

**Исполнитель:** Перевозчиков Владислав Юрьевич

**Год:** 2026

## Цель и задание
Разработать каталог на Kotlin/Jetpack Compose с локальными тестовыми данными, изображением, названием и описанием элемента, отдельной карточкой и навигацией. В проекте объект каталога — учебный сценарий, а не продаваемый товар, поэтому цена не применяется. Для изображения использован символ сценария вместо товарной фотографии.

## Ход работы
Модель Scenario содержит идентификатор, название, описание, символ и набор доступных событий. Демонстрационный каталог включает 18 синтетических сценариев, например кардиохирургический случай, анатомическую ориентацию и вариант строения сердца. Демо доступно без Unity. Каталог использует LazyColumn с устойчивыми ключами, поддерживает поиск, счётчик найденных элементов, избранное и переход в карточку. Карточка позволяет выбрать сценарий для пульта. Навигация реализована альтернативой Navigation Compose: перечисление Screen и состояние ControlViewModel, отображаемое в единственной Activity.

## Листинг 1 — модель каталога

```kotlin
data class Scenario(
    val id: String, val title: String, val description: String,
    val icon: String, val events: List<ScenarioEvent>
)
```

## Листинг 2 — фильтрация (фрагмент объекта ScenarioRules)

```kotlin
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
```

## Проверка и результат
Пользователь подтвердил ручную проверку демонстрационного режима, команд и работы каталога. Поиск обрабатывает регистр, Unicode NFKC, буквы ё/е и несколько слов в произвольном порядке. Проверки русского поиска внесены в JUnit; окончательный протокол запуска новой серии тестов ещё не представлен. Набор из 18 элементов относится к демо, а серверный учебный каталог содержит три элемента. Для рисунка 1 требуется снимок именно локального демо-каталога.

[FIG:mos-02-catalog.png|Рисунок 1 — Каталог учебных сценариев]

[FIG:mos-02-detail.png|Рисунок 2 — Карточка выбранного сценария]

## Вывод
Создан каталог и реализована навигация к подробной информации, применены Compose и независимые правила поиска. Адаптация товарной предметной области требует принятия преподавателем.

## Исходный код
[Scenario.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/domain/Scenario.kt); [ControlApp.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/ui/ControlApp.kt); [ControlViewModel.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/ControlViewModel.kt).
