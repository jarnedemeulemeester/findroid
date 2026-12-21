package dev.jdtech.jellyfin.player.local.ass

import android.net.Uri
import android.util.Base64
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.text.Cue
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.video.PlaceholderSurface
import androidx.test.platform.app.InstrumentationRegistry
import dev.jdtech.jellyfin.player.local.mpv.MPVPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Test

class AssPlaybackTest {
    @Test
    fun mpvStartsWithTheSharedNativeRuntime() =
        runBlocking(Dispatchers.Main) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            MPVPlayer.Builder(context).build().release()
        }

    @Test
    fun compressedAssUsesShangguWhenTheRequestedFontIsMissing() = withPlayer { player ->
        // The two zlib-compressed packets display identical Chinese and Latin text.
        // Only the second one explicitly requests Shanggu Sans Medium.
        player.setMediaItem(MediaItem.fromUri("asset:///compressed-ass.mkv"))
        player.prepare()
        player.await { playbackState == Player.STATE_READY }
        player.select("zh")
        player.seekTo(750)
        player.awaitCues { isNotEmpty() && all { it.bitmap != null } }
        val fallback = player.currentCues.cues.map { checkNotNull(it.bitmap) }
        player.seekTo(1750)
        player.awaitCues { isEmpty() }
        player.seekTo(2450)
        player.awaitCues { isNotEmpty() && all { it.bitmap != null } }
        val explicit = player.currentCues.cues.map { checkNotNull(it.bitmap) }
        check(
            fallback.size == explicit.size &&
                fallback.indices.all { fallback[it].sameAs(explicit[it]) },
        )
    }

    private fun withPlayer(test: suspend (ExoPlayer) -> Unit) =
        runBlocking(Dispatchers.Main) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val surface = PlaceholderSurface.newInstance(context, false)
            val renderers = AssRenderersFactory(context)
            val player =
                ExoPlayer.Builder(context, renderers)
                    .setMediaSourceFactory(AssMediaSourceFactory(context))
                    .build()
            try {
                player.addListener(renderers)
                player.setVideoSurface(surface)
                test(player)
            } finally {
                player.release()
                surface.release()
            }
        }

    @Test
    fun embeddedAssAndExternalSsaCanSwitchToPgsAndSubRip() = withPlayer { player ->
        player.setMediaItem(
            MediaItem.Builder()
                .setUri("asset:///subtitles.mkv")
                .setSubtitleConfigurations(listOf(externalSsa(), externalAss()))
                .build(),
        )
        player.prepare()
        // The 4 s clip has an attached test font that draws "ASS" as three wide blocks.
        // A second line in Chinese overlaps the moving blocks from 1 to 2 seconds.
        player.await { playbackState == Player.STATE_READY }
        player.select("en")
        player.seekTo(750)
        player.awaitCues {
            any { (it.bitmap?.width ?: 0) > 110 && it.position < 0.3f && it.line < 0.5f }
        }
        player.play()
        player.awaitCues { any { it.line > 0.5f } && any { it.line < 0.5f } }
        player.awaitCues { isNotEmpty() && all { it.line < 0.5f && it.position > 0.5f } }
        player.pause()
        player.seekTo(750)
        player.awaitCues { any { it.bitmap != null && it.position < 0.3f } }

        player.select("fr")
        player.awaitCues { singleOrNull()?.bitmap?.width == 4 }
        player.select("es")
        player.awaitCues { singleOrNull()?.text.toString() == "SubRip" }
        player.select("ja")
        player.awaitCues { any { it.bitmap != null && it.line in 0.35f..0.5f } }
        player.select("de")
        player.awaitCues { any { it.bitmap != null && it.line > 0.5f } }
        player.seekTo(3750)
        player.awaitCues { isEmpty() }
        player.seekTo(1250)
        player.awaitCues { any { it.bitmap != null && it.line > 0.5f } }
        player.trackSelectionParameters =
            player.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        player.awaitCues { isEmpty() }
        player.select("en")
        player.awaitCues { any { it.line > 0.5f } && any { it.line < 0.5f } }
        player.play()
        player.await { playbackState == Player.STATE_ENDED && currentCues.cues.isEmpty() }
    }

    private fun Player.select(language: String) {
        val group =
            currentTracks.groups.single {
                it.type == C.TRACK_TYPE_TEXT && it.getTrackFormat(0).language == language
            }
        trackSelectionParameters =
            trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
                .build()
    }

    private suspend fun Player.awaitCues(matches: List<Cue>.() -> Boolean) = await {
        currentCues.cues.matches()
    }

    private suspend fun Player.await(condition: Player.() -> Boolean) {
        val matched =
            withTimeoutOrNull(8_000) {
                while (!condition()) {
                    playerError?.let { throw it }
                    delay(20)
                }
                true
            }
        check(matched == true) {
            val selected =
                currentTracks.groups.filter { it.isSelected }.map { it.getTrackFormat(0) }
            val cues = currentCues.cues.map { "${it.position},${it.line} ${it.text}" }
            "Timed out at $currentPosition ms, state $playbackState, tracks $selected, cues $cues"
        }
    }

    private fun externalSsa(): MediaItem.SubtitleConfiguration {
        val script =
            """
            [Script Info]
            ScriptType: v4.00
            PlayResX: 640
            PlayResY: 360
            [V4 Styles]
            Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, TertiaryColour, BackColour, Bold, Italic, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, AlphaLevel, Encoding
            Style: Default,sans-serif,32,65535,0,0,0,0,0,1,1,0,2,10,10,20,0,1
            [Events]
            Format: Marked, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: Marked=0,0:00:00.50,0:00:03.00,Default,,0,0,0,,External SSA
            """
                .trimIndent()
        return sidecar("de", script.encodeToByteArray())
    }

    private fun externalAss(): MediaItem.SubtitleConfiguration {
        val script =
            """
            [Script Info]
            ScriptType: v4.00+
            PlayResX: 640
            PlayResY: 360
            [V4+ Styles]
            Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
            Style: Default,sans-serif,32,&H00FFFFFF,&H0,&H0,&H0,0,0,0,0,100,100,0,0,1,1,0,5,0,0,0,1
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:00.50,0:00:03.00,Default,,0,0,0,,外掛 ASS
            """
                .trimIndent()
        return sidecar("ja", script.toByteArray(Charsets.UTF_16))
    }

    private fun sidecar(language: String, data: ByteArray): MediaItem.SubtitleConfiguration {
        val encoded = Base64.encodeToString(data, Base64.NO_WRAP)
        return MediaItem.SubtitleConfiguration.Builder(Uri.parse("data:text/x-ssa;base64,$encoded"))
            .setMimeType(MimeTypes.TEXT_SSA)
            .setLanguage(language)
            .build()
    }
}
