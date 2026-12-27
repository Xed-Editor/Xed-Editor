package com.rk.settings.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rk.account.AccountConfig
import com.rk.account.AccountPackage
import com.rk.account.AccountPackageRegistry
import com.rk.account.AccountSession
import com.rk.account.AccountUser
import com.rk.common.PackageType
import com.rk.components.SettingsItem
import com.rk.components.compose.preferences.base.PreferenceGroup
import com.rk.components.compose.preferences.base.PreferenceTemplate
import com.rk.icons.pack.IconPackEntry
import com.rk.packages.PackageIcon
import com.rk.packages.StoreManager
import com.rk.resources.drawables
import com.rk.resources.strings
import com.rk.theme.ThemeEntry
import com.rk.theme.Typography
import com.rk.utils.openInBrowser
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

@Composable
fun SignedInSection(session: AccountSession) {
    val user = session.user

    var extensions by remember(session.accessToken) { mutableStateOf<List<AccountPackage>>(emptyList()) }
    var themes by remember(session.accessToken) { mutableStateOf<List<AccountPackage>>(emptyList()) }
    var iconPacks by remember(session.accessToken) { mutableStateOf<List<AccountPackage>>(emptyList()) }
    var isLoading by remember(session.accessToken) { mutableStateOf(true) }

    LaunchedEffect(session.accessToken) {
        isLoading = true
        coroutineScope {
            val extensionsDeferred = async { AccountPackageRegistry.fetchPublished(PackageType.EXTENSION) }
            val themesDeferred = async { StoreManager.fetchMyThemes().map { it.toAccountPackage() } }
            val iconPacksDeferred = async { StoreManager.fetchMyIconPacks().map { it.toAccountPackage() } }

            extensions = extensionsDeferred.await()
            themes = themesDeferred.await()
            iconPacks = iconPacksDeferred.await()
        }
        isLoading = false
    }

    PreferenceGroup { ProfileCard(user) }

    if (isLoading) {
        Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        }
    }

    if (extensions.isNotEmpty()) {
        PreferenceGroup(heading = stringResource(strings.ext)) { extensions.forEach { AccountPackageItem(it) } }
    }

    if (themes.isNotEmpty()) {
        PreferenceGroup(heading = stringResource(strings.themes)) { themes.forEach { AccountPackageItem(it) } }
    }

    if (iconPacks.isNotEmpty()) {
        PreferenceGroup(heading = stringResource(strings.icon_packs)) { iconPacks.forEach { AccountPackageItem(it) } }
    }
}

@Composable
private fun AccountPackageItem(pkg: AccountPackage) {
    val context = LocalContext.current

    PreferenceTemplate(
        modifier =
            Modifier.fillMaxWidth()
                .clickable(
                    onClick = {
                        openInBrowser(context, pkg.detailUrl)
                    },
                ),
        startWidget = { PackageIcon(iconUrl = pkg.iconUrl, type = pkg.type, size = 48.dp) },
        title = {
            Text(
                text = pkg.name,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        description = {
            Text(
                text = "v${pkg.version}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = Typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        endWidget = {
            Icon(
                modifier = Modifier.padding(16.dp),
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
            )
        },
    )
}

@Composable
fun ProfileCard(user: AccountUser?) {
    val context = LocalContext.current
    val avatarSize = 36.dp

    if (user != null) {
        SettingsItem(
            startWidget = {
                Box(modifier = Modifier.padding(start = 16.dp)) { ProfileIcon(user = user, avatarSize = avatarSize) }
            },
            onClick = {
                openInBrowser(context, AccountConfig.DASHBOARD_URL)
            },
            label = user.name.takeIf { it.isNotBlank() } ?: stringResource(strings.unknown),
            description = user.email,
            showSwitch = false,
            endWidget = {
                Icon(
                    painter = painterResource(drawables.open_in_new),
                    contentDescription = stringResource(strings.account_manage),
                    modifier = Modifier.padding(end = 16.dp),
                )
            },
        )
    }
}

private fun ThemeEntry.toAccountPackage() =
    AccountPackage(
        id = id,
        type = PackageType.THEME,
        name = manifest.name,
        description = manifest.description,
        version = manifest.version,
        iconUrl = StoreManager.getThemeIconUrl(id),
        updatedAt = updatedAt,
        detailUrl = "${AccountConfig.WEB_BASE}/themes/$id",
    )

private fun IconPackEntry.toAccountPackage() =
    AccountPackage(
        id = id,
        type = PackageType.ICON_PACK,
        name = manifest.name,
        description = manifest.description,
        version = manifest.version,
        iconUrl = StoreManager.getIconPackIconUrl(id),
        updatedAt = updatedAt,
        detailUrl = "${AccountConfig.WEB_BASE}/icon-pack/$id",
    )
