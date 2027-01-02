package com.rk.packages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.rk.common.PackageType
import com.rk.resources.drawables
import com.rk.resources.strings

/** Icon of a package, falling back to the placeholder of its [type]. */
@Composable
fun PackageIcon(iconUrl: String?, type: PackageType, size: Dp, isDebug: Boolean = false) {
    val placeholder =
        when (type) {
            PackageType.THEME -> drawables.palette
            PackageType.ICON_PACK -> drawables.widgets
            else -> drawables.extension
        }

    Box(modifier = Modifier.size(size)) {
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

        if (isDebug) {
            val badgeSize = size * 0.5f
            Box(
                modifier =
                    Modifier.align(Alignment.BottomEnd)
                        .padding(1.dp)
                        .size(badgeSize)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(drawables.debug),
                    contentDescription = stringResource(strings.debug),
                    modifier = Modifier.size(badgeSize * 0.72f),
                    tint = MaterialTheme.colorScheme.onTertiary,
                )
            }
        }
    }
}
