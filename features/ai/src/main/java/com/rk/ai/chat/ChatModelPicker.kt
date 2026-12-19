package com.rk.ai.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rk.ai.api.AiExtensions
import com.rk.ai.provider.AiEffort
import com.rk.ai.provider.AiModel
import com.rk.ai.provider.AiModelCatalog
import com.rk.ai.provider.AiProviderRuntime
import com.rk.ai.settings.AiSettings
import com.rk.ai.settings.labelRes
import com.rk.resources.strings

/**
 * Compact model and reasoning-effort chips shown above the composer. They share one slim row so the model selection no
 * longer takes the height of a full text button.
 */
@Composable
internal fun ChatModelPicker(controller: AiChatController) {
    val providers by AiExtensions.providers.collectAsState()
    val extensions by AiExtensions.models.collectAsState()
    val active = AiProviderRuntime.activeProvider()
    val modelId = AiProviderRuntime.modelId()
    val model = AiProviderRuntime.model()
    val enabled = !controller.anyChatRunning && providers.isNotEmpty()

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f, fill = false)) {
            var expanded by remember(enabled) { mutableStateOf(false) }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier.alpha(if (enabled) 1f else 0.38f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable(enabled = enabled) { expanded = true }
                        .padding(start = 8.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            ) {
                Icon(active.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text =
                        AiModelCatalog.find(active.id, modelId)?.displayName ?: modelId.ifBlank { active.displayName },
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(strings.ai_model),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.widthIn(max = 320.dp).heightIn(max = 420.dp),
            ) {
                providers
                    .filterNot { provider -> provider.requiresApiKey && AiSettings.apiKey(provider.id).isBlank() }
                    .forEachIndexed { index, provider ->
                        if (index > 0) {
                            HorizontalDivider()
                        }

                        val models = remember(provider, extensions) { AiModelCatalog.modelsFor(provider.id) }
                        val choices = models.withSavedModel(provider.id, AiSettings.modelId(provider.id))
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(provider.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text =
                                    if (choices.isEmpty()) {
                                        stringResource(strings.ai_no_model, provider.displayName)
                                    } else {
                                        provider.displayName
                                    },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        choices.forEach { model ->
                            DropdownMenuItem(
                                text = { Text(model.displayName) },
                                trailingIcon = {
                                    if (active.id == provider.id && modelId == model.id) {
                                        Icon(Icons.Filled.Check, contentDescription = null)
                                    }
                                },
                                onClick = {
                                    expanded = false
                                    if (!controller.anyChatRunning) {
                                        AiSettings.setModelId(provider.id, model.id)
                                        AiSettings.providerId = provider.id
                                    }
                                },
                            )
                        }
                    }
            }
        }

        if (AiProviderRuntime.supportsEffort(model)) {
            Spacer(Modifier.width(6.dp))
            ChatEffortPicker(enabled = !controller.anyChatRunning)
        }
    }
}

@Composable
private fun ChatEffortPicker(enabled: Boolean) {
    val effort = AiSettings.currentEffort()
    var expanded by remember(enabled) { mutableStateOf(false) }

    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier.alpha(if (enabled) 1f else 0.38f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .clickable(enabled = enabled) { expanded = true }
                    .padding(start = 8.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        ) {
            Text(
                text = stringResource(strings.ai_effort_chip, stringResource(effort.labelRes())),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(Modifier.width(2.dp))
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(strings.ai_effort),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(max = 220.dp),
        ) {
            Text(
                text = stringResource(strings.ai_effort),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            AiEffort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.labelRes())) },
                    trailingIcon = {
                        if (option == effort) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    },
                    onClick = {
                        expanded = false
                        AiSettings.setEffort(option)
                    },
                )
            }
        }
    }
}

// Settings also allows a custom model ID that is absent from the provider's catalog.
internal fun List<AiModel>.withSavedModel(providerId: String, savedId: String): List<AiModel> =
    if (savedId.isBlank() || any { it.id == savedId }) {
        this
    } else {
        this + AiModel(id = savedId, providerId = providerId)
    }
