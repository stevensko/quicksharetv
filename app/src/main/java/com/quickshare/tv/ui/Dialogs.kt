package com.quickshare.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.OutlinedButtonDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.quickshare.tv.DownloadFolderConfig
import com.quickshare.tv.QuickSharePrefs
import com.quickshare.tv.ui.components.AlertExclamationIcon
import com.quickshare.tv.ui.components.FolderIcon
import com.quickshare.tv.ui.components.InfoCircleIcon
import com.quickshare.tv.ui.components.darkOutlinedButtonBorder
import com.quickshare.tv.ui.components.darkOutlinedButtonColors
import com.quickshare.tv.ui.theme.PixelButtonContainer
import com.quickshare.tv.ui.theme.PixelButtonContent
import com.quickshare.tv.ui.theme.PixelButtonFocused
import com.quickshare.tv.ui.theme.PixelIconBadge
import com.quickshare.tv.ui.theme.PixelPillActive
import com.quickshare.tv.ui.theme.PixelSectionLabel
import com.quickshare.tv.ui.theme.StatusError
import com.quickshare.tv.ui.theme.StatusErrorBorder
import com.quickshare.tv.ui.theme.TvBorderFocused
import com.quickshare.tv.ui.theme.TvOnSurface
import com.quickshare.tv.ui.theme.TvOnSurfaceMuted
import com.quickshare.tv.ui.theme.TvSurface
import com.quickshare.tv.ui.theme.TvSurfaceFocused
import com.quickshare.tv.ui.theme.TvSurfaceVariant

