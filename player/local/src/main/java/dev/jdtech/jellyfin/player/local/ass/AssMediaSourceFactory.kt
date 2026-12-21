package dev.jdtech.jellyfin.player.local.ass

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ForwardingExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.text.SubtitleParser
import dev.jdtech.jellyfin.player.local.pgs.PgsParserFactory

// Leave Matroska ASS samples intact. Transcoding to Media3 cues loses styles and animation.
private class SubtitleParsers(private val delegate: SubtitleParser.Factory = PgsParserFactory()) :
    SubtitleParser.Factory by delegate {
    override fun supportsFormat(format: Format): Boolean =
        format.sampleMimeType != MimeTypes.TEXT_SSA && delegate.supportsFormat(format)
}

private class AssExtractors(private val parsers: SubtitleParser.Factory) :
    ForwardingExtractorsFactory(DefaultExtractorsFactory()) {
    override fun createExtractors() = createExtractors(Uri.EMPTY, emptyMap())

    override fun createExtractors(
        uri: Uri,
        responseHeaders: Map<String, List<String>>,
    ): Array<Extractor> {
        val extractors = super.createExtractors(uri, responseHeaders)
        val index = extractors.indexOfFirst { it is MatroskaExtractor }
        if (index >= 0) extractors[index] = AssMatroskaExtractor(parsers)
        return extractors
    }
}

@Suppress("DEPRECATION") // SingleSampleMediaSource delivers the original script to AssRenderer.
internal class AssMediaSourceFactory(
    context: Context,
    parsers: SubtitleParser.Factory = SubtitleParsers(),
    private val delegate: DefaultMediaSourceFactory =
        DefaultMediaSourceFactory(context, AssExtractors(parsers))
            .setSubtitleParserFactory(parsers),
) : MediaSource.Factory by delegate {
    private val scripts = SingleSampleMediaSource.Factory(DefaultDataSource.Factory(context))

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val subtitles = mediaItem.localConfiguration?.subtitleConfigurations.orEmpty()
        val (ass, other) = subtitles.partition { it.mimeType == MimeTypes.TEXT_SSA }
        if (ass.isEmpty()) return delegate.createMediaSource(mediaItem)

        // DefaultMediaSourceFactory skips sidecars unsupported by its parser factory.
        val video =
            delegate.createMediaSource(
                mediaItem.buildUpon().setSubtitleConfigurations(other).build(),
            )
        val sources = ass.map { scripts.createMediaSource(it, C.TIME_UNSET) }
        return MergingMediaSource(video, *sources.toTypedArray())
    }
}
