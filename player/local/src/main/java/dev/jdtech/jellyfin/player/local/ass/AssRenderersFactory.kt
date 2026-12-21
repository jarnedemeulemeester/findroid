package dev.jdtech.jellyfin.player.local.ass

import android.content.Context
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.text.TextOutput
import java.io.IOException
import timber.log.Timber

internal class AssRenderersFactory(context: Context) :
    DefaultRenderersFactory(context), Player.Listener {
    @Volatile private var videoSize = VideoSize.UNKNOWN

    init {
        setExtensionRendererMode(EXTENSION_RENDERER_MODE_ON)
    }

    override fun onVideoSizeChanged(videoSize: VideoSize) {
        this.videoSize = videoSize
    }

    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        // Media3's text renderer also advertises raw SSA support. First match wins.
        val assets = context.applicationContext.assets
        val fallbackFont = lazy {
            try {
                assets.open("fonts/ShangguSans-Medium.ttf").use { it.readBytes() }
            } catch (error: IOException) {
                Timber.w(error, "Cannot read the bundled ASS fallback font")
                null
            }
        }
        out.add(AssRenderer(output, outputLooper, fallbackFont) { videoSize })
        super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, out)
    }
}
