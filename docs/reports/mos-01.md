# Лабораторная работа № 1

**Дисциплина:** Мобильные операционные системы

**Тема:** Настройка среды разработки Android

**Проект:** Medical Atlas Control — «Пульт ведущего»

**Исполнитель:** Перевозчиков Владислав Юрьевич

**Год:** 2026

## Цель и задание
Освоить настройку Android Studio, создать проект на Kotlin и Jetpack Compose, изучить основные файлы, запустить его на устройстве или эмуляторе, изменить интерфейс и повторно запустить.

## Ход работы
В Android Studio создан нативный проект Medical Atlas Control. Модуль app содержит исходный код и ресурсы, build.gradle.kts определяет параметры сборки, манифест — компоненты и разрешения, MainActivity создаёт Compose-интерфейс, а ControlViewModel управляет состоянием приложения. Исходные данные сценариев и правила команд выделены в domain, сетевой обмен — в network, локальное хранение — в data, интерфейс — в ui. Для сборки используется Gradle Wrapper.

Рабочая среда: Windows, Android Studio со встроенным JDK 21.0.7, эмулятор Medium Phone API 36 (Android 16, 1080 × 2400). В проекте указаны minSdk 26, compileSdk и targetSdk 36, Kotlin 2.0.21, AGP 8.13.2 и JVM target 11. JDK для запуска Gradle и целевая версия байткода не являются одной величиной.

## Листинг 1 — параметры приложения

```kotlin
defaultConfig {
    applicationId = "com.example.medicalatlascontrol"
    minSdk = 26
    targetSdk = 36
    versionCode = 3
    versionName = "1.0.2"
}
```

## Листинг 2 — точка входа приложения

```kotlin
override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "onCreate")
        enableEdgeToEdge()
        vm = ViewModelProvider(this)[ControlViewModel::class.java]
        setContent {
            MedicalAtlasControlTheme(darkTheme = false, dynamicColor = false) {
                ControlApp(vm)
            }
        }
    }
```

## Проверка и результат
16 декабря 2026 г. команда gradlew.bat assembleDebug test --rerun-tasks завершилась успешно. Файл app/build/outputs/apk/debug/app-debug.apk занимает 11 395 044 байта. На эмуляторе через ADB проверены версия установленного приложения 1.0.2 (3) и запуск MainActivity. На первом экране видны поиск комнат и переход в демонстрационный режим.

[FIG:mos-01-start.png|Рисунок 1 — Запуск приложения на эмуляторе]

## Вывод
Среда разработки настроена, нативное Android-приложение создано и запущено; повторный запуск после изменений подтверждён.

## Исходный код
[build.gradle.kts](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/build.gradle.kts); [MainActivity.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/MainActivity.kt).
