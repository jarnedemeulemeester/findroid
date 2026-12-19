package dev.jdtech.jellyfin.player.local.pgs;

import android.graphics.Bitmap;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.text.Cue;
import androidx.media3.common.util.Consumer;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.extractor.text.CuesWithTiming;
import androidx.media3.extractor.text.DefaultSubtitleParserFactory;
import androidx.media3.extractor.text.SubtitleParser;
import java.util.ArrayList;
import java.util.List;

/** Register on the actual MediaSource.Factory before creating any sources. */
@UnstableApi
public final class PgsParserFactory implements SubtitleParser.Factory {
    private final SubtitleParser.Factory delegate;

    public PgsParserFactory() {
        this(new DefaultSubtitleParserFactory());
    }

    public PgsParserFactory(SubtitleParser.Factory delegate) {
        this.delegate = delegate;
    }

    private static boolean isPgs(Format format) {
        return MimeTypes.APPLICATION_PGS.equals(format.sampleMimeType);
    }

    @Override
    public boolean supportsFormat(Format format) {
        return isPgs(format) || delegate.supportsFormat(format);
    }

    @Override
    public @Format.CueReplacementBehavior int getCueReplacementBehavior(Format format) {
        return isPgs(format) ? Format.CUE_REPLACEMENT_BEHAVIOR_REPLACE
                : delegate.getCueReplacementBehavior(format);
    }

    @Override
    public SubtitleParser create(Format format) {
        return isPgs(format) ? new Parser() : delegate.create(format);
    }

    private static final class Parser implements SubtitleParser {
        private final PgsDecoder decoder = new PgsDecoder();

        @Override
        public @Format.CueReplacementBehavior int getCueReplacementBehavior() {
            return Format.CUE_REPLACEMENT_BEHAVIOR_REPLACE;
        }

        @Override
        public void reset() {
            decoder.reset();
        }

        @Override
        public void parse(byte[] data, int offset, int length, OutputOptions options,
                Consumer<CuesWithTiming> output) {
            List<PgsDecoder.Layer> layers = decoder.parse(data, offset, length);
            if (layers == null) return;
            List<Cue> cues = new ArrayList<>(layers.size());
            for (PgsDecoder.Layer l : layers) {
                Bitmap image = Bitmap.createBitmap(l.argb, l.width, l.height, Bitmap.Config.ARGB_8888);
                // Keep the nearer vertical margin when the scaled bitmap height changes.
                int bottom = l.y + l.height;
                boolean anchorBottom = l.planeHeight - bottom < l.y;
                int line = anchorBottom ? bottom : l.y;
                cues.add(new Cue.Builder()
                        .setBitmap(image)
                        .setPosition(l.x / (float) l.planeWidth)
                        .setPositionAnchor(Cue.ANCHOR_TYPE_START)
                        .setLine(line / (float) l.planeHeight, Cue.LINE_TYPE_FRACTION)
                        .setLineAnchor(anchorBottom ? Cue.ANCHOR_TYPE_END : Cue.ANCHOR_TYPE_START)
                        // Leave height unset so Media3 preserves the bitmap aspect ratio.
                        .setSize(l.width / (float) l.planeWidth)
                        .build());
            }
            // Matroska supplies this sample's time. A zero-object PCS explicitly clears the plane.
            output.accept(new CuesWithTiming(cues, C.TIME_UNSET, C.TIME_UNSET));
        }
    }
}
