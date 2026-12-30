package com.example.ui.features

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.extensions.gecko.PendingAddonInstallPrompt
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassStyle

/**
 * Confirmation dialog triggered by GeckoView's [org.mozilla.geckoview.WebExtensionController.PromptDelegate]
 * whenever a Firefox add-on requests installation from AMO (addons.mozilla.org) or a local .xpi file.
 */
@Composable
fun GeckoAddonInstallDialog(
    prompt: PendingAddonInstallPrompt,
    onConfirm: (allowPrivateBrowsing: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val glassStyle = LocalGlassStyle.current
    var allowPrivate by remember(prompt.addonId) {
        mutableStateOf(prompt.defaultAllowPrivateBrowsing)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Add ${prompt.name}?", style = MaterialTheme.typography.titleMedium)
                val subtitle = buildString {
                    append("v${prompt.version}")
                    if (prompt.creatorName.isNotBlank()) {
                        append(" • by ${prompt.creatorName}")
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "This Mozilla Firefox add-on will be installed in BeeSurf's GeckoView engine.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val allPerms = (prompt.permissions + prompt.origins + prompt.dataCollectionPermissions)
                    .filter { it.isNotBlank() }
                    .distinct()

                if (allPerms.isNotEmpty()) {
                    Text(
                        text = "Requested permissions:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            allPerms.take(12).forEach { perm ->
                                Text(
                                    text = "• $perm",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (allPerms.size > 12) {
                                Text(
                                    text = "• +${allPerms.size - 12} more permissions",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "No special permissions requested.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = allowPrivate,
                        onCheckedChange = { allowPrivate = it }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Allow in Private Browsing tabs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(allowPrivate) },
                colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
            ) {
                Text("Add Extension")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
