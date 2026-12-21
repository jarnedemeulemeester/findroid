package dev.jdtech.jellyfin.player.local.ass

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.LruCache
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.BaseRenderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.text.TextOutput

/** Reads only the selected raw ASS/SSA stream, using the same clock as ExoPlayer's video. */
internal class AssRenderer(
    private val output: TextOutput,
    outputLooper: Looper,
    private val fallbackFont: Lazy<ByteArray?>,
    private val videoSize: () -> VideoSize,
) : BaseRenderer(C.TRACK_TYPE_TEXT) {
    private val outputHandler = Handler(outputLooper)
    private val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
    private lateinit var thread: HandlerThread
    @Volatile private var decoder: AssDecoder? = null
    private var ended = false
    private var period: MediaSource.MediaPeriodId? = null
    private var restore = false
    // On a seek or track change Media3 may resume at the last sample before the target,
    // skipping earlier dialogues that still overlap it. Keep up to 1 MiB for the current period.
    private val recent =
        object : LruCache<Pair<String?, Int>, AssDialogue>(1024 * 1024) {
            override fun sizeOf(key: Pair<String?, Int>, value: AssDialogue) = value.data.size + 128
        }

    override fun getName() = "AssRenderer"

    override fun supportsFormat(format: Format): Int =
        RendererCapabilities.create(
            when {
                format.sampleMimeType != MimeTypes.TEXT_SSA -> C.FORMAT_UNSUPPORTED_TYPE
                format.cryptoType != C.CRYPTO_TYPE_NONE -> C.FORMAT_UNSUPPORTED_DRM
                else -> C.FORMAT_HANDLED
            },
        )

    override fun isReady() = true

    override fun isEnded() = ended

    override fun onEnabled(joining: Boolean, mayRenderStartOfStream: Boolean) {
        thread = HandlerThread("Findroid:libass").apply { start() }
    }

    override fun onStreamChanged(
        formats: Array<Format>,
        startPositionUs: Long,
        offsetUs: Long,
        mediaPeriodId: MediaSource.MediaPeriodId,
    ) {
        if (period != mediaPeriodId) {
            recent.evictAll()
            period = mediaPeriodId
        }
        clear()
    }

    override fun onPositionReset(
        positionUs: Long,
        joining: Boolean,
        sampleStreamIsResetToKeyFrame: Boolean,
    ) {
        // A new track also resets libass's Matroska ReadOrder duplicate detection.
        clear()
    }

    override fun onDisabled() {
        clear()
        buffer.data = null
        thread.quitSafely()
    }

    private fun clear() {
        ended = false
        restore = true
        decoder?.let {
            decoder = null
            it.close()
            outputHandler.removeCallbacksAndMessages(it)
            outputHandler.post { output.onCues(CueGroup.EMPTY_TIME_ZERO) }
        }
    }

    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        val timeUs = positionUs - streamOffsetUs
        if (restore && timeUs >= 0) {
            restore = false
            val format = streamFormats.first()
            if (format.initializationData.isNotEmpty()) {
                for ((key, dialogue) in recent.snapshot()) {
                    if (key.first == format.id && timeUs in dialogue.startUs..<dialogue.endUs) {
                        activeDecoder().queueDialogue(dialogue)
                    }
                }
            }
        }
        if (!ended) readSamples(timeUs)
        decoder?.render(timeUs, videoSize())
    }

    private fun activeDecoder(): AssDecoder =
        decoder
            ?: AssDecoder(thread.looper, streamFormats.first(), fallbackFont).also { decoder = it }

    private fun readSamples(timeUs: Long) {
        // Bound the work per playback cycle even for densely typeset subtitle tracks.
        repeat(32) {
            buffer.clear()
            val result =
                readSource(
                    formatHolder,
                    buffer,
                    SampleStream.FLAG_PEEK or SampleStream.FLAG_OMIT_SAMPLE_DATA,
                )
            if (buffer.isEndOfStream) {
                // A sidecar has just one sample. Don't signal a stream transition at its start.
                if (streamEndPositionUs != C.TIME_UNSET && timeUs < streamEndPositionUs - 100_000) {
                    return
                }
            } else {
                if (result == C.RESULT_NOTHING_READ) return
                if (result == C.RESULT_FORMAT_READ) return@repeat
                if (buffer.timeUs - streamOffsetUs > timeUs + 500_000) return
            }

            buffer.clear()
            if (readSource(formatHolder, buffer, 0) != C.RESULT_BUFFER_READ) return
            if (buffer.isEndOfStream) {
                ended = true
                return
            }
            buffer.flip()
            val bytes = buffer.data ?: return@repeat
            if (!bytes.hasRemaining()) return@repeat
            val data = ByteArray(bytes.remaining()).also(bytes::get)
            val format = streamFormats.first()
            if (format.initializationData.isEmpty()) {
                activeDecoder().queueScript(data)
            } else {
                val dialogue =
                    AssDialogue.parse(buffer.timeUs - streamOffsetUs, data) ?: return@repeat
                recent.put(format.id to dialogue.readOrder, dialogue)
                activeDecoder().queueDialogue(dialogue)
            }
        }
    }

    private fun AssDecoder.render(timeUs: Long, size: VideoSize) {
        renderFrame(timeUs, size) { group ->
            // Retain at most one pending set of bitmaps if the UI falls behind.
            outputHandler.removeCallbacksAndMessages(this)
            outputHandler.postDelayed({ if (decoder === this) output.onCues(group) }, this, 0)
        }
    }
}
