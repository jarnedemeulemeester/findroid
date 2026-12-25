package dev.jdtech.jellyfin.player.local.domain

import androidx.core.net.toUri
import androidx.media3.common.MimeTypes
import dev.jdtech.jellyfin.models.FindroidChapter
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidSourceType
import dev.jdtech.jellyfin.models.FindroidSources
import dev.jdtech.jellyfin.player.core.domain.models.ExternalSubtitle
import dev.jdtech.jellyfin.player.core.domain.models.PlayerChapter
import dev.jdtech.jellyfin.player.core.domain.models.PlayerItem
import dev.jdtech.jellyfin.player.core.domain.models.PlayerPlayMethod
import dev.jdtech.jellyfin.player.core.domain.models.TrickplayInfo
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import java.util.UUID
import javax.inject.Inject
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlayMethod
import timber.log.Timber

class PlaylistManager
@Inject
internal constructor(
    private val repository: JellyfinRepository,
    private val appPreferences: AppPreferences,
    private val deviceProfileBuilder: DeviceProfileBuilder,
) {
    private var startItem: FindroidItem? = null
    private var items: List<FindroidItem> = emptyList()
    private val playerItems: MutableList<PlayerItem> = mutableListOf()
    var currentItemIndex: Int = 0

    suspend fun getInitialItem(
        itemId: UUID,
        itemKind: BaseItemKind,
        mediaSourceIndex: Int? = null,
        startFromBeginning: Boolean = false,
    ): PlayerItem? {
        Timber.d("Retrieving initial player item")

        val initialItem =
            when (itemKind) {
                BaseItemKind.MOVIE -> {
                    val movie = repository.getMovie(itemId)

                    items = listOf(movie)
                    movie
                }
                BaseItemKind.SERIES -> {
                    val nextUpEpisode = repository.getNextUp(itemId).firstOrNull()

                    val season =
                        if (nextUpEpisode != null) {
                            repository.getSeason(nextUpEpisode.seasonId)
                        } else {
                            val seasons = repository.getSeasons(itemId)
                            if (seasons.isEmpty()) {
                                return null
                            }
                            seasons.first()
                        }

                    val episodes =
                        repository
                            .getEpisodes(
                                seriesId = itemId,
                                seasonId = season.id,
                                fields = listOf(ItemFields.CHAPTERS, ItemFields.TRICKPLAY),
                            )
                            .filter { !it.missing }

                    if (episodes.isEmpty()) {
                        return null
                    }

                    val episode = nextUpEpisode ?: episodes.first()

                    items = episodes
                    episode
                }
                BaseItemKind.SEASON -> {
                    val season = repository.getSeason(itemId)
                    val episodes =
                        repository
                            .getEpisodes(
                                seriesId = season.seriesId,
                                seasonId = season.id,
                                fields = listOf(ItemFields.CHAPTERS, ItemFields.TRICKPLAY),
                            )
                            .filter { !it.missing }

                    if (episodes.isEmpty()) {
                        return null
                    }

                    val episode = episodes.first()

                    items = episodes
                    episode
                }
                BaseItemKind.EPISODE -> {
                    val episode = repository.getEpisode(itemId)

                    val episodes =
                        repository
                            .getEpisodes(
                                seriesId = episode.seriesId,
                                seasonId = episode.seasonId,
                                fields = listOf(ItemFields.CHAPTERS, ItemFields.TRICKPLAY),
                            )
                            .filter { !it.missing }

                    items = episodes
                    episode
                }
                else -> null
            }

        if (initialItem == null) {
            return null
        }

        startItem = initialItem

        currentItemIndex = items.indexOfFirst { it.id == initialItem.id }

        val playbackPosition =
            if (!startFromBeginning) initialItem.playbackPositionTicks.div(10000) else 0
        val playerItem = initialItem.toPlayerItem(mediaSourceIndex, playbackPosition)
        playerItems.add(playerItem)

        return playerItem
    }

    suspend fun getPreviousPlayerItem(): PlayerItem? {
        Timber.d("Retrieving previous player item")

        val itemIndex = currentItemIndex - 1
        val playerItem =
            when (startItem) {
                is FindroidMovie -> null
                is FindroidEpisode -> {
                    if (currentItemIndex == 0) {
                        null
                    } else {
                        val item = items[itemIndex]
                        if (playerItems.firstOrNull { it.itemId == item.id } == null) {
                            try {
                                item.toPlayerItem(null, 0L)
                            } catch (e: Exception) {
                                Timber.e("Failed to retrieve previous player item: $e")
                                null
                            }
                        } else {
                            null
                        }
                    }
                }
                else -> null
            }

        if (playerItem != null) {
            playerItems.add(playerItem)
        }

        return playerItem
    }

    suspend fun getNextPlayerItem(): PlayerItem? {
        Timber.d("Retrieving next player item")

        val itemIndex = currentItemIndex + 1
        val playerItem =
            when (startItem) {
                is FindroidMovie -> null
                is FindroidEpisode -> {
                    if (currentItemIndex == items.lastIndex) {
                        null
                    } else {
                        val item = items[itemIndex]
                        if (playerItems.firstOrNull { it.itemId == item.id } == null) {
                            try {
                                item.toPlayerItem(null, 0L)
                            } catch (e: Exception) {
                                Timber.e("Failed to retrieve next player item: $e")
                                null
                            }
                        } else {
                            null
                        }
                    }
                }
                else -> null
            }

        if (playerItem != null) {
            playerItems.add(playerItem)
        }

        return playerItem
    }

    fun setCurrentMediaItemIndex(itemId: UUID) {
        currentItemIndex = items.indexOfFirst { it.id == itemId }
    }

    suspend fun resolveItemWithBitrate(
        item: PlayerItem,
        maxBitrate: Int,
        maxHeight: Int? = null,
        playbackPosition: Long,
    ): PlayerItem? {
        val resolution =
            try {
                repository.getPlaybackResolution(
                    itemId = item.itemId,
                    mediaSourceId = item.mediaSourceId,
                    deviceProfile =
                        deviceProfileBuilder.build(
                            maxBitrateOverride = maxBitrate,
                            maxHeightOverride = maxHeight,
                        ),
                    maxStreamingBitrate = maxBitrate.takeIf { it > 0 },
                    startTimeTicks = playbackPosition.coerceAtLeast(0L).times(10_000L),
                )
            } catch (e: Exception) {
                Timber.e(
                    e,
                    "Failed to resolve PlaybackInfo for bitrate=$maxBitrate maxHeight=$maxHeight",
                )
                null
            } ?: return null

        if (resolution.streamUrl.isBlank()) return null

        val resolvedPlayMethod = resolution.playMethod.toPlayerPlayMethod()
        val externalSubtitles =
            if (resolution.mediaStreams.isNotEmpty()) {
                resolution.mediaStreams.toExternalSubtitles(
                    includeServerExternalDelivery =
                        resolvedPlayMethod != PlayerPlayMethod.DIRECT_PLAY,
                )
            } else {
                item.externalSubtitles
            }

        return item.copy(
            mediaSourceUri = resolution.streamUrl,
            playbackPosition = playbackPosition.coerceAtLeast(0L),
            externalSubtitles = externalSubtitles,
            playMethod = resolvedPlayMethod,
            playSessionId = resolution.playSessionId,
        )
    }

    suspend fun resolveFallbackTranscodeItem(
        item: PlayerItem,
        playbackPosition: Long,
    ): PlayerItem? {
        val resolution =
            try {
                repository.getPlaybackResolution(
                    itemId = item.itemId,
                    mediaSourceId = item.mediaSourceId,
                    deviceProfile = deviceProfileBuilder.buildSafeFallbackProfile(),
                    maxStreamingBitrate = null,
                    startTimeTicks = playbackPosition.coerceAtLeast(0L).times(10_000L),
                )
            } catch (e: Exception) {
                Timber.e(e, "Failed to resolve fallback transcode PlaybackInfo")
                null
            } ?: return null

        if (resolution.streamUrl.isBlank()) return null

        val resolvedPlayMethod = resolution.playMethod.toPlayerPlayMethod()
        val externalSubtitles =
            if (resolution.mediaStreams.isNotEmpty()) {
                resolution.mediaStreams.toExternalSubtitles(
                    includeServerExternalDelivery =
                        resolvedPlayMethod != PlayerPlayMethod.DIRECT_PLAY,
                )
            } else {
                item.externalSubtitles
            }

        return item.copy(
            mediaSourceUri = resolution.streamUrl,
            playbackPosition = playbackPosition.coerceAtLeast(0L),
            externalSubtitles = externalSubtitles,
            playMethod = resolvedPlayMethod,
            playSessionId = resolution.playSessionId,
        )
    }

    private suspend fun FindroidItem.toPlayerItem(
        mediaSourceIndex: Int?,
        playbackPosition: Long,
    ): PlayerItem {
        Timber.d("Converting FindroidItem ${this.id} to PlayerItem")

        val mediaSources = repository.getMediaSources(id, true)
        val mediaSource =
            if (mediaSourceIndex == null) {
                mediaSources.firstOrNull { it.type == FindroidSourceType.LOCAL } ?: mediaSources[0]
            } else {
                mediaSources[mediaSourceIndex]
            }

        var resolvedUri = mediaSource.path
        var resolvedPlayMethod = PlayerPlayMethod.DIRECT_PLAY
        var resolvedPlaySessionId: String? = null
        var resolvedMediaStreams = mediaSource.mediaStreams
        var resolvedSourceBitrate: Int? = null
        var resolvedSourceHeight: Int? =
            mediaSource.mediaStreams.firstOrNull { it.type == MediaStreamType.VIDEO }?.height

        if (mediaSource.type == FindroidSourceType.REMOTE) {
            val resolution =
                try {
                    repository.getPlaybackResolution(
                        itemId = id,
                        mediaSourceId = mediaSource.id,
                        deviceProfile = deviceProfileBuilder.build(),
                        maxStreamingBitrate = null,
                        startTimeTicks = playbackPosition.coerceAtLeast(0L).times(10_000L),
                    )
                } catch (e: Exception) {
                    Timber.w(
                        e,
                        "Failed to resolve dynamic PlaybackInfo, falling back to direct play",
                    )
                    null
                }
            if (resolution != null && resolution.streamUrl.isNotBlank()) {
                resolvedUri = resolution.streamUrl
                resolvedPlayMethod = resolution.playMethod.toPlayerPlayMethod()
                resolvedPlaySessionId = resolution.playSessionId
                resolvedSourceBitrate = resolution.sourceBitrate
                if (resolution.sourceHeight != null) {
                    resolvedSourceHeight = resolution.sourceHeight
                }
                if (resolution.mediaStreams.isNotEmpty()) {
                    resolvedMediaStreams = resolution.mediaStreams
                }
            }
        }

        val externalSubtitles =
            resolvedMediaStreams.toExternalSubtitles(
                includeServerExternalDelivery = resolvedPlayMethod != PlayerPlayMethod.DIRECT_PLAY,
            )
        val trickplayInfo =
            when (this) {
                is FindroidSources -> {
                    this.trickplayInfo?.get(mediaSource.id)?.let {
                        TrickplayInfo(
                            width = it.width,
                            height = it.height,
                            tileWidth = it.tileWidth,
                            tileHeight = it.tileHeight,
                            thumbnailCount = it.thumbnailCount,
                            interval = it.interval,
                            bandwidth = it.bandwidth,
                        )
                    }
                }
                else -> null
            }
        return PlayerItem(
            name = name,
            itemId = id,
            mediaSourceId = mediaSource.id,
            mediaSourceUri = resolvedUri,
            playbackPosition = playbackPosition,
            parentIndexNumber = if (this is FindroidEpisode) parentIndexNumber else null,
            indexNumber = if (this is FindroidEpisode) indexNumber else null,
            indexNumberEnd = if (this is FindroidEpisode) indexNumberEnd else null,
            externalSubtitles = externalSubtitles,
            chapters = chapters.toPlayerChapters(),
            trickplayInfo = trickplayInfo,
            playMethod = resolvedPlayMethod,
            playSessionId = resolvedPlaySessionId,
            sourceBitrate = resolvedSourceBitrate,
            sourceHeight = resolvedSourceHeight,
        )
    }

    private fun List<dev.jdtech.jellyfin.models.FindroidMediaStream>.toExternalSubtitles(
        includeServerExternalDelivery: Boolean = false,
    ): List<ExternalSubtitle> {
        return filter { mediaStream ->
            val isDeliverableExternal =
                mediaStream.isExternal ||
                    (includeServerExternalDelivery && mediaStream.isExternalDelivery)
            isDeliverableExternal &&
                mediaStream.type == MediaStreamType.SUBTITLE &&
                !mediaStream.path.isNullOrBlank()
        }
            .map { mediaStream ->
                val label =
                    mediaStream.displayTitle?.takeIf { it.isNotBlank() } ?: mediaStream.title
                ExternalSubtitle(
                    label,
                    mediaStream.language,
                    mediaStream.path!!.toUri(),
                    when (mediaStream.codec.lowercase()) {
                        "subrip",
                        "srt" -> MimeTypes.APPLICATION_SUBRIP
                        "webvtt",
                        "vtt" -> MimeTypes.TEXT_VTT
                        "ass",
                        "ssa" -> MimeTypes.TEXT_SSA
                        else -> MimeTypes.TEXT_UNKNOWN
                    },
                )
            }
    }

    private fun PlayMethod.toPlayerPlayMethod(): PlayerPlayMethod =
        when (this) {
            PlayMethod.DIRECT_PLAY -> PlayerPlayMethod.DIRECT_PLAY
            PlayMethod.DIRECT_STREAM -> PlayerPlayMethod.DIRECT_STREAM
            PlayMethod.TRANSCODE -> PlayerPlayMethod.TRANSCODE
        }

    private fun List<FindroidChapter>.toPlayerChapters(): List<PlayerChapter> {
        return this.map { chapter ->
            PlayerChapter(startPosition = chapter.startPosition, name = chapter.name)
        }
    }
}
