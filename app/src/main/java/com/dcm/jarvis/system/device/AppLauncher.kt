package com.dcm.jarvis.system.device

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo

/** Localiza y abre aplicaciones instaladas por nombre hablado. */
class AppLauncher(private val context: Context) {

    private data class Entry(val label: String, val packageName: String)

    private val knownPackages = mapOf(
        "whatsapp" to "com.whatsapp",
        "whatsapp business" to "com.whatsapp.w4b",
        "youtube" to "com.google.android.youtube",
        "youtube music" to "com.google.android.apps.youtube.music",
        "instagram" to "com.instagram.android",
        "facebook" to "com.facebook.katana",
        "messenger" to "com.facebook.orca",
        "telegram" to "org.telegram.messenger",
        "spotify" to "com.spotify.music",
        "netflix" to "com.netflix.mediaclient",
        "tiktok" to "com.zhiliaoapp.musically",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "gmail" to "com.google.android.gm",
        "correo" to "com.google.android.gm",
        "chrome" to "com.android.chrome",
        "calculadora" to "com.google.android.calculator",
        "calendario" to "com.google.android.calendar",
        "reloj" to "com.google.android.deskclock",
        "ajustes" to "com.android.settings",
        "configuracion" to "com.android.settings",
        "play store" to "com.android.vending",
        "camara" to "com.android.camera"
    )

    private fun installedApps(): List<Entry> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved: List<ResolveInfo> = runCatching {
            context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        }.getOrDefault(emptyList())
        return resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            val label = info.loadLabel(context.packageManager).toString()
            Entry(label, pkg)
        }.distinctBy { it.packageName }
    }

    fun openByName(rawQuery: String): Result {
        val query = normalize(rawQuery)
        if (query.isBlank()) return Result.Failure("No dijiste qué aplicación abrir.")

        val apps = installedApps()
        val byLabel = apps.firstOrNull { normalize(it.label) == query }
            ?: apps.firstOrNull { normalize(it.label).startsWith(query) }
            ?: apps.firstOrNull { normalize(it.label).contains(query) }
        if (byLabel != null) return launch(byLabel.packageName, byLabel.label)

        knownPackages.entries.firstOrNull { query.contains(it.key) || it.key.contains(query) }?.let { entry ->
            if (apps.any { it.packageName == entry.value } || isInstalled(entry.value)) {
                val label = apps.firstOrNull { it.packageName == entry.value }?.label ?: entry.key
                return launch(entry.value, label)
            }
        }
        return Result.Failure("No encontré una app llamada \"$rawQuery\" en este teléfono.")
    }

    private fun isInstalled(pkg: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    }.getOrDefault(false)

    private fun launch(pkg: String, label: String): Result {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: return Result.Failure("No pude abrir $label.")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            Result.Success("Abriendo $label.")
        }.getOrElse { Result.Failure("Android bloqueó la apertura de $label.") }
    }

    fun normalize(text: String): String = text.lowercase()
        .replace(Regex("[áàä]"), "a")
        .replace(Regex("[éèë]"), "e")
        .replace(Regex("[íìï]"), "i")
        .replace(Regex("[óòö]"), "o")
        .replace(Regex("[úùü]"), "u")
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    sealed class Result {
        data class Success(val message: String) : Result()
        data class Failure(val message: String) : Result()
    }
}
