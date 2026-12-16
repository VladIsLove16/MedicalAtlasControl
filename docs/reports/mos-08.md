# Лабораторная работа № 8

**Дисциплина:** Мобильные операционные системы

**Тема:** Тестирование Android-приложения

**Проект:** Medical Atlas Control — «Пульт ведущего»

**Исполнитель:** Перевозчиков Владислав Юрьевич

**Год:** 2026

## Цель и задание
Реализовать не менее 20 автоматизированных тестов, охватывающих правильные, ошибочные и граничные сценарии, описать проверяемое поведение и приложить протокол запуска.

## Ход работы
Чистые функции проверяются JUnit в src/test; Room DAO и Worker — инструментальными тестами в src/androidTest. В актуальном исходном коде 49 предметных unit-тестов, 9 тестов Room DAO и 3 теста WorkManager, всего 61 предметный тест; стандартные примеры учитываются отдельно.

| Группа | Проверяемое поведение | Ожидаемый результат |
| --- | --- | --- |
| Валидация адресов | Допустимые границы порта и IPv4, переполнение, пробелы, некорректный формат | Валидные адреса принимаются, ошибки отклоняются |
| Управление | Start, Pause, Resume, Restart, Stop, учебные события, отсутствие связи и сценария | Допустимые переходы выполняются, остальные блокируются |
| Поиск | Регистр, пробелы, описание, избранное, ё/е, несколько слов, отсутствие результата | Возвращается только подходящее множество |
| Room DAO | Пустой и обновлённый кэш, независимость областей, отметки, журнал, заметка, повторное открытие | Сохраняются правильные локальные данные и порядок |
| WorkManager | Отсутствие станции, некорректные данные, сериализация цели | Некорректная цель отклоняется, PIN не сохраняется |

## Листинг 1 — примеры тестов

```kotlin
@Test fun endpointValid() = assertTrue(ScenarioRules.validEndpoint("192.168.1.10", "8080"))
@Test fun endpointPortZero() = assertFalse(ScenarioRules.validEndpoint("10.0.0.1", "0"))
@Test fun endpointPortMaximum() = assertTrue(ScenarioRules.validEndpoint("10.0.0.1", "65535"))
@Test fun startChangesState() = assertEquals(RunState.Running, ScenarioRules.next(RunState.Ready, ScenarioEvent.Start))
@Test fun demoCatalogHasScrollableSize() = assertEquals(18, demoScenarios.size)
```

## Проверка и результат
16 декабря 2026 г. выполнены gradlew.bat assembleDebug test --rerun-tasks и assembleDebugAndroidTest. Тестовый APK установлен через ADB в отдельный профиль эмулятора Medium Phone API 36. Инструментальные тесты запущены командой am instrument с параметрами -w -r через AndroidJUnitRunner.

| Серия | Успешно | Сбои и ошибки | Пропуски |
| --- | --- | --- | --- |
| JUnit debug | 50 | 0 | 0 |
| JUnit release | 50 | 0 | 0 |
| Android debug | 13 | 0 | 0 |

Обе сборки выполняли один набор модульных тестов. Всего проверено 63 разных теста, включая два стандартных примера. На устройстве прошли 9 проверок DAO, 3 проверки Worker и 1 проверка контекста за 0,478 с. [Протокол AndroidJUnitRunner](evidence/checks/instrumentation.txt) и [результаты Gradle](evidence/checks) приложены.

[FIG:mos-08-unit.png|Рисунок 1 — Отчёт модульных тестов]

[FIG:mos-08-instrumented.png|Рисунок 2 — Отчёт инструментальных тестов]

## Вывод
Количество реализованных предметных тестов превышает минимум 20, охватываются корректные, ошибочные и граничные случаи. Все три серии для версии 1.0.2 (3) завершились успешно.

## Исходный код
[ScenarioRulesTest.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/test/java/com/example/medicalatlascontrol/domain/ScenarioRulesTest.kt); [AtlasDaoTest.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/androidTest/java/com/example/medicalatlascontrol/AtlasDaoTest.kt); [CatalogSyncWorkerTest.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/androidTest/java/com/example/medicalatlascontrol/CatalogSyncWorkerTest.kt); [verify.ps1](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/scripts/verify.ps1).
