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
15.12.2026 ранний запуск verify.ps1 завершился успешной сборкой и unit-задачей, инструментальная серия — 13/13 на Medium Phone API 36. Сырые XML/HTML последнего прогона не предоставлены. Этот результат нельзя автоматически перенести на 1.0.2. Необходим финальный запуск:


```powershell
$env:JAVA_HOME = "D:\Programs\AndroidStudio\jbr"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
powershell -ExecutionPolicy Bypass -File .\scripts\verify.ps1 -Adb "D:\Programs\AndroidVirualDevice\platform-tools\adb.exe"
```


Артефакты скрипта сохраняются в verification-results; Gradle формирует HTML/XML отчёты. Вставить числа выполненных, успешных, пропущенных и проваленных тестов из актуальной серии, а не из числа аннотаций.

[FIG:mos-08-unit.png|Рисунок 1 — Отчёт модульных тестов]

[FIG:mos-08-instrumented.png|Рисунок 2 — Отчёт инструментальных тестов]

## Вывод
Количество реализованных предметных тестов превышает минимум 20, охватываются корректные, ошибочные и граничные случаи. Ранняя серия подтверждена; финальный протокол нужен для актуальной версии.

## Исходный код
[ScenarioRulesTest.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/test/java/com/example/medicalatlascontrol/domain/ScenarioRulesTest.kt); [AtlasDaoTest.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/androidTest/java/com/example/medicalatlascontrol/AtlasDaoTest.kt); [CatalogSyncWorkerTest.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/androidTest/java/com/example/medicalatlascontrol/CatalogSyncWorkerTest.kt); [verify.ps1](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/scripts/verify.ps1).
