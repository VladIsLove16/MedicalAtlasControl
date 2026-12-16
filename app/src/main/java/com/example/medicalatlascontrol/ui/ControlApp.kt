package com.example.medicalatlascontrol.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import android.graphics.BitmapFactory
import com.example.medicalatlascontrol.data.PhotoFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medicalatlascontrol.*
import com.example.medicalatlascontrol.domain.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ControlApp(vm: ControlViewModel) {
    val s = vm.state
    BackHandler(s.screen != Screen.Connect && s.screen != Screen.Catalog) { vm.navigate(if (s.screen == Screen.Performance) Screen.Settings else Screen.Catalog) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.statusBarsPadding().fillMaxWidth().padding(18.dp, 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = MaterialTheme.colorScheme.onBackground, shape = RoundedCornerShape(12.dp)) {
                        Text("♡", color = Color(0xFFDCEEEE), fontSize = 26.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Medical Atlas Control", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(if (s.demo) "ПУЛЬТ ВЕДУЩЕГО · ДЕМО" else "ПУЛЬТ ВЕДУЩЕГО", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary)
                        Text("Версия ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(when { s.busy -> "Обмен данными…"; s.connected && s.demo -> "● Демо-подключение"; s.connected -> "● " + s.roomName; s.offline -> "○ Офлайн-каталог"; else -> "○ Нет подключения" },
                        color = if (s.connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    if (s.connected) TextButton(onClick = vm::disconnect, enabled = !s.busy) { Text("Разорвать") }
                    else if (s.screen != Screen.Connect) TextButton(onClick = vm::disconnect, enabled = !s.busy) { Text("Выбрать комнату") }
                }
                HorizontalDivider()
            }
        } },
        bottomBar = {
            if (s.screen != Screen.Connect) NavigationBar(containerColor = Color.White) {
                listOf(Triple(Screen.Catalog, "▤", "Каталог"), Triple(Screen.Remote, "▣", "Пульт"),
                    Triple(Screen.Journal, "◷", "Журнал"), Triple(Screen.Settings, "⚙", "Настройки")).forEach { (screen, icon, label) ->
                    NavigationBarItem(selected = s.screen == screen || (screen == Screen.Catalog && s.screen == Screen.Detail),
                        onClick = { vm.navigate(screen) }, icon = { Text(icon, fontSize = 22.sp) }, label = { Text(label) })
                }
            }
        }
    ) { padding ->
        key(s.screen) {
            val modifier = Modifier.padding(padding).fillMaxSize()
            when (s.screen) {
                Screen.Catalog -> Catalog(s, vm, modifier)
                Screen.Journal -> Journal(s, vm, modifier)
                Screen.Performance -> PerformanceScreen(modifier)
                else -> Column(modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (s.screen) {
                        Screen.Connect -> Connect(s, vm)
                        Screen.Detail -> Detail(s, vm)
                        Screen.Remote -> Remote(s, vm)
                        Screen.Settings -> Settings(s, vm)
                        else -> Unit
                    }
                    if (s.screen !in listOf(Screen.Connect, Screen.Remote) && s.notice.isNotBlank()) Banner(s.notice, s.notice.startsWith("Ошибка"))
                }
            }
        }
    }
    s.pending?.let { event ->
        AlertDialog(onDismissRequest = vm::cancel, title = { Text(event.title) },
            text = { Text(if (s.demo) "Подтвердить учебную команду в демонстрационном режиме?" else "Отправить учебную команду в комнату «" + s.roomName + "»?") },
            confirmButton = { Button(onClick = vm::confirm) { Text("Подтвердить") } },
            dismissButton = { TextButton(onClick = vm::cancel) { Text("Отмена") } })
    }
}

