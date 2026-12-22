package com.quickshare.tv.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButtonDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.quickshare.tv.R
import com.quickshare.tv.ui.theme.PixelButtonContent
import com.quickshare.tv.ui.theme.PixelButtonFocused
import com.quickshare.tv.ui.theme.PixelIconBadge
import com.quickshare.tv.ui.theme.PixelPillActive
import com.quickshare.tv.ui.theme.PixelSectionLabel
import com.quickshare.tv.ui.theme.PixelToggleOffThumb
import com.quickshare.tv.ui.theme.PixelToggleOffTrack
import com.quickshare.tv.ui.theme.PixelToggleOnThumb
import com.quickshare.tv.ui.theme.PixelToggleOnTrack
import com.quickshare.tv.ui.theme.TvBorderFocused
import com.quickshare.tv.ui.theme.TvBorderSubtle
import com.quickshare.tv.ui.theme.TvOnSurface
import com.quickshare.tv.ui.theme.TvOnSurfaceMuted
import com.quickshare.tv.ui.theme.TvSurface
import com.quickshare.tv.ui.theme.TvSurfaceFocused
import com.quickshare.tv.ui.theme.TvSurfaceVariant

internal enum class QuickShareTab {
    RECEIVE,
    SEND
}

@Composable
internal fun PixelHeaderBar(
    selectedTab: QuickShareTab,
    receiveTabFocus: FocusRequester,
    sendTabFocus: FocusRequester,
    onSelectTab: (QuickShareTab) -> Unit
) {
    Box(
        modifier = Modifier.fillMaxWidth()
    ) {
        // Left: Grayscale app icon + title (no border)
        Row(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            QuickShareGrayscaleBadge(
                badgeSize = 36.dp,
                iconSize = 22.dp
            )
            Text(
                text = "Quick Share",
                style = MaterialTheme.typography.headlineLarge,
                color = TvOnSurface
            )
        }

        // Center: Selected tab has gray pill around symbol only + word outside below; unselected is symbol only on black
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.Top
        ) {
            PixelTopNavTabItem(
                label = "Receive",
                selected = selectedTab == QuickShareTab.RECEIVE,
                modifier = Modifier
                    .focusRequester(receiveTabFocus)
                    .focusProperties { right = sendTabFocus },
                onClick = { onSelectTab(QuickShareTab.RECEIVE) },
                icon = { tint, iconSize -> ReceiveTabIcon(tint = tint, size = iconSize) }
            )

            PixelTopNavTabItem(
                label = "Send",
                selected = selectedTab == QuickShareTab.SEND,
                modifier = Modifier
                    .focusRequester(sendTabFocus)
                    .focusProperties { left = receiveTabFocus },
                onClick = { onSelectTab(QuickShareTab.SEND) },
                icon = { tint, iconSize -> SendTabIcon(tint = tint, size = iconSize) }
            )
        }
    }
}

@Composable
private fun PixelTopNavTabItem(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    icon: @Composable (tint: Color, size: Dp) -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = TvSurfaceFocused
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border(
                border = BorderStroke(1.5.dp, TvBorderFocused),
                shape = RoundedCornerShape(18.dp)
            )
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) PixelPillActive else Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                icon(
                    if (selected) TvOnSurface else TvOnSurfaceMuted,
                    if (selected) 22.dp else 24.dp
                )
            }
            if (selected) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = TvOnSurface
                )
            }
        }
    }
}

@Composable
internal fun QuickShareGrayscaleBadge(
    badgeSize: Dp,
    iconSize: Dp,
    iconTint: Color = Color(0xFFC2C7C2),
    badgeBg: Color = Color(0xFF262926)
) {
    Box(
        modifier = Modifier
            .size(badgeSize)
            .clip(CircleShape)
            .background(badgeBg),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_notification_quick_share),
            contentDescription = "Quick Share",
            colorFilter = ColorFilter.tint(iconTint),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
internal fun DeviceStatusToggles(
    broadcasting: Boolean,
    wifiReady: Boolean,
    bleReady: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "Broadcasting",
                style = MaterialTheme.typography.labelMedium,
                color = if (broadcasting) TvOnSurface else TvOnSurfaceMuted,
                maxLines = 1
            )
            MiniStatusToggle(checked = broadcasting)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "Wi-Fi",
                style = MaterialTheme.typography.labelMedium,
                color = if (wifiReady) TvOnSurface else TvOnSurfaceMuted,
                maxLines = 1
            )
            MiniStatusToggle(checked = wifiReady)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BluetoothSymbolIcon(
                tint = if (bleReady) TvOnSurface else TvOnSurfaceMuted,
                size = 13.dp
            )
            Text(
                text = "LE",
                style = MaterialTheme.typography.labelMedium,
                color = if (bleReady) TvOnSurface else TvOnSurfaceMuted,
                maxLines = 1
            )
            MiniStatusToggle(checked = bleReady)
        }
    }
}

