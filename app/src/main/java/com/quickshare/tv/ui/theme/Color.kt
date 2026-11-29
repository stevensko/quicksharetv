package com.quickshare.tv.ui.theme

import androidx.compose.ui.graphics.Color

// Pure AMOLED black canvas + neutral Pixel dark surfaces (no blue, no red, no yellow)
val TvBackground = Color(0xFF000000)
val TvSurface = Color(0xFF1A1B1A)
val TvSurfaceVariant = Color(0xFF232523)
val TvSurfaceFocused = Color(0xFF343834)

// Balanced neutral buttons, avatars, and toggles (brighter Start/Scan, calmer Stop, no glare-white)
val PixelAvatarBg = Color(0xFF565B56)
val PixelAvatarIcon = Color(0xFFEBEFEB)
val PixelPillActive = Color(0xFF2E322E)
val PixelIconBadge = Color(0xFF363936)
val PixelSectionLabel = Color(0xFF9AA09A)

val PixelButtonContainer = Color(0xFF8C948C)
val PixelStopButtonContainer = Color(0xFF545A54)
val PixelStopButtonContent = Color(0xFFF0F4F0)
val PixelButtonFocused = Color(0xFFA8B0A8)
val PixelButtonContent = Color(0xFF111311)
val PixelButtonSecondary = Color(0xFF393D39)
val PixelButtonSecondaryContent = Color(0xFFF0F4F0)

val PixelToggleOnTrack = Color(0xFF9EA49E)
val PixelToggleOnThumb = Color(0xFF141614)
val PixelToggleOffTrack = Color(0xFF323532)
val PixelToggleOffThumb = Color(0xFF949A94)

val TvPrimary = Color(0xFFB4BAB4)
val TvOnPrimary = Color(0xFF111311)
val TvPrimaryContainer = Color(0xFF2B2D2B)
val TvOnPrimaryContainer = Color(0xFFEBEFEB)

val TvSecondary = Color(0xFFB8BEB8)
val TvOnSecondary = Color(0xFF141614)

val TvOnSurface = Color(0xFFEAEFEA)
val TvOnSurfaceMuted = Color(0xFF9A9F9A)
val TvBorderSubtle = Color(0xFF2C302C)
val TvBorderFocused = Color(0xFFC2C8C2)

// Pure neutral monochrome status palette (no blue, red, or yellow anywhere in UI)
val StatusSuccess = Color(0xFFB8BEB8)
val StatusSuccessContainer = PixelPillActive
val StatusWarning = Color(0xFFC2C7C2)
val StatusWarningContainer = PixelPillActive
val StatusError = Color(0xFFEAEFEA)
val StatusErrorContainer = TvSurfaceVariant
val StatusErrorBorder = Color(0xFFC8CEC8)
