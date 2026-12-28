package dev.jdtech.jellyfin.utils

import android.app.Activity
import android.content.Context
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.ImageButton
import android.widget.Toast
import dev.jdtech.jellyfin.R
import dev.jdtech.jellyfin.core.R as CoreR
import java.lang.ref.WeakReference

/**
 * Slims down what the player draws over the video. While enabled, the stock seek scrubber overlay
 * (thumbnail and time) stays hidden while swiping, and the controls appear without their
 * full-screen black scrim so the video stays visible behind them. Toggle in the player top bar;
 * disabled restores the stock behaviour.
 */
object SlimSeekOverlay {
    private const val PREFS_FILE = "slim_seek"
    private const val PREF_ENABLED = "enabled"

    private var attachedActivity: WeakReference<Activity>? = null
    private var scrubber: View? = null
    private var controls: View? = null
    private var stockControlsBackground: Drawable? = null

    fun attach(activity: Activity) {
        if (attachedActivity?.get() === activity) return
        attachedActivity = WeakReference(activity)
        val view = activity.findViewById<View>(R.id.progress_scrubber_layout) ?: return
        scrubber = view
        controls =
            activity.findViewById<View>(R.id.player_controls)?.also {
                stockControlsBackground = it.background
            }
        applyControlsScrim(activity)
        view.viewTreeObserver.addOnGlobalLayoutListener {
            if (!isEnabled(activity)) return@addOnGlobalLayoutListener
            if (view.visibility == View.VISIBLE) {
                view.alpha = 0f
                view.findViewById<View>(R.id.progress_scrubber_trickplay)?.visibility = View.GONE
            }
        }
        bindToggleButton(activity)
    }

    fun isEnabled(context: Context): Boolean =
        context
            .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            .getBoolean(PREF_ENABLED, true)

    private fun setEnabled(context: Context, enabled: Boolean) {
        context
            .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(PREF_ENABLED, enabled)
            .apply()
        applyControlsScrim(context)
        if (!enabled) {
            scrubber?.alpha = 1f
            scrubber?.findViewById<View>(R.id.progress_scrubber_trickplay)?.visibility =
                View.VISIBLE
        }
    }

    private fun bindToggleButton(activity: Activity) {
        val button = activity.findViewById<ImageButton>(R.id.btn_slim_seek) ?: return
        updateButtonIcon(button, activity)
        button.setOnClickListener {
            val enabled = !isEnabled(activity)
            setEnabled(activity, enabled)
            updateButtonIcon(button, activity)
            Toast.makeText(
                    activity,
                    if (enabled) "Player overlays hidden" else "Player overlays shown",
                    Toast.LENGTH_SHORT,
                )
                .show()
        }
    }

    // Closed eye = overlays hidden (slim on). Open eye = the stock overlays are shown.
    private fun updateButtonIcon(button: ImageButton, activity: Context) {
        button.setImageResource(
            if (isEnabled(activity)) CoreR.drawable.ic_eye_off else CoreR.drawable.ic_eye,
        )
    }

    // The controls layer carries a full-screen black scrim as its background. Drop it so the
    // video stays visible behind the controls while slim is on; put the stock one back otherwise.
    private fun applyControlsScrim(context: Context) {
        controls?.background = if (isEnabled(context)) null else stockControlsBackground
    }
}
