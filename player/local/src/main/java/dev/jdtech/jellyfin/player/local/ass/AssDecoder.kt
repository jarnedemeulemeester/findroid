package dev.jdtech.jellyfin.player.local.ass

import android.os.Handler
import android.os.Looper
import android.os.Message
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.VideoSize
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.ParsableByteArray
import io.github.peerless2012.ass.Ass
import io.github.peerless2012.ass.AssRender
import io.github.peerless2012.ass.AssTexType
import io.github.peerless2012.ass.AssTrack
import kotlin.math.roundToInt
import timber.log.Timber

/**
 * One selected track. All native calls, including font discovery and cleanup, run on the worker.
 */
internal class AssDecoder(looper: Looper, format: Format, fallbackFont: Lazy<ByteArray?>) {
    private val worker = Handler(looper)
    private var lastTimeUs = C.TIME_UNSET
    private var lastSize = VideoSize.UNKNOWN

    private var library: Ass? = null
    private var track: AssTrack? = null
    private var renderer: AssRender? = null
    private var frameWidth = 0
    private var frameHeight = 0
    private var visible = false
    private var loggedFrame = false

    init {
        worker.post {
            try {
                val ass = Ass()
                library = ass
                (format.customData as? AssFonts)?.files?.forEach { (name, bytes) ->
                    ass.addFont(name, bytes)
                }
                // ass-kt uses "sans-serif" as its default family. The bundled copy adds this
                // alias (name ID 1, platform 3, encoding 1, language 0) without changing glyphs.
                fallbackFont.value?.let { ass.addFont("ShangguSans-Medium.ttf", it) }
                val current = ass.createTrack()
                track = current
                // In Matroska the first entry is Media3's synthetic dialogue format.
                format.initializationData.lastOrNull()?.let { current.readHeader(it) }
            } catch (error: LinkageError) {
                Timber.e(error, "Cannot load libass")
            }
        }
    }

    fun queueScript(data: ByteArray) {
        // A sidecar contains the complete script, including absolute timestamps.
        lastTimeUs = C.TIME_UNSET
        worker.post {
            val script = ParsableByteArray(data)
            val charset = script.readUtfCharsetFromBom()
            if (charset == null || charset == Charsets.UTF_8) {
                track?.readBuffer(data, script.position, script.bytesLeft())
            } else {
                // libass expects UTF-8. Media3 sidecars may also be UTF-16LE or UTF-16BE.
                track?.readBuffer(
                    script.readString(script.bytesLeft(), charset).encodeToByteArray(),
                )
            }
        }
    }

    fun queueDialogue(dialogue: AssDialogue) {
        lastTimeUs = C.TIME_UNSET
        worker.post {
            // libass deduplicates packets from the seek cache by Matroska ReadOrder.
            track?.readChunk(
                dialogue.startUs / 1000,
                dialogue.durationMs,
                dialogue.data,
                dialogue.offset,
                dialogue.data.size - dialogue.offset,
            )
        }
    }

    fun renderFrame(timeUs: Long, size: VideoSize, output: (CueGroup) -> Unit) {
        if (timeUs < 0 || size.width <= 0 || size.height <= 0) return
        if (
            lastSize == size &&
                lastTimeUs != C.TIME_UNSET &&
                timeUs - lastTimeUs in 0L..<FRAME_INTERVAL_US
        ) {
            return
        }
        lastSize = size
        lastTimeUs = timeUs
        // Drop superseded frame requests, never the queued dialogue samples.
        worker.removeMessages(RENDER_FRAME)
        val message = Message.obtain(worker) { draw(timeUs, size, output) }
        message.what = RENDER_FRAME
        worker.sendMessage(message)
    }

    private fun draw(timeUs: Long, size: VideoSize, output: (CueGroup) -> Unit) {
        val current = track ?: return
        val ass = library ?: return
        val render =
            renderer
                ?: ass.createRender().also {
                    it.setTrack(current)
                    renderer = it
                }
        val width = (size.width * size.pixelWidthHeightRatio).roundToInt().coerceAtLeast(1)
        if (frameWidth != width || frameHeight != size.height) {
            frameWidth = width
            frameHeight = size.height
            render.setStorageSize(size.width, size.height)
            render.setFrameSize(frameWidth, frameHeight)
        }
        val frame = render.renderFrame(timeUs / 1000, AssTexType.BITMAP_RGBA)
        // ass-kt returns null for a blank frame and changed == 0 for the previous image.
        if (frame?.changed == 0 || (frame == null && !visible)) return
        val cues =
            frame?.images.orEmpty().mapNotNull { image ->
                val bitmap = image.bitmap ?: return@mapNotNull null
                Cue.Builder()
                    .setBitmap(bitmap)
                    .setPosition(image.x.toFloat() / frameWidth)
                    .setPositionAnchor(Cue.ANCHOR_TYPE_START)
                    .setLine(image.y.toFloat() / frameHeight, Cue.LINE_TYPE_FRACTION)
                    .setLineAnchor(Cue.ANCHOR_TYPE_START)
                    .setSize(bitmap.width.toFloat() / frameWidth)
                    .setBitmapHeight(bitmap.height.toFloat() / frameHeight)
                    .build()
            }
        visible = cues.isNotEmpty()
        if (visible && !loggedFrame) {
            Timber.d("First libass frame at %d ms (%dx%d)", timeUs / 1000, frameWidth, frameHeight)
            loggedFrame = true
        }
        output(CueGroup(cues, timeUs))
    }

    fun close() {
        worker.removeCallbacksAndMessages(null)
        worker.post {
            renderer?.release()
            track?.release()
            library?.release()
        }
    }

    private fun AssTrack.readHeader(data: ByteArray) {
        val script = data.decodeToString().trimEnd('\u0000')
        readBuffer(script.encodeToByteArray())
        // Some muxers omit the event format required by ass_process_chunk.
        if (!script.substringAfter("[Events]", "").contains("Format:")) {
            readBuffer(
                ("\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n")
                    .encodeToByteArray(),
            )
        }
    }

    private companion object {
        const val RENDER_FRAME = 1
        const val FRAME_INTERVAL_US = C.MICROS_PER_SECOND / 60
    }
}
