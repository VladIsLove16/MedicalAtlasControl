package com.example.medicalatlascontrol.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.medicalatlascontrol.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class AnatomyIllustration(val resource: Int, val title: String, val source: String) {
    HEART(R.drawable.atlas_heart, "Внутреннее строение сердца",
        "https://commons.wikimedia.org/wiki/File:2008_Internal_Anatomy_of_the_HeartN.jpg"),
    CORONARY(R.drawable.atlas_coronary, "Коронарные сосуды сердца",
        "https://commons.wikimedia.org/wiki/File:2014ab_Coronary_Blood_Vessels.jpg"),
    AORTA(R.drawable.atlas_aorta, "Аорта и её ветви",
        "https://commons.wikimedia.org/wiki/File:2121_Aorta.jpg");
}

internal fun illustrationForScenario(id: String): AnatomyIllustration? = when (id) {
    "cardiac", "orientation", "variation", "demo_ventricles", "demo_atria", "demo_valves", "demo_septum", "demo_cross_section" -> AnatomyIllustration.HEART
    "demo_coronary" -> AnatomyIllustration.CORONARY
    "demo_aorta", "demo_arch" -> AnatomyIllustration.AORTA
    else -> null
}

/** Static study reference, independent of user photos and the LAN API. */
@Composable
internal fun AnatomyIllustrationPanel(scenarioId: String) {
    val illustration = illustrationForScenario(scenarioId) ?: return
    val resources = LocalContext.current.resources
    val uriHandler = LocalUriHandler.current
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