@Composable
private fun MiniStatusToggle(checked: Boolean) {
    Box(
        modifier = Modifier
            .width(24.dp)
            .height(13.dp)
            .clip(RoundedCornerShape(50))
            .background(if (checked) PixelToggleOnTrack else PixelToggleOffTrack)
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(if (checked) PixelToggleOnThumb else PixelToggleOffThumb)
        )
    }
}

@Composable
internal fun PixelCollapsibleCard(
    title: String,
    badgeText: String?,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    headerAction: (@Composable () -> Unit)? = null,
    onToggle: () -> Unit,
    bodyPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable () -> Unit
) {
    val cardShape = RoundedCornerShape(24.dp)
    // Concentric inner pill (24dp - 6dp = 18dp) with 48dp min height keeps both the visual
    // focus stroke and Compose's minimum interactive bounds strictly inside the card corners.
    val headerShape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(TvSurface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onToggle,
                modifier = headerModifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                glow = ClickableSurfaceDefaults.glow(),
                shape = ClickableSurfaceDefaults.shape(headerShape),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.Transparent,
                    focusedContainerColor = TvSurfaceFocused
                ),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(
                        border = BorderStroke(1.5.dp, TvBorderFocused),
                        shape = headerShape
                    )
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TvOnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!badgeText.isNullOrBlank()) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelMedium,
                                color = PixelSectionLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    ChevronIcon(expanded = expanded, tint = TvOnSurfaceMuted, size = 16.dp)
                }
            }

            if (headerAction != null) {
                Box(modifier = Modifier.padding(end = 6.dp)) {
                    headerAction()
                }
            }
        }

        if (expanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .height(1.dp)
                    .background(TvBorderSubtle)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bodyPadding)
            ) {
                content()
            }
        }
    }
}

@Composable
internal fun PixelSettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvSurfaceVariant,
            focusedContainerColor = TvSurfaceFocused
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(1.5.dp, TvBorderFocused),
                shape = RoundedCornerShape(16.dp)
            )
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TvOnSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TvOnSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            PixelSwitchPill(checked = checked)
        }
    }
}

@Composable
internal fun PixelSettingActionRow(
    title: String,
    subtitle: String?,
    actionLabel: String,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvSurfaceVariant,
            focusedContainerColor = TvSurfaceFocused
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(1.5.dp, TvBorderFocused),
                shape = RoundedCornerShape(16.dp)
            )
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                leadingIcon()
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TvOnSurface
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TvOnSurfaceMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(PixelPillActive)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = TvOnSurface
                )
            }
        }
    }
}

@Composable
internal fun darkOutlinedButtonColors() = OutlinedButtonDefaults.colors(
    containerColor = Color.Transparent,
    contentColor = TvOnSurface,
    focusedContainerColor = PixelButtonFocused,
    focusedContentColor = PixelButtonContent
)

@Composable
internal fun darkOutlinedButtonBorder() = OutlinedButtonDefaults.border(
    border = Border(
        border = BorderStroke(1.dp, Color(0xFF4A4E4A)),
        shape = RoundedCornerShape(50)
    ),
    focusedBorder = Border(
        border = BorderStroke(1.5.dp, TvBorderFocused),
        shape = RoundedCornerShape(50)
    )
)

@Composable
internal fun PixelSwitchPill(checked: Boolean) {
    Box(
        modifier = Modifier
            .width(48.dp)
            .height(26.dp)
            .clip(RoundedCornerShape(50))
            .background(if (checked) PixelToggleOnTrack else PixelToggleOffTrack)
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (checked) PixelToggleOnThumb else PixelToggleOffThumb)
        )
    }
}

@Composable
internal fun PixelSectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = PixelSectionLabel,
        modifier = Modifier.padding(start = 6.dp)
    )
}

@Composable
internal fun PixelCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(TvSurface)
            .padding(contentPadding)
    ) {
        content()
    }
}

@Composable
internal fun PixelProgressBar(
    fraction: Float,
    barColor: Color
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(50))
            .background(PixelIconBadge)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(50))
                .background(barColor)
        )
    }
}
