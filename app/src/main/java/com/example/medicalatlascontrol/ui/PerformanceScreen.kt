package com.example.medicalatlascontrol.ui

import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.example.medicalatlascontrol.domain.demoScenarios
import java.util.Locale

private data class Trial(val id: Int, val mode: String, val startedNs: Long)
private data class Sample(val id: Int, val mode: String, val ms: Double)

/** Same 500 cards in each mode. Measures tap-to-first-list-layout, NOT display presentation. */
@Composable
fun PerformanceScreen(modifier: Modifier) {
    var trial by remember { mutableStateOf<Trial?>(null) }
    var sequence by remember { mutableIntStateOf(0) }
    var samples by remember { mutableStateOf(emptyList<Sample>()) }
    val view = LocalView.current
    val data = remember {
        val templates = demoScenarios.take(3)
        List(500) { index ->
            val template = templates[index % templates.size]
            template.copy(id = "bench-$index", title = "${index + 1}. " + template.title)
        }
    }
    fun begin(mode: String) {
        sequence++
        trial = Trial(sequence, mode, SystemClock.elapsedRealtimeNanos())
    }
    fun fmt(ms: Double) = String.format(Locale.US, "%.2f", ms)
    fun median(mode: String): String {
        val values = samples.filter { it.mode == mode }.map { it.ms }.sorted()
        if (values.isEmpty()) return "—"
        val mid = values.size / 2
        return fmt(if (values.size % 2 == 0) (values[mid - 1] + values[mid]) / 2 else values[mid])
    }
    Column(modifier.padding(12.dp)) {
        Text("Исследование производительности", style = MaterialTheme.typography.titleLarge)
        Text("500 карточек. Время от нажатия до первого layout списка, мс.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(trial?.mode == "eager", { begin("eager") }, label = { Text("Column") })
            FilterChip(trial?.mode == "lazy", { begin("lazy") }, label = { Text("LazyColumn") })
            TextButton(onClick = { trial = null }) { Text("Сброс") }
        }
        val last = samples.lastOrNull()
        Text(if (last == null) "Последний замер: —" else
            "Последний замер: " + (if (last.mode == "eager") "Column" else "LazyColumn") +
                " " + fmt(last.ms) + " мс")
        Text("Медиана Column: ${median("eager")} мс (n=${samples.count { it.mode == "eager" }})")
        Text("Медиана LazyColumn: ${median("lazy")} мс (n=${samples.count { it.mode == "lazy" }})")
        TextButton(onClick = { trial = null; samples = emptyList() }) { Text("Очистить замеры") }
        val current = trial
        if (current == null) {
            Text("Выберите вариант. Команды не отправляются, данные в БД не изменяются.")
        } else key(current.id) {
            val recorded = remember { booleanArrayOf(false) }
            val measured = Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { coordinates ->
                if (!recorded[0] && coordinates.size.width > 0 && coordinates.size.height > 0) {
                    recorded[0] = true
                    val elapsed = (SystemClock.elapsedRealtimeNanos() - current.startedNs) / 1_000_000.0
                    view.post {
                        if (trial?.id == current.id) {
                            samples = samples + Sample(current.id, current.mode, elapsed)
                            Log.i("AtlasPerf", "trial=${current.id},mode=${current.mode},cards=500,first_layout_ms=${fmt(elapsed)}")
                        }
                    }
                }
            }
            if (current.mode == "eager") {
                Column(measured.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    data.forEach { ScenarioCard(it, false, false, true, {}, {}) }
                }
            } else {
                LazyColumn(measured, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(data, key = { it.id }) { ScenarioCard(it, false, false, true, {}, {}) }
                }
            }
        }
    }
}
