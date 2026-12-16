# Лабораторная работа № 3

**Дисциплина:** Мобильные операционные системы

**Тема:** Изучение жизненного цикла Android-приложения и его компонентов

**Проект:** Medical Atlas Control — «Пульт ведущего»

**Исполнитель:** Перевозчиков Владислав Юрьевич

**Год:** 2026

## Цель и задание
Реализовать логирование основных этапов жизненного цикла Activity, исследовать переходы между экранами, сворачивание, возврат, изменение ориентации и пересоздание Activity.

## Ход работы
MainActivity наследуется от ComponentActivity и вызывает ViewModelProvider, после чего устанавливает Compose-интерфейс. Тег AtlasLifecycle используется для регистрации методов onCreate, onStart, onResume, onPause, onStop, onDestroy, onRestart, onSaveInstanceState и onRestoreInstanceState. ViewModel получает сигнал о переднем плане, чтобы управлять поиском станций и проверкой соединения. Переход между Compose-экранами внутри одной Activity изменяет состояние Screen, а не создаёт вторую Activity; отдельный тег AtlasNavigation предназначен для отслеживания навигации.

## Листинг 1 — обработчики жизненного цикла

```kotlin
package com.example.medicalatlascontrol

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.medicalatlascontrol.ui.ControlApp
import com.example.medicalatlascontrol.ui.theme.MedicalAtlasControlTheme

class MainActivity : ComponentActivity() {
    private lateinit var vm: ControlViewModel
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
    override fun onRestart() { super.onRestart(); Log.d(TAG, "onRestart") }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        Log.d(TAG, "onSaveInstanceState")
    }
    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        Log.d(TAG, "onRestoreInstanceState")
    }
    override fun onStart() { super.onStart(); Log.d(TAG, "onStart"); vm.setForeground(true) }
    override fun onResume() { super.onResume(); Log.d(TAG, "onResume") }
    override fun onPause() { Log.d(TAG, "onPause"); super.onPause() }
    override fun onStop() { Log.d(TAG, "onStop"); vm.setForeground(false); super.onStop() }
    override fun onDestroy() { Log.d(TAG, "onDestroy"); super.onDestroy() }
    companion object { const val TAG = "AtlasLifecycle" }
}
```

## Анализ наблюдений 15.12.2026
| Сценарий | Наблюдавшаяся последовательность |
| --- | --- |
| Запуск нового процесса | onCreate → onStart → onResume |
| Сворачивание и возврат (тот же PID 24617) | onPause → onStop → onSaveInstanceState → onRestart → onStart → onResume |
| Поворот (тот же PID 24617) | onPause → onStop → onSaveInstanceState → onDestroy → onCreate → onStart → onRestoreInstanceState → onResume |
| Уничтожение прежней Activity и новый процесс | onPause → onStop → onSaveInstanceState → onDestroy; новый PID: onCreate → onStart → onResume |

При повороте в наблюдаемой серии onPause зарегистрирован в 17:17:40.233, onResume — в 17:17:40.650; разность составляет 417 мс. Это интервал между логами, не измерение фактического появления изображения. Точная последовательность сохранения состояния зависит от версии ОС и ситуации.

При навигации к карточке и обратно в одноактивностной архитектуре ожидается отсутствие пересоздания Activity; отдельная выгрузка AtlasNavigation одновременно с AtlasLifecycle не представлена. Для её проверки использовать фильтр `tag:AtlasLifecycle | tag:AtlasNavigation`.

[FIG:mos-03-lifecycle.png|Рисунок 1 — Logcat при сворачивании и возврате]

[FIG:mos-03-rotation.png|Рисунок 2 — Logcat при изменении ориентации]

## Вывод
Логирование подтвердило повторное использование Activity при возврате из фона и пересоздание при повороте. Навигация Compose отделена от жизненного цикла Activity; отдельный сценарий навигации требует фиксации.

## Исходный код
[MainActivity.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/MainActivity.kt); [ControlViewModel.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/ControlViewModel.kt).