@Composable
internal fun PixelDownloadFolderDialog(
    currentConfig: DownloadFolderConfig,
    onSelectFolder: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val firstOptionFocus = remember { FocusRequester() }
    val customInputFocus = remember { FocusRequester() }
    val folderListScroll = rememberScrollState()
    val selectableFolders = remember(currentConfig) {
        QuickSharePrefs.getSelectableFolders(currentConfig)
    }
    var creatingCustomSubfolder by remember { mutableStateOf(false) }
    var customSubfolderInput by remember { mutableStateOf("") }
    var customInputError by remember { mutableStateOf<String?>(null) }

    BackHandler(
        onBack = {
            if (creatingCustomSubfolder) {
                creatingCustomSubfolder = false
                customInputError = null
            } else {
                onDismiss()
            }
        }
    )

    LaunchedEffect(creatingCustomSubfolder) {
        if (creatingCustomSubfolder) {
            runCatching { customInputFocus.requestFocus() }
        } else {
            runCatching { firstOptionFocus.requestFocus() }
        }
    }

    fun submitCustomSubfolder() {
        val resolved = QuickSharePrefs.buildCustomSubfolderRelativePath(customSubfolderInput)
        if (resolved == null) {
            customInputError = "Enter a subfolder name (for example: Quick Share, Movies, or APKs)"
        } else {
            customInputError = null
            onSelectFolder(resolved)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxWidth(0.74f)
                .clip(RoundedCornerShape(26.dp))
                .background(TvSurface)
                .border(1.5.dp, TvBorderFocused.copy(alpha = 0.70f), RoundedCornerShape(26.dp))
                .padding(horizontal = 26.dp, vertical = 22.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(PixelIconBadge),
                        contentAlignment = Alignment.Center
                    ) {
                        FolderIcon(tint = TvOnSurface, size = 21.dp)
                    }
                    Column {
                        Text(
                            text = if (creatingCustomSubfolder) "New /Downloads/ subfolder" else "Select download subfolder",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TvOnSurface
                        )
                        Text(
                            text = "Current: ${currentConfig.displayLabel} • Only subfolders inside /Downloads/ are accepted",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TvOnSurfaceMuted
                        )
                    }
                }

                if (creatingCustomSubfolder) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Type a subfolder name inside /Downloads/ (only /Downloads/ subfolders are accepted):",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TvOnSurfaceMuted
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(TvSurfaceVariant)
                                .border(1.5.dp, TvBorderFocused, RoundedCornerShape(14.dp))
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            if (customSubfolderInput.isEmpty()) {
                                Text(
                                    text = "e.g. Quick Share, Movies, or APKs",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TvOnSurfaceMuted.copy(alpha = 0.7f)
                                )
                            }
                            BasicTextField(
                                value = customSubfolderInput,
                                onValueChange = {
                                    customSubfolderInput = it
                                    customInputError = null
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = TvOnSurface),
                                cursorBrush = SolidColor(TvOnSurface),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { submitCustomSubfolder() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(customInputFocus)
                            )
                        }

                        val previewPath = QuickSharePrefs.buildCustomSubfolderRelativePath(customSubfolderInput)
                        Text(
                            text = customInputError
                                ?: if (previewPath != null) {
                                    "Saves to: ${QuickSharePrefs.formatRelativePathLabel(previewPath)}"
                                } else {
                                    "Saves to: /Downloads/<subfolder>/"
                                },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (customInputError != null) StatusError else PixelSectionLabel
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    creatingCustomSubfolder = false
                                    customInputError = null
                                },
                                shape = OutlinedButtonDefaults.shape(RoundedCornerShape(50)),
                                colors = darkOutlinedButtonColors(),
                                border = darkOutlinedButtonBorder()
                            ) {
                                Text("Back", style = MaterialTheme.typography.labelLarge)
                            }

                            Button(
                                onClick = { submitCustomSubfolder() },
                                shape = ButtonDefaults.shape(RoundedCornerShape(50)),
                                colors = ButtonDefaults.colors(
                                    containerColor = PixelButtonContainer,
                                    contentColor = PixelButtonContent,
                                    focusedContainerColor = PixelButtonFocused,
                                    focusedContentColor = PixelButtonContent
                                ),
                                border = ButtonDefaults.border(
                                    focusedBorder = Border(
                                        border = BorderStroke(1.5.dp, TvBorderFocused),
                                        shape = RoundedCornerShape(50)
                                    )
                                )
                            ) {
                                Text("Save subfolder", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 270.dp)
                            .verticalScroll(folderListScroll),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        selectableFolders.forEachIndexed { index, preset ->
                            val isSelected = currentConfig.relativePath.equals(
                                preset.relativePath,
                                ignoreCase = true
                            )
                            Surface(
                                onClick = { onSelectFolder(preset.relativePath) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (index == 0) Modifier.focusRequester(firstOptionFocus) else Modifier
                                    ),
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = if (isSelected) PixelPillActive else TvSurfaceVariant,
                                    focusedContainerColor = TvSurfaceFocused
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    border = Border(
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) TvBorderFocused.copy(alpha = 0.6f) else Color.Transparent
                                        ),
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                    focusedBorder = Border(
                                        border = BorderStroke(1.5.dp, TvBorderFocused),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = preset.displayLabel,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TvOnSurface
                                        )
                                        Text(
                                            text = preset.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TvOnSurfaceMuted
                                        )
                                    }
                                    if (isSelected) {
                                        Text(
                                            text = "Selected",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TvOnSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { creatingCustomSubfolder = true },
                            shape = OutlinedButtonDefaults.shape(RoundedCornerShape(50)),
                            colors = darkOutlinedButtonColors(),
                            border = darkOutlinedButtonBorder()
                        ) {
                            Text("New subfolder…", style = MaterialTheme.typography.labelLarge)
                        }

                        Button(
                            onClick = onDismiss,
                            shape = ButtonDefaults.shape(RoundedCornerShape(50)),
                            colors = ButtonDefaults.colors(
                                containerColor = PixelButtonContainer,
                                contentColor = PixelButtonContent,
                                focusedContainerColor = PixelButtonFocused,
                                focusedContentColor = PixelButtonContent
                            ),
                            border = ButtonDefaults.border(
                                focusedBorder = Border(
                                    border = BorderStroke(1.5.dp, TvBorderFocused),
                                    shape = RoundedCornerShape(50)
                                )
                            )
                        ) {
                            Text("Close", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PixelTransferFailedDialog(
    message: String,
    onDismiss: () -> Unit
) {
    val dismissFocus = remember { FocusRequester() }
    BackHandler(onBack = onDismiss)
    LaunchedEffect(Unit) {
        runCatching { dismissFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(0.70f)
                .clip(RoundedCornerShape(26.dp))
                .background(TvSurface)
                .border(1.5.dp, StatusErrorBorder, RoundedCornerShape(26.dp))
                .padding(horizontal = 26.dp, vertical = 22.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(PixelIconBadge),
                        contentAlignment = Alignment.Center
                    ) {
                        AlertExclamationIcon(tint = TvOnSurface, size = 22.dp)
                    }
                    Text(
                        text = "Transfer failed",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TvOnSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(TvSurfaceVariant)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TvOnSurface
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(dismissFocus),
                        shape = ButtonDefaults.shape(RoundedCornerShape(50)),
                        colors = ButtonDefaults.colors(
                            containerColor = PixelButtonContainer,
                            contentColor = PixelButtonContent,
                            focusedContainerColor = PixelButtonFocused,
                            focusedContentColor = PixelButtonContent
                        ),
                        border = ButtonDefaults.border(
                            focusedBorder = Border(
                                border = BorderStroke(1.5.dp, TvBorderFocused),
                                shape = RoundedCornerShape(50)
                            )
                        )
                    ) {
                        Text("Dismiss", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PixelWorkaroundDialog(
    onDismiss: () -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    BackHandler(onBack = onDismiss)
    LaunchedEffect(Unit) {
        runCatching { closeFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxWidth(0.75f)
                .clip(RoundedCornerShape(26.dp))
                .background(TvSurface)
                .border(1.5.dp, TvBorderFocused.copy(alpha = 0.70f), RoundedCornerShape(26.dp))
                .padding(horizontal = 26.dp, vertical = 22.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(PixelIconBadge),
                        contentAlignment = Alignment.Center
                    ) {
                        InfoCircleIcon(tint = TvOnSurface, size = 22.dp)
                    }
                    Text(
                        text = "Pixel Quick Share Workaround",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TvOnSurface
                    )
                }

                Text(
                    text = "If your Pixel and this TV aren't seeing each other,",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TvOnSurfaceMuted
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(TvSurfaceVariant)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "1. Go to the Quick Share screen on your Pixel",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TvOnSurface
                    )
                    Text(
                        text = "2. Using the notification shade quick toggles:",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TvOnSurface
                    )
                    Text(
                        text = "   • Toggle Hotspot once to turn off Wi-Fi, then again to turn on Hotspot",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TvOnSurface
                    )
                    Text(
                        text = "   • Toggle Bluetooth off and on to restart Quick Share",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TvOnSurface
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(closeFocus),
                        shape = ButtonDefaults.shape(RoundedCornerShape(50)),
                        colors = ButtonDefaults.colors(
                            containerColor = PixelButtonContainer,
                            contentColor = PixelButtonContent,
                            focusedContainerColor = PixelButtonFocused,
                            focusedContentColor = PixelButtonContent
                        ),
                        border = ButtonDefaults.border(
                            focusedBorder = Border(
                                border = BorderStroke(1.5.dp, TvBorderFocused),
                                shape = RoundedCornerShape(50)
                            )
                        )
                    ) {
                        Text("Got it", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
