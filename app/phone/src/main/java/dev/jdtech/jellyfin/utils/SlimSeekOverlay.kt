package dev.jdtech.jellyfin.utils

import android.app.Activity
import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.Toast
import dev.jdtech.jellyfin.R
import dev.jdtech.jellyfin.core.R as CoreR
import java.lang.ref.WeakReference

/**
 * Moves the stock seek scrubber overlay to a translucent bar at the bottom of the screen while
 * seeking and hides it immediately when the gesture ends. Toggle from the player top bar.
 */
object SlimSeekOverlay {
    private const val PREFS_FILE = "slim_seek"
    private const val PREF_ENABLED = "enabled"

    private var attachedActivity: WeakReference<Activity>? = null
    private var scrubber: View? = null
    private var hijacked = false
    private var shownByDrag = false
    private var originalParams: FrameLayout.LayoutParams? = null
    private var originalBackground: android.graphics.drawable.Drawable? = null
    private var originalAlpha = 1f

    fun attach(activity: Activity) {
        if (attachedActivity?.get() === activity) return
        attachedActivity = WeakReference(activity)
        installLayoutHook(activity)
        bindToggleButton(activity)
    }

    fun onDispatchTouch(activity: Activity, event: MotionEvent) {
        if (!isEnabled(activity)) return
        if (
            event.actionMasked == MotionEvent.ACTION_UP ||
                event.actionMasked == MotionEvent.ACTION_CANCEL
        ) {
            if (shownByDrag) {
                shownByDrag = false
                // Fade out instantly but stay VISIBLE: the stock gesture checks
                // progressScrubberLayout.isVisible on release before calling seekTo.
                scrubber?.alpha = 0f
                scrubber?.post { scrubber?.visibility = View.GONE }
            }
        }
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
            restoreScrubber()
        }
    }

    private fun installLayoutHook(activity: Activity) {
        val view = activity.findViewById<View>(R.id.progress_scrubber_layout) ?: return
        scrubber = view
        view.viewTreeObserver.addOnGlobalLayoutListener {
            if (!isEnabled(activity)) return@addOnGlobalLayoutListener
            val visible = view.visibility == View.VISIBLE
            if (!visible) {
                shownByDrag = false
                return@addOnGlobalLayoutListener
            }
            if (!hijacked) {
                hijack(view)
            }
            view.alpha = 0.55f
            shownByDrag = true
        }
    }

    private fun hijack(view: View) {
        val params = view.layoutParams as? FrameLayout.LayoutParams ?: return
        originalParams = FrameLayout.LayoutParams(params)
        originalBackground = view.background
        originalAlpha = view.alpha

        params.width = FrameLayout.LayoutParams.MATCH_PARENT
        params.gravity = Gravity.BOTTOM
        params.setMargins(16, 0, 16, 24)
        view.layoutParams = params
        view.background = null
        view.alpha = 0.55f
        view.findViewById<View>(R.id.progress_scrubber_trickplay)?.visibility = View.GONE
        hijacked = true
    }

    private fun restoreScrubber() {
        val view = scrubber ?: return
        originalParams?.let { view.layoutParams = FrameLayout.LayoutParams(it) }
        view.background = originalBackground
        view.alpha = originalAlpha
        view.findViewById<View>(R.id.progress_scrubber_trickplay)?.visibility = View.VISIBLE
        hijacked = false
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
            if (isEnabled(activity)) CoreR.drawable.ic_eye_off else CoreR.drawable.ic_eye,
        )
    }
}
