package com.rk.ai.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rk.ai.api.AiExtensions
import com.rk.ai.provider.AiModel
import com.rk.ai.provider.AiModelCatalog
import com.rk.ai.provider.AiProviderRuntime
import com.rk.ai.settings.AiSettings
import com.rk.resources.strings

@Composable
internal fun ChatModelPicker(controller: AiChatController) {
    val providers by AiExtensions.providers.collectAsState()
    val extensions by AiExtensions.models.collectAsState()
    val active = AiProviderRuntime.activeProvider()
    val modelId = AiProviderRuntime.modelId()
    val enabled = !controller.anyChatRunning && providers.isNotEmpty()
    var expanded by remember(enabled) { mutableStateOf(false) }

    Box(Modifier.padding(horizontal = 8.dp)) {
        TextButton(onClick = { expanded = true }, enabled = enabled) {
            Icon(active.icon, contentDescription = active.displayName, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = AiModelCatalog.find(active.id, modelId)?.displayName ?: modelId.ifBlank { active.displayName },
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(strings.ai_model))
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(max = 320.dp).heightIn(max = 420.dp),
        ) {
            Text(
                stringResource(strings.ai_chat_model_scope),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            providers.forEach { provider ->
                if (provider.requiresApiKey && AiSettings.apiKey(provider.id).isBlank()) return@forEach

                HorizontalDivider()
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
                            if (choices.isEmpty()) stringResource(strings.ai_no_model, provider.displayName)
                            else provider.displayName,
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
}

// Settings also allows a custom model ID that is absent from the provider's catalog.
internal fun List<AiModel>.withSavedModel(providerId: String, savedId: String): List<AiModel> =
    if (savedId.isBlank() || any { it.id == savedId }) this
    else this + AiModel(id = savedId, providerId = providerId)
