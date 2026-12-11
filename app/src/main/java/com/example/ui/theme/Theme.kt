package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class LedgerTableColors(
    val tableHeaderBackground: Color,
    val zebraRowBackground: Color,
    val unreadRowBackground: Color,
    val inboxBadgeBackground: Color,
    val inboxBadgeForeground: Color,
    val sentBadgeBackground: Color,
    val sentBadgeForeground: Color,
    val draftBadgeBackground: Color,
    val draftBadgeForeground: Color,
    val liveDotColor: Color
)

private val LightLedgerColors = LedgerTableColors(
    tableHeaderBackground = TableHeaderLight,
    zebraRowBackground = ZebraRowLight,
    unreadRowBackground = UnreadRowLight,
    inboxBadgeBackground = InboxBadgeBgLight,
    inboxBadgeForeground = InboxBadgeFgLight,
    sentBadgeBackground = SentBadgeBgLight,
    sentBadgeForeground = SentBadgeFgLight,
    draftBadgeBackground = DraftBadgeBgLight,
    draftBadgeForeground = DraftBadgeFgLight,
    liveDotColor = EmeraldTertiary
)

private val DarkLedgerColors = LedgerTableColors(
    tableHeaderBackground = TableHeaderDark,
    zebraRowBackground = ZebraRowDark,
    unreadRowBackground = UnreadRowDark,
    inboxBadgeBackground = InboxBadgeBgDark,
    inboxBadgeForeground = InboxBadgeFgDark,
    sentBadgeBackground = SentBadgeBgDark,
    sentBadgeForeground = SentBadgeFgDark,
    draftBadgeBackground = DraftBadgeBgDark,
    draftBadgeForeground = DraftBadgeFgDark,
    liveDotColor = EmeraldTertiaryDark
)

val LocalLedgerColors = staticCompositionLocalOf { LightLedgerColors }

private val DarkColorScheme = darkColorScheme(
    primary = CobaltPrimaryDark,
    onPrimary = CobaltOnPrimaryDark,
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = OnCobaltContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = SlateOnSecondaryDark,
    secondaryContainer = SlateSecondaryContainerDark,
    onSecondaryContainer = OnSlateSecondaryContainerDark,
    tertiary = EmeraldTertiaryDark,
    onTertiary = EmeraldOnTertiaryDark,
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = OnEmeraldContainerDark,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = ErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)

private val LightColorScheme = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = CobaltOnPrimary,
    primaryContainer = CobaltContainer,
    onPrimaryContainer = OnCobaltContainer,
    secondary = SlateSecondary,
    onSecondary = SlateOnSecondary,
    secondaryContainer = SlateSecondaryContainer,
    onSecondaryContainer = OnSlateSecondaryContainer,
    tertiary = EmeraldTertiary,
    onTertiary = EmeraldOnTertiary,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = OnEmeraldContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = ErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

@Composable
fun SmsTableTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val ledgerColors = if (darkTheme) DarkLedgerColors else LightLedgerColors

    CompositionLocalProvider(LocalLedgerColors provides ledgerColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content
        )
    }
}
