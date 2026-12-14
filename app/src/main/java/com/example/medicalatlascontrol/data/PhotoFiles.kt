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
