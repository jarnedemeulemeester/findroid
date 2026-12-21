package dev.jdtech.jellyfin.repository

import timber.log.Timber

/**
 * Returns the remote result, falling back to [local] when the remote request fails or returns null.
 * If neither source provides the item, the original remote error is rethrown.
 */
internal suspend fun <T : Any> getRemoteOrLocal(
    remote: suspend () -> T?,
    local: suspend () -> T?,
): T {
    var remoteError: Exception? = null
    val remoteResult =
        try {
            remote()
        } catch (e: Exception) {
            remoteError = e
            Timber.e(e)
            null
        }
    return remoteResult
        ?: local()
        ?: throw remoteError
            ?: NoSuchElementException("Item is not available locally or on the server")
}

/**
 * Returns the non-empty remote list, falling back to [local] when the remote request fails or
 * returns no items. A successful empty remote result is only returned when there is no local
 * fallback data either. If the remote request failed and there is no local data, the remote error
 * is rethrown.
 */
internal suspend fun <T> getRemoteOrLocalList(
    remote: suspend () -> List<T>,
    local: suspend () -> List<T>,
): List<T> {
    var remoteError: Exception? = null
    val remoteResult =
        try {
            remote()
        } catch (e: Exception) {
            remoteError = e
            Timber.e(e)
            null
        }
    if (!remoteResult.isNullOrEmpty()) {
        return remoteResult
    }
    val localResult = local()
    if (localResult.isNotEmpty()) {
        return localResult
    }
    if (remoteResult != null) {
        return remoteResult
    }
    throw remoteError ?: IllegalStateException("Unable to load items")
}
