package dev.jdtech.jellyfin.player.local.mpv

import android.content.Context
import androidx.annotation.StringRes
import dev.jdtech.jellyfin.player.local.R
import java.io.File
import java.io.IOException
import timber.log.Timber

/**
 * Anime4K shader presets for mpv.
 *
 * The modes are upstream's A, B and C with the smallest networks, to save battery.
 */
enum class Anime4KMode(
    val value: String,
    @param:StringRes val nameRes: Int,
    internal val shader: String?,
) {
    OFF("off", R.string.anime4k_off, null),
    A("a", R.string.anime4k_mode_a, "Anime4K_A.glsl"),
    B("b", R.string.anime4k_mode_b, "Anime4K_B.glsl"),
    C("c", R.string.anime4k_mode_c, "Anime4K_C.glsl");

    companion object {
        fun fromValue(value: String): Anime4KMode = entries.find { it.value == value } ?: OFF
    }
}

/** Makes the bundled Anime4K shaders available to mpv, which can only read them from files. */
internal class Anime4KShaders(private val context: Context, private val shaderDir: File) {
    /**
     * Returns the value for mpv's `glsl-shaders` option, or null when the shader is unavailable.
     */
    fun getShaderList(mode: Anime4KMode): String? {
        val shader = mode.shader ?: return ""
        return try {
            shaderDir.mkdirs()
            val file = File(shaderDir, shader)
            context.assets.open("anime4k/$shader").use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
            file.path
        } catch (e: IOException) {
            Timber.e(e, "Failed to extract the Anime4K shader")
            null
        }
    }
}
