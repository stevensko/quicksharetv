package com.quickshare.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.OutlinedButtonDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.quickshare.tv.protocol.BleReceiverStatus
import com.quickshare.tv.protocol.BleStatus
import com.quickshare.tv.protocol.DiscoveredDevice
import com.quickshare.tv.protocol.SendState
import com.quickshare.tv.ui.components.DeviceStatusToggles
import com.quickshare.tv.ui.components.DeviceTypeIcon
import com.quickshare.tv.ui.components.PixelCard
import com.quickshare.tv.ui.components.PixelSectionHeading
import com.quickshare.tv.ui.components.PlayTriangleIcon
import com.quickshare.tv.ui.components.QuickShareGrayscaleBadge
import com.quickshare.tv.ui.components.ScanWavesIcon
import com.quickshare.tv.ui.components.StopSquareIcon
import com.quickshare.tv.ui.components.TvDeviceIcon
import com.quickshare.tv.ui.components.darkOutlinedButtonBorder
import com.quickshare.tv.ui.components.darkOutlinedButtonColors
import com.quickshare.tv.ui.theme.PixelAvatarBg
import com.quickshare.tv.ui.theme.PixelAvatarIcon
import com.quickshare.tv.ui.theme.PixelButtonContainer
import com.quickshare.tv.ui.theme.PixelButtonContent
import com.quickshare.tv.ui.theme.PixelButtonFocused
import com.quickshare.tv.ui.theme.PixelIconBadge
import com.quickshare.tv.ui.theme.PixelSectionLabel
import com.quickshare.tv.ui.theme.PixelStopButtonContainer
import com.quickshare.tv.ui.theme.PixelStopButtonContent
import com.quickshare.tv.ui.theme.StatusSuccess
import com.quickshare.tv.ui.theme.TvBorderFocused
import com.quickshare.tv.ui.theme.TvOnSurface
import com.quickshare.tv.ui.theme.TvOnSurfaceMuted
import com.quickshare.tv.ui.theme.TvSurfaceFocused

