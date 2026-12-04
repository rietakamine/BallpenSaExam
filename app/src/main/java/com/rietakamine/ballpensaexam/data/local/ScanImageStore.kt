package com.rietakamine.ballpensaexam.data.local

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Flattened sheet photos live in app-private storage; the DB only keeps the path. */
class ScanImageStore(context: Context) {
    private val dir = File(context.filesDir, "scans").apply { mkdirs() }

    suspend fun save(bitmap: Bitmap, examId: Long): String = withContext(Dispatchers.IO) {
        val file = File(dir, "exam${examId}_${UUID.randomUUID()}.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        file.absolutePath
    }

    fun delete(path: String) {
        File(path).delete()
    }
}