package dev.jdtech.jellyfin.utils

import android.util.Log
import timber.log.Timber

/**
 * A [Timber.Tree] for release builds that only logs messages with a priority of [Log.INFO] or
 * higher. Verbose and debug messages are discarded.
 */
class ReleaseTree : Timber.Tree() {

    override fun isLoggable(tag: String?, priority: Int) = priority >= Log.INFO

    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        if (priority == Log.ASSERT) {
            Log.wtf(tag, message)
        } else {
            Log.println(priority, tag, message)
        }
    }
}
