package com.jacopo.assistenteoperativo.device

import android.content.Context
import android.provider.MediaStore

/**
 * Gestisce la ricerca e l'accesso ai file nel dispositivo (Requirement 4 & 5).
 */
class FileManager(private val context: Context) {

    fun searchFiles(query: String): List<String> {
        val results = mutableListOf<String>()
        val projection = arrayOf(MediaStore.MediaColumns.DISPLAY_NAME)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$query%")

        val uris = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Files.getContentUri("external")
        )

        uris.forEach { uri ->
            context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                while (cursor.moveToNext() && results.size < 5) {
                    results.add(cursor.getString(nameColumn))
                }
            }
        }

        return results
    }
}