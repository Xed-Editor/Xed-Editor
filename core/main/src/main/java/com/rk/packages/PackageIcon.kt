package com.rk.packages

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.rk.common.PackageType
import com.rk.resources.drawables

/** Icon of a package, falling back to the placeholder of its [type]. */
@Composable
fun PackageIcon(iconUrl: String?, type: PackageType, size: Dp) {
    val placeholder =
        when (type) {
            PackageType.THEME -> drawables.palette
            PackageType.ICON_PACK -> drawables.widgets
            else -> drawables.extension
        }

    AsyncImage(
        model =
            ImageRequest.Builder(LocalContext.current)
                .data(iconUrl)
                .placeholder(placeholder)
                .error(placeholder)
                .crossfade(true)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .build(),
        modifier = Modifier.size(size).clip(RoundedCornerShape(8.dp)),
        contentDescription = null,
    )
}
