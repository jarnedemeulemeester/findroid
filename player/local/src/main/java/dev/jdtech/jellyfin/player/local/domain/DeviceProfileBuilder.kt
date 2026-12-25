package dev.jdtech.jellyfin.player.local.domain

import android.media.MediaCodecList
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import javax.inject.Inject
import org.jellyfin.sdk.model.api.CodecProfile
import org.jellyfin.sdk.model.api.CodecType
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.DirectPlayProfile
import org.jellyfin.sdk.model.api.DlnaProfileType
import org.jellyfin.sdk.model.api.MediaStreamProtocol
import org.jellyfin.sdk.model.api.ProfileCondition
import org.jellyfin.sdk.model.api.ProfileConditionType
import org.jellyfin.sdk.model.api.ProfileConditionValue
import org.jellyfin.sdk.model.api.SubtitleDeliveryMethod
import org.jellyfin.sdk.model.api.SubtitleProfile
import org.jellyfin.sdk.model.api.TranscodingProfile

class DeviceProfileBuilder @Inject constructor(private val appPreferences: AppPreferences) {
    fun build(maxBitrateOverride: Int? = null, maxHeightOverride: Int? = null): DeviceProfile {
        val backend = appPreferences.getValue(appPreferences.playerBackend)
        val maxBitrate =
            if (maxBitrateOverride != null && maxBitrateOverride > 0) {
                maxBitrateOverride
            } else {
                DEFAULT_MAX_BITRATE
            }

        val videoCodecs =
            if (backend == "mpv") {
                listOf("h264", "hevc", "vvc", "vp8", "vp9", "av1", "mpeg2video", "mpeg4")
            } else {
                detectExoPlayerVideoCodecs()
            }

        val audioCodecs =
            if (backend == "mpv") {
                listOf(
                    "aac",
                    "mp3",
                    "opus",
                    "vorbis",
                    "flac",
                    "alac",
                    "pcm",
                    "ac3",
                    "eac3",
                    "dts",
                    "truehd",
                )
            } else {
                listOf(
                    "aac",
                    "mp3",
                    "opus",
                    "vorbis",
                    "flac",
                    "alac",
                    "pcm",
                    "ac3",
                    "eac3",
                    "dts",
                    "truehd",
                )
            }

        val containers =
            if (backend == "mpv") {
                "mkv,mp4,m4v,mov,webm,avi,ts,mpegts,m2ts"
            } else {
                "mkv,mp4,m4v,mov,webm,ts,mpegts"
            }

        val transcodeVideoCodecs = buildList {
            add("h264")
            if ("hevc" in videoCodecs) add("hevc")
        }
            .joinToString(",")

        val subtitleProfiles = buildList {
            add(SubtitleProfile("srt", SubtitleDeliveryMethod.EXTERNAL))
            add(SubtitleProfile("subrip", SubtitleDeliveryMethod.EXTERNAL))
            add(SubtitleProfile("vtt", SubtitleDeliveryMethod.EXTERNAL))
            add(SubtitleProfile("webvtt", SubtitleDeliveryMethod.EXTERNAL))
            add(SubtitleProfile("ass", SubtitleDeliveryMethod.EXTERNAL))
            add(SubtitleProfile("ssa", SubtitleDeliveryMethod.EXTERNAL))
            add(SubtitleProfile("pgssub", SubtitleDeliveryMethod.EMBED))
            if (backend == "mpv") {
                add(SubtitleProfile("dvdsub", SubtitleDeliveryMethod.EMBED))
            }
        }

        val resolutionConditions =
            if (maxHeightOverride != null && maxHeightOverride > 0) {
                val maxWidth =
                    when (maxHeightOverride) {
                        2160 -> 3840
                        1080 -> 1920
                        720 -> 1280
                        480 -> 854
                        360 -> 640
                        240 -> 428
                        else -> (maxHeightOverride * 16 / 9) and 1.inv()
                    }
                listOf(
                    ProfileCondition(
                        condition = ProfileConditionType.LESS_THAN_EQUAL,
                        property = ProfileConditionValue.WIDTH,
                        value = maxWidth.toString(),
                        isRequired = false,
                    ),
                    ProfileCondition(
                        condition = ProfileConditionType.LESS_THAN_EQUAL,
                        property = ProfileConditionValue.HEIGHT,
                        value = maxHeightOverride.toString(),
                        isRequired = false,
                    ),
                )
            } else {
                emptyList()
            }

        val codecProfiles =
            if (resolutionConditions.isNotEmpty()) {
                listOf(
                    CodecProfile(
                        type = CodecType.VIDEO,
                        codec = transcodeVideoCodecs,
                        conditions = resolutionConditions,
                        applyConditions = emptyList(),
                    ),
                )
            } else {
                emptyList()
            }

        return DeviceProfile(
            name = "Findroid ($backend)",
            maxStaticBitrate = maxBitrate,
            maxStreamingBitrate = maxBitrate,
            directPlayProfiles =
                listOf(
                    DirectPlayProfile(
                        container = containers,
                        type = DlnaProfileType.VIDEO,
                        videoCodec = videoCodecs.joinToString(","),
                        audioCodec = audioCodecs.joinToString(","),
                    ),
                ),
            transcodingProfiles =
                listOf(
                    TranscodingProfile(
                        container = "ts",
                        type = DlnaProfileType.VIDEO,
                        videoCodec = transcodeVideoCodecs,
                        audioCodec = "aac,opus,ac3",
                        protocol = MediaStreamProtocol.HLS,
                        copyTimestamps = false,
                        breakOnNonKeyFrames = true,
                        enableSubtitlesInManifest = false,
                        conditions = resolutionConditions,
                    ),
                ),
            containerProfiles = emptyList(),
            codecProfiles = codecProfiles,
            subtitleProfiles = subtitleProfiles,
        )
    }

