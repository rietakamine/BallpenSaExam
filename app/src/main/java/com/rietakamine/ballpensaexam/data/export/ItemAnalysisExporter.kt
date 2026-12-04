package com.rietakamine.ballpensaexam.data.export

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ItemAnalysisExporter(private val resolver: ContentResolver) {
    suspend fun write(uri: Uri, text: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val out = resolver.openOutputStream(uri, "wt") ?: error("Couldn't open the file.")
            out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        }
    }
}
