package com.example.filemanageragent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

internal val AgentBlue = Color(0xFF175CD3)
internal val AgentBlueDark = Color(0xFF84ADFF)
internal val AgentPurple = Color(0xFF475467)
internal val AgentMint = Color(0xFF027A48)
internal val LightBackground = Color(0xFFF7F8FA)
internal val LightSurface = Color(0xFFFFFFFF)
internal val LightText = Color(0xFF101828)
internal val LightTextMuted = Color(0xFF667085)
internal val LightOutline = Color(0xFFD0D5DD)
internal val DarkBackground = Color(0xFF0F1115)
internal val DarkSurface = Color(0xFF181A1F)

private val isDarkTheme: Boolean
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.background.luminance() < .5f

/**
 * Backwards-compatible semantic colors backed by the active Material theme.
 *
 * Keeping these as composable getters lets existing screens opt into dark mode without carrying
 * a palette through every component. New UI should prefer [MaterialTheme.colorScheme] directly.
 */
object FileManagerColors {
    val Background: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background
    val Surface: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surface
    val SurfaceVariant: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceVariant
    val OnAccent: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onPrimary
    val TextPrimary: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onBackground
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface
    val TextBody: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val TextMuted: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val TextSubtle: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .82f)
    val SearchPlaceholder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val SearchBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
    val MenuIcon: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val MenuBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
    val OverviewTitle: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val ChartGrid: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .72f)
    val CleanupIconSoft: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer
    val NavigationDivider: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
    val NavigationInactive: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val TimelineLine: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
    val TimelineSummaryStart: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer
    val TimelineSummaryEnd: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondaryContainer
    val TimelineSummaryBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
    val InboxSuggestionEnd: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondaryContainer
    val InboxSuggestionBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
    val InboxSuggestionButtonBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary.copy(alpha = .55f)
    val InboxBatchStart: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val TrashSummaryEnd: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceVariant
    val TrashSummaryBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
    val TrashCountdownSoon: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.error
    val TrashCountdownLater: Color @Composable @ReadOnlyComposable get() = Amber
    val TrashRestoreBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary.copy(alpha = .35f)
    val TrashDeleteSoft: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.errorContainer
    val TrashDeleteBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.error.copy(alpha = .35f)
    val ProfileProgressTrack: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceVariant
    val ProfileGridLine: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .72f)
    val ProfileGreen: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiary
    val ProfileGreenSoft: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiaryContainer
    val ProfileAgentBanner: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer
    val ProfileAgentBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
    val CardBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
    val Divider: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .72f)
    val ResultDivider: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .72f)
    val ResultAction: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val ResultMenu: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val ResultPressed: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceVariant
    val ResultBlueSoft: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer
    val PdfRed: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.error
    val PdfRedSoft: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.errorContainer
    val RelevanceGreen: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiary
    val RelevanceGreenSoft: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiaryContainer
    val RelevanceNeutral: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val RelevanceNeutralSoft: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceVariant
    val BlueGlow: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer.copy(alpha = .45f)
    val BlueCard: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer.copy(alpha = .62f)
    val BlueSoft: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer
    val QuickBlueSoft: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer
    val PurpleSoft: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondaryContainer
    val MintSoft: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiaryContainer
    val AmberSoft: Color @Composable @ReadOnlyComposable get() = if (isDarkTheme) Color(0xFF493517) else Color(0xFFFFF1D5)
    val OrangeSoft: Color @Composable @ReadOnlyComposable get() = if (isDarkTheme) Color(0xFF562A18) else Color(0xFFFFE0D1)
    val CyanSoft: Color @Composable @ReadOnlyComposable get() = if (isDarkTheme) Color(0xFF173B43) else Color(0xFFD5F4F7)
    val PinkSoft: Color @Composable @ReadOnlyComposable get() = if (isDarkTheme) Color(0xFF4D2035) else Color(0xFFFCE2EE)
    val RedSoft: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.errorContainer
    val Blue: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val Purple: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondary
    val Mint: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiary
    val Amber: Color @Composable @ReadOnlyComposable get() = if (isDarkTheme) Color(0xFFFFC46B) else Color(0xFF925600)
    val Orange: Color @Composable @ReadOnlyComposable get() = if (isDarkTheme) Color(0xFFFFB68E) else Color(0xFFAD4200)
    val Cyan: Color @Composable @ReadOnlyComposable get() = if (isDarkTheme) Color(0xFF5AD6E6) else Color(0xFF00788C)
    val Pink: Color @Composable @ReadOnlyComposable get() = if (isDarkTheme) Color(0xFFFFAFD0) else Color(0xFFA91658)
    val Red: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.error
    val Slate: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
}
