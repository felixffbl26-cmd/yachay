package com.yachay.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Una versión publicada en GitHub. */
data class Release(val version: String, val notes: String, val apkUrl: String, val apkBytes: Long)

sealed interface UpdateState {
    data object Idle : UpdateState

    data object Checking : UpdateState

    data object UpToDate : UpdateState

    data class Available(val release: Release) : UpdateState

    data class Downloading(val release: Release, val progress: Float) : UpdateState

    /** Bajada y verificada: falta que el usuario toque "Instalar" (Android lo exige). */
    data class Ready(val release: Release, val apk: File) : UpdateState

    data class Failed(val message: String) : UpdateState
}

/**
 * Actualiza Yachay desde las versiones publicadas en GitHub.
 *
 * Al abrir la app revisa (como mucho cada 6 horas) si hay una versión nueva; si la hay y el
 * teléfono está en wifi, la baja sola y comprueba que viene firmada con la misma clave que la app
 * instalada. Android no deja instalar sin permiso del usuario: queda un solo toque, "Instalar".
 */
class Updater(private val context: Context) {
    private val prefs = context.getSharedPreferences("actualizaciones", Context.MODE_PRIVATE)
    private val dir = File(context.cacheDir, "update").apply { mkdirs() }
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    var autoUpdate: Boolean
        get() = prefs.getBoolean("auto", true)
        set(value) = prefs.edit().putBoolean("auto", value).apply()

    val currentVersion: String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0"

    /** Lo que se hace al abrir la app. */
    suspend fun onAppStart() {
        rememberDownloaded()
        if (!autoUpdate) return
        val last = prefs.getLong("ultima_revision", 0)
        if (System.currentTimeMillis() - last < CHECK_EVERY_MS) return
        val release = check(quiet = true) ?: return
        if (isUnmetered()) download(release)
    }

