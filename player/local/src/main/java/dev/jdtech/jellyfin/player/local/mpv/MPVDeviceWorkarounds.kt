package dev.jdtech.jellyfin.player.local.mpv

import android.os.Build
import timber.log.Timber

/**
 * Replaces mpv configurations that are known to be broken on certain devices with working
 * alternatives.
 *
 * Some manufacturers ship broken implementations of the Android APIs mpv builds on. Each override
 * matches a device and a configuration known to be broken there, and replaces it with a working
 * one. When several overrides match, the most specific one wins: an override for a single device
 * model beats one for the whole manufacturer, and one pinning more configuration values beats one
 * pinning fewer.
 */
internal object MPVDeviceWorkarounds {
    /**
     * A configuration override for a device. [manufacturer] matches `Build.MANUFACTURER`; the
     * optional [model] narrows the override to a single `Build.MODEL`, matching every model of the
     * manufacturer when null.
     */
    private interface DeviceOverride {
        val manufacturer: String

        val model: String?

        /** How narrowly the override matches. Higher is more specific. */
        val specificity: Int
            get() = if (model == null) 0 else 1

        fun matchesDevice(): Boolean =
            manufacturer.equals(Build.MANUFACTURER, ignoreCase = true) &&
                (model?.equals(Build.MODEL, ignoreCase = true) ?: true)

        /** The devices this override matches, for logging. */
        fun describeDevice(): String =
            if (model == null) "$manufacturer devices" else "$manufacturer $model devices"
    }

    private data class AudioOutputOverride(
        override val manufacturer: String,
        override val model: String? = null,
        val broken: String,
        val working: String,
    ) : DeviceOverride

    /**
     * A broken video configuration on a device, and its working replacement. A null
     * [brokenVideoOutput] or [brokenHwDec] matches any value, so an override can target one value
     * alone (a video output broken regardless of hardware decoding, say) or the combination; a null
     * [workingVideoOutput] or [workingHwDec] keeps the requested value.
     */
    private data class VideoConfigOverride(
        override val manufacturer: String,
        override val model: String? = null,
        val brokenVideoOutput: String? = null,
        val brokenHwDec: String? = null,
        val workingVideoOutput: String? = null,
        val workingHwDec: String? = null,
    ) : DeviceOverride {
        /** The more values the override pins, the more specific it is. */
        override val specificity: Int
            get() = super.specificity + listOf(brokenVideoOutput, brokenHwDec).count { it != null }
    }

    /**
     * Samsung devices are known to have a broken AAudio implementation, which freezes playback upon
     * seeking.
     *
     * See https://github.com/mpv-android/mpv-android/issues/1283
     */
    private val audioOutputOverrides =
        listOf(
            AudioOutputOverride(
                manufacturer = "samsung",
                broken = "aaudio",
                working = "audiotrack",
            ),
        )

    /** No video output and hardware decoding configurations are known to be broken yet. */
    private val videoConfigOverrides = emptyList<VideoConfigOverride>()

    /**
     * Returns [audioOutput], or a working alternative when it is known to be broken on this device.
     */
    fun getWorkingAudioOutput(audioOutput: String): String {
        val override =
            audioOutputOverrides.findOverride { broken.equals(audioOutput, ignoreCase = true) }
                ?: return audioOutput
        Timber.i(
            "Audio output '${override.broken}' is known to be broken on ${override.describeDevice()}, using '${override.working}' instead",
        )
        return override.working
    }

    /**
     * Returns [videoOutput] and [hwDec], or working alternatives when they are known to be broken
     * on this device.
     */
    fun getWorkingVideoConfig(videoOutput: String, hwDec: String): Pair<String, String> {
        val override =
            videoConfigOverrides.findOverride {
                (brokenVideoOutput?.equals(videoOutput, ignoreCase = true) ?: true) &&
                    (brokenHwDec?.equals(hwDec, ignoreCase = true) ?: true)
            } ?: return Pair(videoOutput, hwDec)
        val workingVideoOutput = override.workingVideoOutput ?: videoOutput
        val workingHwDec = override.workingHwDec ?: hwDec
        Timber.i(
            "Video output '$videoOutput' with hardware decoding '$hwDec' is known to be broken on ${override.describeDevice()}, using '$workingVideoOutput' with '$workingHwDec' instead",
        )
        return Pair(workingVideoOutput, workingHwDec)
    }

    /**
     * The most specific override matching this device and the broken configuration, or null when
     * none matches.
     */
    private fun <T : DeviceOverride> List<T>.findOverride(isBroken: T.() -> Boolean): T? = filter {
        it.matchesDevice() && it.isBroken()
    }
        .maxByOrNull { it.specificity }
}
