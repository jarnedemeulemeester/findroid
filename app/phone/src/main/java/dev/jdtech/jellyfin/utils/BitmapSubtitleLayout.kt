package dev.jdtech.jellyfin.utils

import android.view.View
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.ui.PlayerView
import androidx.media3.ui.R

/** Map bitmap subtitles to the visible video frame while keeping text subtitles full-screen. */
internal class BitmapSubtitleLayout(private val playerView: PlayerView) : Player.Listener {
    private val frame = playerView.findViewById<View>(R.id.exo_content_frame)
    private var showingBitmap = false

    init {
        frame.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            // Wait for the current layout pass to finish so SubtitleView remeasures its child.
            frame.post { if (showingBitmap) updateBounds() }
        }
        playerView.player?.currentCues?.let(::onCues)
    }

    override fun onCues(cueGroup: CueGroup) {
        // Keep the current layout between successive subtitles on the same track.
        if (cueGroup.cues.isEmpty()) return
        val bitmap = cueGroup.cues.any { it.bitmap != null }
        if (bitmap == showingBitmap) return
        showingBitmap = bitmap
        if (bitmap) updateBounds() else playerView.subtitleView?.setPadding(0, 0, 0, 0)
    }

    private fun updateBounds() {
        // In zoom mode the frame can extend beyond the player. Never pad with negative insets.
        playerView.subtitleView?.setPadding(
            frame.left.coerceAtLeast(0),
            frame.top.coerceAtLeast(0),
            (playerView.width - frame.right).coerceAtLeast(0),
            (playerView.height - frame.bottom).coerceAtLeast(0),
        )
    }
}
