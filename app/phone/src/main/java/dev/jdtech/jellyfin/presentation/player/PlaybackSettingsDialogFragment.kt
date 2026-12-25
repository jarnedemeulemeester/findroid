package dev.jdtech.jellyfin.presentation.player

import android.app.Dialog
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.DialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.player.local.R
import dev.jdtech.jellyfin.player.local.presentation.PlayerViewModel

class PlaybackSettingsDialogFragment(private val viewModel: PlayerViewModel) : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val activity = requireActivity()
        val isRemote = viewModel.uiState.value.isRemoteStream

        val dp = { value: Int ->
            TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP,
                    value.toFloat(),
                    resources.displayMetrics,
                )
                .toInt()
        }

        val container =
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(8), 0, dp(8))
            }

        fun addSettingRow(iconRes: Int, title: String, subtitle: String, onClick: () -> Unit) {
            val selectableBg = TypedValue()
            activity.theme.resolveAttribute(
                android.R.attr.selectableItemBackground,
                selectableBg,
                true,
            )

            val row =
                LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundResource(selectableBg.resourceId)
                    setPadding(dp(24), dp(14), dp(24), dp(14))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        dismiss()
                        onClick()
                    }
                }

            val icon =
                ImageView(activity).apply {
                    setImageResource(iconRes)
                    layoutParams =
                        LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(16) }
                }

            val textColumn =
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams =
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

            val titleView =
                TextView(activity).apply {
                    text = title
                    setTextAppearance(
                        com.google.android.material.R.style.TextAppearance_Material3_BodyLarge,
                    )
                }

            val subtitleView =
                TextView(activity).apply {
                    text = subtitle
                    alpha = 0.7f
                    setTextAppearance(
                        com.google.android.material.R.style.TextAppearance_Material3_BodyMedium,
                    )
                }

            textColumn.addView(titleView)
            textColumn.addView(subtitleView)
            row.addView(icon)
            row.addView(textColumn)
            container.addView(row)
        }

        if (isRemote) {
            val options = viewModel.getAvailableQualityOptions(getString(R.string.quality_auto))
            val currentQualityLabel =
                options
                    .firstOrNull {
                        it.bitrate == viewModel.currentMaxBitrate &&
                            it.maxHeight == viewModel.currentMaxHeight
                    }
                    ?.label
                    ?: options.firstOrNull { it.bitrate == viewModel.currentMaxBitrate }?.label
                    ?: options.firstOrNull()?.label
                    ?: getString(R.string.quality_auto)

            addSettingRow(
                iconRes = CoreR.drawable.ic_sliders,
                title = getString(R.string.quality),
                subtitle = currentQualityLabel,
            ) {
                QualitySelectionDialogFragment(viewModel)
                    .show(parentFragmentManager, "qualityselectiondialog")
            }
        }

        val speedText =
            if (viewModel.playbackSpeed == viewModel.playbackSpeed.toInt().toFloat()) {
                "${viewModel.playbackSpeed.toInt()}x"
            } else {
                "${viewModel.playbackSpeed}x"
            }

        addSettingRow(
            iconRes = CoreR.drawable.ic_gauge,
            title = getString(R.string.playback_speed),
            subtitle = speedText,
        ) {
            SpeedSelectionDialogFragment(viewModel)
                .show(parentFragmentManager, "speedselectiondialog")
        }

        return MaterialAlertDialogBuilder(activity)
            .setTitle(getString(R.string.playback_settings))
            .setView(container)
            .create()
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
