package com.rk.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

internal class XedSnackbarVisuals(
    override val message: String,
    override val actionLabel: String?,
    override val withDismissAction: Boolean,
    override val duration: SnackbarDuration,
    val isError: Boolean,
) : SnackbarVisuals

@Composable
internal fun XedSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        val isError = (data.visuals as? XedSnackbarVisuals)?.isError == true
        val colors = MaterialTheme.colorScheme
        Snackbar(
            snackbarData = data,
            containerColor = if (isError) colors.error else colors.surfaceVariant,
            contentColor = if (isError) colors.onError else colors.onSurfaceVariant,
            actionColor = if (isError) colors.onError else colors.primary,
            dismissActionContentColor = if (isError) colors.onError else colors.onSurfaceVariant,
        )
    }
}