@Composable
private fun Title(title: String, sub: String) {
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun Banner(text: String, error: Boolean = false) {
    Surface(color = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Text(text, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall,
            color = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun Connect(s: ControlState, vm: ControlViewModel) {
    var advanced by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    Title("Доступные комнаты", "Выберите учебную станцию в локальной сети.")
    if (s.endpoint == null && s.notice.isNotBlank()) Banner(s.notice, s.notice.startsWith("Ошибка"))
    if ((LocalContext.current.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) {
        Banner("В этой сборке доступен демонстрационный и офлайн-режим. Сетевой режим предназначен для отладочного стенда.")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (s.discovery.searching) "Поиск в локальной сети" else "Поиск остановлен",
            color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
        if (s.discovery.searching) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        TextButton(onClick = vm::refreshRooms, enabled = !s.busy) { Text("Обновить") }
    }
    if (s.discovery.rooms.isEmpty()) Panel {
        Text("Комнаты пока не найдены", fontWeight = FontWeight.Bold)
        Text("Запустите Medical Atlas на компьютере. Телефон и компьютер должны быть в одной локальной сети.",
            style = MaterialTheme.typography.bodyMedium)
    }
    s.discovery.rooms.forEach { room ->
        Panel {
            Text("●  " + room.name, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Учебная станция Medical Atlas", style = MaterialTheme.typography.bodySmall)
            Button(onClick = { vm.chooseRoom(room.name) }, modifier = Modifier.fillMaxWidth(),
                enabled = s.discovery.resolving == null && !s.busy) {
                Text(if (s.discovery.resolving == room.name) "Определение адреса…" else "Выбрать комнату")
            }
        }
    }
    s.discovery.error?.let { Banner(it, true) }
    s.endpoint?.let { endpoint ->
        var code by remember(endpoint) { mutableStateOf("") }
        Panel {
            Text("Выбрано: " + endpoint.name, fontWeight = FontWeight.Bold)
            Text("Введите код, показанный на экране учебной станции.")
            OutlinedTextField(code, { code = it.filter { ch -> ch in '0'..'9' }.take(6) },
                label = { Text("Код комнаты") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                enabled = !s.busy, modifier = Modifier.fillMaxWidth())
            Button(onClick = { focusManager.clearFocus(); vm.pair(code); code = "" }, enabled = !s.busy &&
                s.discovery.resolving == null && code.length == 6, modifier = Modifier.fillMaxWidth()) {
                Text(if (s.busy) "Подключение…" else "Подключиться")
            }
            if (s.busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (s.notice.isNotBlank()) Banner(s.notice, s.notice.startsWith("Ошибка"))
            Text("Используйте только доверенную учебную сеть.", style = MaterialTheme.typography.bodySmall)
        }
    }
    TextButton(onClick = { advanced = !advanced }, modifier = Modifier.fillMaxWidth()) {
        Text(if (advanced) "Скрыть ручное подключение" else "Расширенные настройки")
    }
    if (advanced) Panel {
        Text("Ручное подключение", fontWeight = FontWeight.Bold)
        OutlinedTextField(s.ip, vm::setIp, label = { Text("IP-адрес") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(s.port, vm::setPort, label = { Text("Порт") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = vm::useManualAddress, enabled = !s.busy && s.discovery.resolving == null, modifier = Modifier.fillMaxWidth()) {
            Text("Использовать адрес")
        }
    }
    HorizontalDivider()
    OutlinedButton(onClick = vm::openCache, enabled = !s.busy, modifier = Modifier.fillMaxWidth()) { Text("Открыть сохранённый каталог") }
    OutlinedButton(onClick = vm::connectDemo, enabled = !s.busy, modifier = Modifier.fillMaxWidth()) { Text("Попробовать без подключения") }
    Text("Демонстрационный режим: не требует компьютера, команды выполняются локально.",
        color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Catalog(s: ControlState, vm: ControlViewModel, modifier: Modifier) {
    val list = remember(s.catalog, s.query, s.favorites, s.onlyFavorites) {
        ScenarioRules.filter(s.catalog, s.query, s.favorites, s.onlyFavorites)
    }
    val reviews = remember(s.marks) { s.marks.filter { it.needsReview }.map { it.scenarioId }.toSet() }
    LazyColumn(modifier, contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("catalog-header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Title("Каталог сценариев", "Выберите учебный сценарий.")
                if (s.offline || !s.connected) Banner("Сохранённые данные. Управление без подключения недоступно.")
                s.cachedAt?.let { Text("Обновлено: " + SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(it)),
                    style = MaterialTheme.typography.bodySmall) }
                OutlinedTextField(s.query, vm::search, label = { Text("Поиск сценариев") },
                    placeholder = { Text("Например: аорта, лёгочный ствол") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        if (s.query.isNotEmpty()) TextButton(onClick = { vm.search("") }) { Text("×") }
                    })
                Text("Найдено: ${list.size} из ${s.catalog.size}", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!s.onlyFavorites, { vm.favoritesOnly(false) }, label = { Text("Все") })
                    FilterChip(s.onlyFavorites, { vm.favoritesOnly(true) }, label = { Text("Избранное") })
                    TextButton(onClick = vm::refreshCatalog, enabled = !s.busy && (s.demo || s.roomId != null)) { Text("Обновить") }
                }
                if (s.busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (s.notice.isNotBlank()) Banner(s.notice, s.notice.startsWith("Ошибка"))
                if (list.isEmpty() && !s.busy) Banner("Нет подходящих сценариев.")
            }
        }
        items(list, key = { "scenario:" + it.id }) { scenario ->
            ScenarioCard(scenario, scenario.id in s.favorites, scenario.id in reviews, !s.busy,
                onDetail = { vm.detail(scenario) }, onFavorite = { vm.toggleFavorite(scenario.id) })
        }
    }
}

@Composable
internal fun ScenarioCard(scenario: Scenario, favorite: Boolean, review: Boolean, enabled: Boolean,
                          onDetail: () -> Unit, onFavorite: () -> Unit) {
    Panel {
        Row(verticalAlignment = Alignment.Top) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp)) {
                Text(scenario.icon, fontSize = 24.sp, modifier = Modifier.padding(10.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(scenario.title, fontWeight = FontWeight.Bold)
                Text(scenario.description, style = MaterialTheme.typography.bodySmall)
                if (review) Text("Требует проверки", color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = onDetail, enabled = enabled) { Text("Подробнее →") }
            }
            TextButton(onClick = onFavorite, enabled = enabled) {
                Text(if (favorite) "★" else "☆", fontSize = 22.sp)
            }
        }
    }
}

@Composable
private fun Detail(s: ControlState, vm: ControlViewModel) {
    val scenario = s.selected ?: return
    TextButton(onClick = { vm.navigate(Screen.Catalog) }) { Text("← Каталог") }
    Title(scenario.title, "Карточка учебного сценария")
    Panel {
        Text("Демонстрационный", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Text("Описание", fontWeight = FontWeight.Bold)
        Text(scenario.description)
        Text("Доступные события", fontWeight = FontWeight.Bold)
        scenario.events.forEach { Text(it.title); HorizontalDivider() }
    }
    Button(onClick = vm::prepare, enabled = !s.busy, modifier = Modifier.fillMaxWidth()) { Text("Открыть пульт") }
    OutlinedButton(onClick = { vm.toggleFavorite(scenario.id) }, enabled = !s.busy, modifier = Modifier.fillMaxWidth()) {
        Text(if (scenario.id in s.favorites) "Убрать из избранного" else "Добавить в избранное")
    }
    key(scenario.id) { AnatomyIllustrationPanel(scenario.id) }
    val mark = s.marks.find { it.scenarioId == scenario.id }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.attachPhoto(scenario.id, uri)
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Требует проверки", modifier = Modifier.weight(1f))
            Switch(checked = mark?.needsReview == true, enabled = !s.busy,
                onCheckedChange = { vm.toggleReview(scenario.id) })
        }
        if (mark?.needsReview == true) {
            Text("Фото замечания (без данных пациента)", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { picker.launch(arrayOf("image/*")) }, enabled = !s.busy) { Text("Прикрепить фото") }
        }
        mark?.photo?.let { name ->
            LocalPhoto(name)
            TextButton(onClick = { vm.removePhoto(scenario.id) }, enabled = !s.busy) { Text("Удалить фото") }
        }
    }
}

@Composable
private fun LocalPhoto(name: String) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, name) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val path = PhotoFiles(context).file(name).path
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
    }
    bitmap?.let { Image(it.asImageBitmap(), contentDescription = "Прикреплённое фото",
        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp), contentScale = ContentScale.Fit) }
}

@Composable
private fun Remote(s: ControlState, vm: ControlViewModel) {
    Title("Пульт ведущего", "Управление учебной симуляцией")
    if (s.notice.isNotBlank()) Banner(s.notice, s.notice.startsWith("Ошибка"))
    if (!s.demo && s.roomId != null) {
        OutlinedButton(onClick = vm::refreshCatalog, enabled = !s.busy, modifier = Modifier.fillMaxWidth()) {
            Text("Обновить состояние и связь")
        }
    }
    if (s.busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    val scenario = s.active
    if (scenario == null) {
        Banner("Сначала выберите сценарий в каталоге.")
        Button(onClick = { vm.navigate(Screen.Catalog) }) { Text("Открыть каталог") }
        return
    }
    if (!s.connected) Banner("Нет подключения. Команды заблокированы.", true)
    Panel {
        Text(scenario.title, fontWeight = FontWeight.Bold)
        Text(s.run.title, color = MaterialTheme.colorScheme.primary)
        val main = when (s.run) {
            RunState.Ready, RunState.Finished -> ScenarioEvent.Start
            RunState.Running -> ScenarioEvent.Pause
            RunState.Paused -> ScenarioEvent.Resume
        }
        Button(onClick = { vm.request(main) }, enabled = ScenarioRules.allowed(s.run, scenario, s.connected && !s.busy, main),
            modifier = Modifier.fillMaxWidth()) { Text(main.title) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.request(ScenarioEvent.Restart) }, modifier = Modifier.weight(1f),
                enabled = ScenarioRules.allowed(s.run, scenario, s.connected && !s.busy, ScenarioEvent.Restart)) { Text("Перезапуск") }
            OutlinedButton(onClick = { vm.request(ScenarioEvent.Stop) }, modifier = Modifier.weight(1f),
                enabled = ScenarioRules.allowed(s.run, scenario, s.connected && !s.busy, ScenarioEvent.Stop),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Завершить") }
        }
    }
    Text("Учебные события", fontWeight = FontWeight.Bold)
    scenario.events.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { event ->
                FilledTonalButton(onClick = { vm.request(event) },
                    enabled = ScenarioRules.allowed(s.run, scenario, s.connected && !s.busy, event),
                    modifier = Modifier.weight(1f).heightIn(min = 70.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer)) { Text(event.title) }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    s.records.firstOrNull()?.let { record -> Panel {
        Text("Последняя команда", fontWeight = FontWeight.Bold)
        Text(record.event.title)
        Text(record.resultLabel)
    } }
}

@Composable
private fun Journal(s: ControlState, vm: ControlViewModel, modifier: Modifier) {
    var clear by remember { mutableStateOf(false) }
    val format = remember { SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()) }
    LazyColumn(modifier, contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Title("Журнал", "Локальная история команд комнаты")
                if (s.notice.isNotBlank()) Banner(s.notice, s.notice.startsWith("Ошибка"))
                if (s.records.isEmpty()) Banner("Команд пока нет.")
                else TextButton(onClick = { clear = true }, enabled = !s.busy) { Text("Очистить журнал") }
                Panel {
                    Text("Заметка о занятии", fontWeight = FontWeight.Bold)
                    OutlinedTextField(s.note, vm::note, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Без персональных данных") }, minLines = 2)
                    Button(onClick = vm::saveNote, enabled = !s.busy) { Text("Сохранить") }
                    Text("Заметка хранится локально. Фото прикрепляются к карточке сценария.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        items(s.records) { r ->
            Panel {
                Text(r.event.title, fontWeight = FontWeight.Bold)
                Text(r.scenario + " · " + format.format(Date(r.time)), style = MaterialTheme.typography.bodySmall)
                Text(r.resultLabel, color = if (r.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            }
        }
    }
    if (clear) AlertDialog(onDismissRequest = { clear = false }, title = { Text("Очистить журнал?") },
        text = { Text("Локальные записи этой комнаты будут удалены.") },
        confirmButton = { Button(onClick = { vm.clearJournal(); clear = false }, enabled = !s.busy) { Text("Очистить") } },
        dismissButton = { TextButton(onClick = { clear = false }) { Text("Отмена") } })
}

@Composable
private fun Settings(s: ControlState, vm: ControlViewModel) {
    Title("Настройки", "Подключение и диагностика")
    Panel {
        Text(when { s.demo -> "Режим: локальная демонстрация"; s.connected -> "Комната: " + s.roomName; else -> "Нет подключения" })
        OutlinedButton(onClick = vm::disconnect, enabled = !s.busy) { Text("Выбрать комнату") }
        if (!s.demo && s.roomId != null) {
            OutlinedButton(onClick = vm::syncNow, enabled = !s.busy) { Text("Фоновая синхронизация сейчас") }
            Text("Фоновое обновление каталога: интервал 15 минут, без кода управления. При смене адреса или перезапуске станции выберите её заново.", style = MaterialTheme.typography.bodySmall)
        }
        if (s.demo) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Имитировать ошибку следующей команды", modifier = Modifier.weight(1f))
            Switch(checked = s.failNext, onCheckedChange = { vm.toggleFailure() })
        }
    }
    if ((LocalContext.current.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
        OutlinedButton(onClick = { vm.navigate(Screen.Performance) }, enabled = !s.busy, modifier = Modifier.fillMaxWidth()) { Text("Нагрузочный тест интерфейса") }
    }
    Banner("Учебная демонстрация, не медицинское изделие.")
}
