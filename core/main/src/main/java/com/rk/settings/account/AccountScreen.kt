package com.rk.settings.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.rk.account.AccountConfig
import com.rk.account.AccountManager
import com.rk.account.AccountUser
import com.rk.components.compose.preferences.base.PreferenceLayout
import com.rk.resources.drawables
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.utils.openInBrowser
import com.rk.utils.toast
import kotlinx.coroutines.launch

@Composable
fun AccountScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session by AccountManager.session.collectAsState()
    val signInState by AccountManager.signInState.collectAsState()
    var confirmSignOut by remember { mutableStateOf(false) }

    val signedIn = session != null

    PreferenceLayout(
        label = stringResource(strings.account),
        verticalArrangement = if (signedIn) Arrangement.spacedBy(8.dp) else Arrangement.Center,
        horizontalAlignment = if (signedIn) Alignment.Start else Alignment.CenterHorizontally,
        fab = {
            if (signedIn) {
                ExtendedFloatingActionButton(
                    onClick = { openInBrowser(context, AccountConfig.PUBLISH_URL) },
                    icon = { Icon(imageVector = Icons.Outlined.Add, contentDescription = null) },
                    text = { Text(stringResource(strings.publish)) },
                )
            }
        },
        actions = {
            if (signedIn) {
                TextButton(
                    colors = ButtonDefaults.textButtonColors().copy(contentColor = MaterialTheme.colorScheme.error),
                    onClick = { confirmSignOut = true },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(painter = painterResource(drawables.logout), contentDescription = null)
                        Text(text = stringResource(id = strings.account_sign_out))
                    }
                }
            }
        },
    ) {
        val current = session
        if (current == null) {
            SignedOutSection(
                state = signInState,
                onSignIn = {
                    scope.launch {
                        AccountManager.startSignIn()
                            .onSuccess { url -> openInBrowser(context, url) }
                            .onFailure { toast(it.message ?: strings.account_sign_in_failed.getString()) }
                    }
                },
                onCancel = { AccountManager.cancelSignIn() },
            )
        } else {
            SignedInSection(session = current)
            Spacer(Modifier.height(88.dp))
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(strings.account_sign_out_confirm_title)) },
            text = { Text(stringResource(strings.account_sign_out_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmSignOut = false
                        scope.launch {
                            AccountManager.signOut()
                            toast(strings.account_sign_out_success)
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(strings.account_sign_out))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text(stringResource(strings.cancel)) }
            },
        )
    }
}

@Composable
fun ProfileIcon(user: AccountUser?, avatarSize: Dp) {
    if (user == null || user.image.isNullOrBlank()) {
        Surface(shape = CircleShape) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(avatarSize)) {
                Icon(
                    imageVector = Icons.Outlined.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(avatarSize),
                )
            }
        }
    } else {
        SubcomposeAsyncImage(
            model = user.image,
            contentDescription = null,
            modifier = Modifier.size(avatarSize).clip(CircleShape),
            loading = {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = null,
                            modifier = Modifier.size(avatarSize),
                        )
                    }
                }
            },
        )
    }
}
