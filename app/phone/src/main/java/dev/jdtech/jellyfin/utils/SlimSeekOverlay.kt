package dev.jdtech.jellyfin.utils

import android.app.Activity
import android.content.Context
import android.view.View
import android.widget.ImageButton
import android.widget.Toast
import dev.jdtech.jellyfin.R
import dev.jdtech.jellyfin.core.R as CoreR
import java.lang.ref.WeakReference

/**
 * Hides the stock seek scrubber overlay (thumbnail and time) while swiping. Toggle in the player
 * top bar.
 */
object SlimSeekOverlay {
    private const val PREFS_FILE = "slim_seek"
    private const val PREF_ENABLED = "enabled"

    private var attachedActivity: WeakReference<Activity>? = null
    private var scrubber: View? = null

    fun attach(activity: Activity) {
        if (attachedActivity?.get() === activity) return
        attachedActivity = WeakReference(activity)
        val view = activity.findViewById<View>(R.id.progress_scrubber_layout) ?: return
        scrubber = view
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
                    if (enabled) "Slim seek overlay on" else "Slim seek overlay off",
                    Toast.LENGTH_SHORT,
                )
                .show()
        }
    }

    private fun updateButtonIcon(button: ImageButton, activity: Context) {
        button.setImageResource(
            if (isEnabled(activity)) CoreR.drawable.ic_eye else CoreR.drawable.ic_eye_off,
        )
    }
}
