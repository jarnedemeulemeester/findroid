package dev.jdtech.jellyfin.models

import org.jellyfin.sdk.model.api.PlayMethod

data class PlaybackResolution(
    val mediaSourceId: String,
    val streamUrl: String,
    val playMethod: PlayMethod,
    val playSessionId: String?,
    val mediaStreams: List<FindroidMediaStream> = emptyList(),
    val sourceBitrate: Int? = null,
    val sourceHeight: Int? = null,
)