    fun buildSafeFallbackProfile(): DeviceProfile {
        return DeviceProfile(
            name = "Findroid (Safe H.264 Fallback)",
            maxStaticBitrate = DEFAULT_MAX_BITRATE,
            maxStreamingBitrate = DEFAULT_MAX_BITRATE,
            directPlayProfiles = emptyList(),
            transcodingProfiles =
                listOf(
                    TranscodingProfile(
                        container = "ts",
                        type = DlnaProfileType.VIDEO,
                        videoCodec = "h264",
                        audioCodec = "aac",
                        protocol = MediaStreamProtocol.HLS,
                        copyTimestamps = false,
                        breakOnNonKeyFrames = true,
                        enableSubtitlesInManifest = false,
                        conditions = emptyList(),
                    ),
                ),
            containerProfiles = emptyList(),
            codecProfiles = emptyList(),
            subtitleProfiles =
                listOf(
                    SubtitleProfile("srt", SubtitleDeliveryMethod.EXTERNAL),
                    SubtitleProfile("subrip", SubtitleDeliveryMethod.EXTERNAL),
                    SubtitleProfile("vtt", SubtitleDeliveryMethod.EXTERNAL),
                    SubtitleProfile("webvtt", SubtitleDeliveryMethod.EXTERNAL),
                    SubtitleProfile("ass", SubtitleDeliveryMethod.EXTERNAL),
                    SubtitleProfile("ssa", SubtitleDeliveryMethod.EXTERNAL),
                ),
        )
    }

    private fun detectExoPlayerVideoCodecs(): List<String> {
        val supported = mutableSetOf("h264")
        try {
            val codecInfos = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            for (info in codecInfos) {
                if (info.isEncoder) continue
                for (type in info.supportedTypes) {
                    when (type.lowercase()) {
                        "video/avc" -> supported.add("h264")
                        "video/hevc" -> supported.add("hevc")
                        "video/x-vnd.on2.vp8" -> supported.add("vp8")
                        "video/x-vnd.on2.vp9" -> supported.add("vp9")
                        "video/av01" -> supported.add("av1")
                    }
                }
            }
        } catch (_: Exception) {
            // Keep safe baseline ("h264")
        }
        return supported.toList()
    }

    companion object {
        private const val DEFAULT_MAX_BITRATE = 120_000_000
    }
}
