package com.yachay.app.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** Qué tan largos quiere el estudiante sus apuntes. */
enum class NotesDetail(val label: String, val description: String, val prompt: String) {
    BREVE("Breves", "Lo esencial, para repasar rápido", "Escribe apuntes breves: sólo lo esencial, viñetas cortas."),
    NORMAL("Normales", "Equilibrados", "Escribe apuntes completos pero sin relleno."),
    DETALLADO("Detallados", "Con ejemplos y todos los pasos", "Escribe apuntes detallados: incluye ejemplos y todos los pasos de cada procedimiento."),
}

/** Colores para el avatar cuando no hay foto. */
val AVATAR_COLORS = listOf(0xFF007AFF, 0xFFFF9500, 0xFF34C759, 0xFFAF52DE, 0xFFFF2D55, 0xFF30B0C7, 0xFF5856D6, 0xFFA2845E)

/**
 * El perfil de quien usa Yachay en este teléfono. Se guarda sólo en el equipo (no hay cuentas ni
 * servidor). La IA lo usa para escribir los apuntes a su medida.
 */
data class UserProfile(
    val name: String = "",
    val career: String = "",
    val university: String = "",
    val cycle: String = "",
    val avatarColor: Long = AVATAR_COLORS[0],
    val photoPath: String? = null,
    val detail: NotesDetail = NotesDetail.NORMAL,
    /** Algo que el estudiante quiere que la IA tenga en cuenta ("explícame con ejemplos de minería"). */
    val aiNote: String = "",
    val onboarded: Boolean = false,
) {
    val firstName: String get() = name.trim().substringBefore(' ')

    val initials: String
        get() =
            name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

    /** Lo que se agrega a las instrucciones de la IA. */
    fun promptHint(): String =
        buildString {
            append(detail.prompt)
            if (career.isNotBlank()) append(" El estudiante estudia ").append(career.trim()).append(", usa ejemplos de esa carrera cuando ayuden.")
            if (aiNote.isNotBlank()) append(" Además: ").append(aiNote.trim())
        }
}

class ProfileStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("perfil", Context.MODE_PRIVATE)
    private val _profile = MutableStateFlow(load())
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    val current: UserProfile get() = _profile.value

    private fun load(): UserProfile =
        UserProfile(
            name = prefs.getString("nombre", "") ?: "",
            career = prefs.getString("carrera", "") ?: "",
            university = prefs.getString("universidad", "") ?: "",
            cycle = prefs.getString("ciclo", "") ?: "",
            avatarColor = prefs.getLong("color", AVATAR_COLORS[0]),
            photoPath = prefs.getString("foto", null)?.takeIf { File(it).exists() },
            detail = runCatching { NotesDetail.valueOf(prefs.getString("detalle", null) ?: "") }.getOrDefault(NotesDetail.NORMAL),
            aiNote = prefs.getString("nota_ia", "") ?: "",
            onboarded = prefs.getBoolean("listo", false),
        )

    fun save(p: UserProfile) {
        prefs.edit()
            .putString("nombre", p.name.trim())
            .putString("carrera", p.career.trim())
            .putString("universidad", p.university.trim())
            .putString("ciclo", p.cycle.trim())
            .putLong("color", p.avatarColor)
            .putString("foto", p.photoPath)
            .putString("detalle", p.detail.name)
            .putString("nota_ia", p.aiNote.trim())
            .putBoolean("listo", p.onboarded)
            .apply()
        _profile.value = p
    }

    /** Copia la foto elegida, recortada a un cuadrado de 512 px, dentro de la app. */
    fun setPhoto(uri: Uri): Boolean =
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 512) sample *= 2
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })!!
            val side = minOf(bmp.width, bmp.height)
            val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
            val sized = if (side > 512) Bitmap.createScaledBitmap(square, 512, 512, true) else square
            val file = File(context.filesDir, "perfil_${System.currentTimeMillis()}.jpg")
            file.outputStream().use { sized.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            current.photoPath?.let { File(it).delete() }
            save(current.copy(photoPath = file.absolutePath))
        }.isSuccess

    fun removePhoto() {
        current.photoPath?.let { File(it).delete() }
        save(current.copy(photoPath = null))
    }
}
