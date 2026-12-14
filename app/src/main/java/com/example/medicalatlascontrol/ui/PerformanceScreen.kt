package com.example.medicalatlascontrol.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.medicalatlascontrol.domain.demoScenarios

/** The same data and card composable in both modes; only list strategy differs. */
@Composable
fun PerformanceScreen(modifier: Modifier) {
    var mode by remember { mutableStateOf<String?>(null) }
    val data = remember {
        List(500) { index ->
            val template = demoScenarios[index % demoScenarios.size]
            template.copy(id = "bench-$index", title = "${index + 1}. " + template.title)
        }
    }
    Column(modifier.padding(12.dp)) {
        Text("Исследование производительности", style = MaterialTheme.typography.titleLarge)
        Text("500 синтетических карточек. Сравнение Column и LazyColumn.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(mode == "eager", { mode = "eager" }, label = { Text("Column") })
            FilterChip(mode == "lazy", { mode = "lazy" }, label = { Text("LazyColumn") })
            TextButton(onClick = { mode = null }) { Text("Сброс") }
        }
        key(mode) {
            when (mode) {
                "eager" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    data.forEach { ScenarioCard(it, false, false, true, {}, {}) }
                }
                "lazy" -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(data, key = { it.id }) { ScenarioCard(it, false, false, true, {}, {}) }
                }
                else -> Text("Выберите вариант. Команды не отправляются, данные в БД не изменяются.")
            }
        }
    }
}