    /** Busca una versión nueva. Devuelve la versión si hay una más nueva que la instalada. */
    suspend fun check(quiet: Boolean = false): Release? =
        withContext(Dispatchers.IO) {
            if (!quiet) _state.value = UpdateState.Checking
            try {
                val c = URL(LATEST_URL).openConnection() as HttpURLConnection
                c.connectTimeout = 15_000
                c.readTimeout = 20_000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                if (c.responseCode == 404) {
                    if (_state.value !is UpdateState.Ready) _state.value = UpdateState.UpToDate
                    return@withContext null
                }
                if (c.responseCode != 200) error("GitHub respondió ${c.responseCode}")
                val json = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                prefs.edit().putLong("ultima_revision", System.currentTimeMillis()).apply()
                val version = json.optString("tag_name").removePrefix("v").trim()
                val assets = json.optJSONArray("assets")
                val apks = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }.filter { it.optString("name").endsWith(".apk") }
                // El APK del procesador de este teléfono (más liviano); si no hay, el universal.
                val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
                val apk = apks.firstOrNull { abi.isNotEmpty() && it.optString("name").contains(abi) } ?: apks.firstOrNull { it.optString("name").contains("universal") } ?: apks.firstOrNull()
                if (apk == null || !isNewer(version, currentVersion)) {
                    if (_state.value !is UpdateState.Ready) _state.value = UpdateState.UpToDate
                    return@withContext null
                }
                val release = Release(version, json.optString("body").trim(), apk.getString("browser_download_url"), apk.optLong("size"))
                // Si ya estaba bajada de antes, queda lista sin volver a bajarla.
                val file = apkFile(release)
                _state.value = if (file.exists() && file.length() == release.apkBytes && verify(file)) UpdateState.Ready(release, file) else UpdateState.Available(release)
                release
            } catch (e: Exception) {
                // Una revisión fallida (sin internet) no borra una versión que ya quedó bajada.
                if (_state.value is UpdateState.Ready) return@withContext null
                _state.value = if (quiet) UpdateState.Idle else UpdateState.Failed(if (e is java.net.UnknownHostException) "Sin internet." else e.message ?: "No se pudo revisar.")
                null
            }
        }

    private fun apkFile(r: Release) = File(dir, "yachay-${r.version}.apk")

    /** Si quedó bajada una versión nueva (de otra vez que se abrió la app), queda lista para instalar. */
    private suspend fun rememberDownloaded() =
        withContext(Dispatchers.IO) {
            val files = dir.listFiles()?.filter { it.name.startsWith("yachay-") && it.name.endsWith(".apk") }.orEmpty()
            for (f in files) {
                val version = f.name.removePrefix("yachay-").removeSuffix(".apk")
                if (isNewer(version, currentVersion) && verify(f)) {
                    _state.value = UpdateState.Ready(Release(version, prefs.getString("notas_$version", "") ?: "", "", f.length()), f)
                    return@withContext
                }
                f.delete() // ya instalada o dañada
            }
        }

    suspend fun download(release: Release) =
        withContext(Dispatchers.IO) {
            val current = _state.value
            if (current is UpdateState.Downloading || current is UpdateState.Ready) return@withContext
            _state.value = UpdateState.Downloading(release, 0f)
            val file = apkFile(release)
            try {
                dir.listFiles()?.filter { it != file }?.forEach { it.delete() }
                val c = URL(release.apkUrl).openConnection() as HttpURLConnection
                c.connectTimeout = 20_000
                c.readTimeout = 60_000
                val total = c.contentLengthLong.takeIf { it > 0 } ?: release.apkBytes
                c.inputStream.use { input ->
                    FileOutputStream(file).use { out ->
                        val buf = ByteArray(128 * 1024)
                        var done = 0L
                        var last = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (done - last > 512 * 1024) {
                                last = done
                                _state.value = UpdateState.Downloading(release, if (total > 0) done.toFloat() / total else 0f)
                            }
                        }
                    }
                }
                if (!verify(file)) {
                    file.delete()
                    error("La actualización no viene firmada por Yachay. No se instaló.")
                }
                prefs.edit().putString("notas_${release.version}", release.notes).apply()
                _state.value = UpdateState.Ready(release, file)
            } catch (e: Exception) {
                file.delete()
                _state.value = UpdateState.Failed(e.message ?: "Falló la descarga.")
            }
        }

    /** El APK es de esta app, es más nuevo y está firmado con la misma clave que la instalada. */
    @Suppress("DEPRECATION")
    private fun verify(file: File): Boolean =
        runCatching {
            val pm = context.packageManager
            // En algunos Android 9 el archivo no trae "signingInfo": se prueba también la forma vieja.
            fun signers(flags: Int, info: (Int) -> android.content.pm.PackageInfo?): Set<String> {
                val p = info(flags) ?: return emptySet()
                val new = if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else null
                return (new ?: p.signatures)?.map { it.toCharsString() }?.toSet() ?: emptySet()
            }
            val archive = pm.getPackageArchiveInfo(file.absolutePath, 0) ?: return false
            if (archive.packageName != context.packageName) return false
            val installed = signers(PackageManager.GET_SIGNATURES) { pm.getPackageInfo(context.packageName, it) }
            val flagsList = buildList {
                if (Build.VERSION.SDK_INT >= 28) add(PackageManager.GET_SIGNING_CERTIFICATES)
                add(PackageManager.GET_SIGNATURES)
            }
            flagsList.any { f ->
                val a = signers(f) { pm.getPackageArchiveInfo(file.absolutePath, it) }
                a.isNotEmpty() && a == installed
            }
        }.getOrDefault(false)

    /** Abre el instalador de Android. Si falta el permiso de "instalar apps", abre ese ajuste primero. */
    fun install(apk: File) {
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun isUnmetered(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.activeNetwork != null && !cm.isActiveNetworkMetered
    }

    companion object {
        const val REPO = "felixffbl26-cmd/yachay"
        private const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/latest"
        private const val CHECK_EVERY_MS = 6L * 60 * 60 * 1000

        /** "2.10.0" es más nuevo que "2.9.3". */
        fun isNewer(
            candidate: String,
            current: String,
        ): Boolean {
            val a = candidate.split('.', '-').mapNotNull { it.toIntOrNull() }
            val b = current.split('.', '-').mapNotNull { it.toIntOrNull() }
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }
    }
}
