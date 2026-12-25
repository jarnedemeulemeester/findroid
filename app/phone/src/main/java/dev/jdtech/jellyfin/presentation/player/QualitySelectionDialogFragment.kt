package dev.jdtech.jellyfin.presentation.player

import android.app.Dialog
import android.os.Bundle
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.DialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dev.jdtech.jellyfin.player.local.R
import dev.jdtech.jellyfin.player.local.presentation.PlayerViewModel

class QualitySelectionDialogFragment(private val viewModel: PlayerViewModel) : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val options = viewModel.getAvailableQualityOptions(getString(R.string.quality_auto))
        val qualityLabels = options.map { it.label }.toTypedArray()
        val selectedIndex =
            options
                .indexOfFirst {
                    it.bitrate == viewModel.currentMaxBitrate &&
                        it.maxHeight == viewModel.currentMaxHeight
                }
                .takeIf { it >= 0 }
                ?: options
                    .indexOfFirst { it.bitrate == viewModel.currentMaxBitrate }
                    .coerceAtLeast(0)

        return activity?.let { activity ->
            val builder = MaterialAlertDialogBuilder(activity)
            builder.setTitle(getString(R.string.select_quality)).setSingleChoiceItems(
                qualityLabels,
                selectedIndex,
            ) { dialog, which ->
                val option = options[which]
                viewModel.selectQuality(option.bitrate, option.maxHeight)
                dialog.dismiss()
            }
            builder.create()
        } ?: throw IllegalStateException("Activity cannot be null")
    }

    override fun onDestroy() {
        super.onDestroy()
        // Fix for hiding the system bars on API < 30
        activity?.window?.let {
            WindowCompat.getInsetsController(it, it.decorView).apply {
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}
