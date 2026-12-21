package dev.jdtech.jellyfin.core.presentation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil3.gif.AnimatedImageDecoder
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest

private val posterHeaders =
    NetworkHeaders.Builder().set("Accept", "image/gif, image/webp, image/jpeg, image/png").build()

@Composable
fun rememberPosterModel(imageUri: Uri?, allowAnimatedImages: Boolean): Any? {
    if (!allowAnimatedImages || imageUri == null) return imageUri

    val context = LocalContext.current
    return remember(context, imageUri) {
        // Jellyfin can return a static conversion for the same URL without the Accept header.
        val cacheKey = "animated:$imageUri"
        ImageRequest.Builder(context)
            .data(imageUri)
            .httpHeaders(posterHeaders)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .decoderFactory(AnimatedImageDecoder.Factory())
            .build()
    }
}