@Composable
internal fun SendTabContent(
    ownDeviceName: String,
    isReceiving: Boolean,
    bleReceiverStatus: BleReceiverStatus,
    bleStatus: BleStatus,
    isScanning: Boolean,
    discoveredDevices: List<DiscoveredDevice>,
    sendState: SendState,
    receiveTabFocus: FocusRequester,
    sendTabFocus: FocusRequester,
    onToggleScan: () -> Unit,
    onResetDiscoveredDevices: () -> Unit,
    onSelectDevice: (DiscoveredDevice) -> Unit,
    onCancelSend: () -> Unit,
    onDismissSendStatus: () -> Unit
) {
    val sendScroll = rememberScrollState()
    val isBleActive =
        (isReceiving && bleReceiverStatus is BleReceiverStatus.Advertising) ||
            bleStatus is BleStatus.Advertising

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(sendScroll)
            .padding(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Top row: Balanced Nearby discovery (left) + You'll appear as (right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Top-left: Nearby discovery with Scan/Stop + Reset
            Column(
                modifier = Modifier
                    .weight(1.10f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PixelSectionHeading("Nearby discovery")

                PixelCard(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 124.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(PixelIconBadge),
                                contentAlignment = Alignment.Center
                            ) {
                                ScanWavesIcon(
                                    tint = if (isScanning) StatusSuccess else TvOnSurface,
                                    size = 25.dp
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (isScanning) "Scanning nearby…" else "Scan for devices",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TvOnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitleText = when {
                                    bleStatus is BleStatus.Error -> "Bluetooth LE error: ${bleStatus.message}"
                                    bleStatus is BleStatus.Incompatible -> "Bluetooth LE wake unsupported on this TV"
                                    isScanning -> "${discoveredDevices.size} found • select a device below to send"
                                    else -> "Find phones, tablets, and computers"
                                }
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TvOnSurfaceMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onResetDiscoveredDevices,
                                modifier = Modifier.focusProperties { left = receiveTabFocus },
                                shape = OutlinedButtonDefaults.shape(RoundedCornerShape(50)),
                                colors = darkOutlinedButtonColors(),
                                border = darkOutlinedButtonBorder()
                            ) {
                                Text("Reset", style = MaterialTheme.typography.labelLarge)
                            }

                            Button(
                                onClick = onToggleScan,
                                modifier = Modifier.focusProperties {
                                    right = sendTabFocus
                                },
                                shape = ButtonDefaults.shape(RoundedCornerShape(50)),
                                colors = ButtonDefaults.colors(
                                    containerColor = if (isScanning) {
                                        PixelStopButtonContainer
                                    } else {
                                        PixelButtonContainer
                                    },
                                    contentColor = if (isScanning) {
                                        PixelStopButtonContent
                                    } else {
                                        PixelButtonContent
                                    },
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isScanning) {
                                        StopSquareIcon(tint = LocalContentColor.current, size = 15.dp)
                                    } else {
                                        PlayTriangleIcon(tint = LocalContentColor.current, size = 17.dp)
                                    }
                                    Text(
                                        text = if (isScanning) "Stop" else "Scan",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Top-right: Balanced You'll appear as with inline status mini-toggles
            Column(
                modifier = Modifier
                    .weight(0.90f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PixelSectionHeading("You’ll appear as")

                PixelCard(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 124.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(PixelAvatarBg),
                            contentAlignment = Alignment.Center
                        ) {
                            TvDeviceIcon(tint = PixelAvatarIcon, size = 26.dp)
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = ownDeviceName,
                                style = MaterialTheme.typography.titleLarge,
                                color = TvOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            DeviceStatusToggles(
                                broadcasting = isReceiving,
                                wifiReady = isReceiving || isScanning,
                                bleReady = isBleActive
                            )
                        }
                    }
                }
            }
        }

        if (sendState !is SendState.Idle) {
            PixelActiveSendCard(
                sendState = sendState,
                receiveTabFocus = receiveTabFocus,
                sendTabFocus = sendTabFocus,
                onCancel = onCancelSend,
                onDismiss = onDismissSendStatus
            )
        }

        // Bottom: Send to nearby devices — balanced 1-row-deep card that grows naturally & scrolls down
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PixelSectionHeading("Send to nearby devices")
                if (discoveredDevices.isNotEmpty()) {
                    Text(
                        text = "${discoveredDevices.size} available",
                        style = MaterialTheme.typography.labelMedium,
                        color = PixelSectionLabel,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                }
            }

            PixelCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 140.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp)
            ) {
                if (discoveredDevices.isEmpty()) {
                    // Balanced empty state with grayscale app icon (no border)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 108.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QuickShareGrayscaleBadge(
                            badgeSize = 56.dp,
                            iconSize = 33.dp,
                            iconTint = if (isScanning) Color(0xFFD2D7D2) else Color(0xFF9EA49E),
                            badgeBg = Color(0xFF242724)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = if (isScanning) {
                                    "Looking for nearby devices…"
                                } else {
                                    "No devices discovered yet"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = TvOnSurfaceMuted
                            )
                            Text(
                                text = "Select Scan above to discover nearby Quick Share receivers",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PixelSectionLabel
                            )
                        }
                    }
                } else {
                    // Pack 7 round-icon device tiles per row so each row fits as many devices as possible
                    val columns = 7
                    val rows = discoveredDevices.chunked(columns)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rows.forEach { rowDevices ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowDevices.forEachIndexed { colIndex, device ->
                                    val isLeftEdge = colIndex == 0
                                    val isRightEdge = colIndex == rowDevices.lastIndex
                                    PixelDeviceAvatarTile(
                                        device = device,
                                        modifier = Modifier
                                            .weight(1f)
                                            .focusProperties {
                                                if (isLeftEdge) left = receiveTabFocus
                                                if (isRightEdge) right = sendTabFocus
                                            },
                                        onClick = { onSelectDevice(device) }
                                    )
                                }
                                // Keep partial trailing rows aligned left with identical column width
                                repeat(columns - rowDevices.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PixelDeviceAvatarTile(
    device: DiscoveredDevice,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = TvSurfaceFocused
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(1.5.dp, TvBorderFocused),
                shape = RoundedCornerShape(18.dp)
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(PixelAvatarBg),
                contentAlignment = Alignment.Center
            ) {
                DeviceTypeIcon(
                    deviceType = device.deviceType,
                    tint = PixelAvatarIcon,
                    size = 28.dp
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = device.deviceName,
                    style = MaterialTheme.typography.labelLarge,
                    color = TvOnSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = device.deviceType.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = TvOnSurfaceMuted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
