package dev.jdtech.jellyfin.player.local.ass

import androidx.media3.common.MimeTypes
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.mkv.EbmlProcessor
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.text.SubtitleParser
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.InflaterInputStream
import timber.log.Timber

/**
 * One font collection per file. Attachments normally follow Tracks and precede the first Cluster.
 */
internal class AssFonts {
    val files = ConcurrentHashMap<String, ByteArray>()
}

internal class AssMatroskaExtractor(parsers: SubtitleParser.Factory) : MatroskaExtractor(parsers) {
    private val fonts = AssFonts()
    private val assTrackCompression = mutableMapOf<Int, Boolean>()
    private var zlib = false
    private val blockHeader = ByteArray(8 + 3 + 1) // Track VINT, timecode, flags, first byte.
    private var loggedCompression = false
    private var remainingBytes = 32 * 1024 * 1024
    private var filename = ""

    override fun getElementType(id: Int): Int =
        when (id) {
            ATTACHMENTS ->
                if (remainingBytes > 0) EbmlProcessor.ELEMENT_TYPE_MASTER
                else EbmlProcessor.ELEMENT_TYPE_UNKNOWN
            ATTACHED_FILE -> EbmlProcessor.ELEMENT_TYPE_MASTER
            FILE_NAME -> EbmlProcessor.ELEMENT_TYPE_STRING
            FILE_DATA -> EbmlProcessor.ELEMENT_TYPE_BINARY
            else -> super.getElementType(id)
        }

    override fun isLevel1Element(id: Int) = id == ATTACHMENTS || super.isLevel1Element(id)

    override fun startMasterElement(id: Int, contentPosition: Long, contentSize: Long) {
        super.startMasterElement(id, contentPosition, contentSize)
        when (id) {
            ATTACHED_FILE -> filename = ""
            TRACK_ENTRY -> zlib = false
            CONTENT_COMPRESSION -> zlib = true // The default algorithm is zlib.
        }
    }

    override fun endMasterElement(id: Int) {
        // Media3 initializes Track.format at the end of TrackEntry, then publishes it at Tracks.
        val track = if (id == TRACK_ENTRY) getCurrentTrack(id) else null
        super.endMasterElement(id)
        if (track?.format?.sampleMimeType == MimeTypes.TEXT_SSA) {
            assTrackCompression[track.number] = zlib
            track.format = track.format.buildUpon().setCustomData(fonts).build()
        }
        if (id == TRACKS && assTrackCompression.isEmpty()) {
            fonts.files.clear()
            remainingBytes = 0
        }
    }

    override fun stringElement(id: Int, value: String) {
        super.stringElement(id, value)
        if (id == FILE_NAME) filename = value
    }

    override fun integerElement(id: Int, value: Long) {
        if (id == CONTENT_COMP_ALGO) {
            zlib = value == 0L
            // Media3 rejects explicit zero. PGS already handles zlib in PgsDecoder.
            if (zlib && getCurrentTrack(id).codecId in ZLIB_CODECS) return
        }
        super.integerElement(id, value)
    }

    override fun binaryElement(id: Int, contentSize: Int, input: ExtractorInput) {
        if (id == BLOCK && assTrackCompression.isNotEmpty() && contentSize >= 6) {
            val offset = compressedAssOffset(input, contentSize)
            if (offset > 0) {
                readCompressedBlock(input, contentSize, offset)
                return
            }
        }
        if (id != FILE_DATA) {
            super.binaryElement(id, contentSize, input)
            return
        }
        if (
            contentSize !in 1..remainingBytes ||
                filename.substringAfterLast('.', "").lowercase() !in FONT_EXTENSIONS ||
                fonts.files.containsKey(filename)
        ) {
            input.skipFully(contentSize)
            return
        }
        val bytes = ByteArray(contentSize)
        input.readFully(bytes, 0, contentSize)
        fonts.files[filename] = bytes
        remainingBytes -= contentSize
    }

    private fun compressedAssOffset(input: ExtractorInput, size: Int): Int {
        input.peekFully(blockHeader, 0, minOf(blockHeader.size, size))
        input.resetPeekPosition()
        val first = blockHeader[0].toInt() and 0xff
        if (first == 0) return 0
        val length = first.toByte().countLeadingZeroBits() + 1
        val offset = length + 3
        if (size < offset + 2 || blockHeader[offset - 1].toInt() and 0x06 != 0) return 0
        var number = first and (0xff ushr length)
        for (i in 1 until length) number = (number shl 8) or (blockHeader[i].toInt() and 0xff)
        val compressed = assTrackCompression[number] ?: return 0
        // Also tolerate missing compression metadata. The usual 0x78 zlib prefix cannot
        // start a plain ReadOrder, unlike some smaller DEFLATE window sizes (e.g. "80").
        return if (compressed || blockHeader[offset].toInt() == 0x78) offset else 0
    }

    // Media3 trims SSA at the first NUL, which can occur anywhere in a zlib stream. Inflate
    // before that step and let MatroskaExtractor handle the original block header and duration.
    private fun readCompressedBlock(input: ExtractorInput, size: Int, offset: Int) {
        if (size > MAX_BLOCK_BYTES) {
            input.skipFully(size)
            return
        }
        val block = ByteArray(size)
        input.readFully(block, 0, size)
        val output = ByteArrayOutputStream(size)
        output.write(block, 0, offset)
        try {
            InflaterInputStream(block.inputStream(offset, size - offset)).use { stream ->
                val buffer = ByteArray(4096)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > MAX_BLOCK_BYTES) return
                    output.write(buffer, 0, count)
                }
            }
        } catch (error: IOException) {
            Timber.w(error, "Skipping corrupt compressed ASS block")
            return
        }
        if (!loggedCompression) {
            Timber.d("Decoded zlib-compressed Matroska ASS block")
            loggedCompression = true
        }
        val data = output.toByteArray()
        val source = data.inputStream()
        super.binaryElement(
            BLOCK,
            data.size,
            DefaultExtractorInput(source::read, 0L, data.size.toLong()),
        )
    }

    private companion object {
        const val MAX_BLOCK_BYTES = 4 * 1024 * 1024
        const val CONTENT_COMPRESSION = 0x5034
        const val CONTENT_COMP_ALGO = 0x4254
        const val BLOCK = 0xA1
        val ZLIB_CODECS = setOf("S_TEXT/ASS", "S_TEXT/SSA", "S_HDMV/PGS")
        const val TRACKS = 0x1654AE6B
        const val TRACK_ENTRY = 0xAE
        const val ATTACHMENTS = 0x1941A469
        const val ATTACHED_FILE = 0x61A7
        const val FILE_NAME = 0x466E
        const val FILE_DATA = 0x465C
        val FONT_EXTENSIONS = setOf("ttf", "otf", "ttc", "otc", "woff", "woff2")
    }
}
