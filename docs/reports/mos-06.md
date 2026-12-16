# Лабораторная работа № 6

**Дисциплина:** Мобильные операционные системы

**Тема:** Прикрепление фотографий к бракованным товарам

**Проект:** Medical Atlas Control — «Пульт ведущего»

**Исполнитель:** Перевозчиков Владислав Юрьевич

**Год:** 2026

## Цель и задание
Освоить выбор фото через системные средства Android, привязку к отмеченному элементу, хранение файла и его пути в Room, отображение после перезапуска. В проекте фотография относится к сценарию, требующему проверки; реальные данные пациентов не используются.

## Ход работы
Фото выбирается системным диалогом OpenDocument. Приложение копирует файл в собственное закрытое хранилище, ограничивает объём 10 МиБ, записывает путь в Room и отображает изображение. Для декодирования используются предварительное чтение размеров и уменьшение разрешения до целевого размера порядка 1024 пикселей; операции выполняются вне UI-потока. В БД хранится путь, а не BLOB изображения. Отметку и фото можно изменить или удалить.

## Листинг 1 — работа с локальными фотографиями

```kotlin
package com.example.medicalatlascontrol.data

import android.content.Context
import android.net.Uri
import android.graphics.BitmapFactory
import java.io.File
import java.io.IOException
import java.util.UUID

/** Copy selected teaching images into private storage, without broad gallery permissions. */
class PhotoFiles(private val context: Context) {
    private val directory get() = File(context.filesDir, "scenario-photos").apply { mkdirs() }
    fun import(uri: Uri): String {
        require(uri.scheme == "content")
        require(context.contentResolver.getType(uri)?.startsWith("image/") == true)
        val name = UUID.randomUUID().toString() + ".img"
        val file = File(directory, name)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(8192)
                    var size = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        size += n
                        if (size > 10L * 1024 * 1024) throw IOException("Image too large")
                        out.write(buffer, 0, n)
                    }
                }
            } ?: throw IOException("Image unavailable")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0)
            return name
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }
    fun file(name: String): File {
        require(Regex("[0-9a-f-]{36}\\.img").matches(name))
        return File(directory, name)
    }
    fun delete(name: String?) { if (name != null) runCatching { file(name).delete() } }
}
```

## Проверка и результат
Через OpenDocument выбран тестовый файл Atlas.png размером 15 323 байта с иконкой приложения. После холодного запуска изображение снова появилось в карточке. SHA-256 исходного PNG и копии в scenario-photos совпали. При удалении изображения каталог файлов опустел, а поле photo в Room стало NULL. [Контрольные суммы](evidence/checks/photo.txt) приведены в материалах проверки.

[FIG:mos-06-picker.png|Рисунок 1 — Системный выбор изображения]

[FIG:mos-06-photo.png|Рисунок 2 — Прикреплённое фото в карточке сценария]

## Вывод
Реализовано прикрепление фото с сохранением локального файла и ссылки в Room; после перезапуска приложение прочитало сохранённый файл.

## Исходный код
[PhotoFiles.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/data/PhotoFiles.kt); [AtlasDatabase.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/data/AtlasDatabase.kt); [ControlApp.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/ui/ControlApp.kt).
