package com.dcm.jarvis.system.device

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

data class ContactMatch(val displayName: String, val number: String)

/** Busca un contacto por nombre en la agenda del dispositivo. */
class ContactResolver(private val context: Context) {

    fun hasPermission(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED

    fun find(name: String): ContactMatch? {
        if (!hasPermission()) return null
        val query = normalize(name)
        if (query.isBlank()) return null
        val uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(name))
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val direct = runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    ContactMatch(cursor.getString(0) ?: name, cursor.getString(1) ?: "")
                } else null
            }
        }.getOrNull()
        if (direct != null) return direct

        val all = runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection, null, null, null
            )?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val display = cursor.getString(0) ?: continue
                        val number = cursor.getString(1) ?: continue
                        add(ContactMatch(display, number))
                    }
                }
            }.orEmpty()
        }.getOrDefault(emptyList())

        return all.firstOrNull { normalize(it.displayName) == query }
            ?: all.firstOrNull { normalize(it.displayName).startsWith(query) }
            ?: all.firstOrNull { normalize(it.displayName).contains(query) }
    }

    private fun normalize(text: String): String = text.lowercase()
        .replace(Regex("[áàä]"), "a")
        .replace(Regex("[éèë]"), "e")
        .replace(Regex("[íìï]"), "i")
        .replace(Regex("[óòö]"), "o")
        .replace(Regex("[úùü]"), "u")
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}
