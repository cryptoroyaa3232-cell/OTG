package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors =
  lightColorScheme(
    primary = PhosphorGreenLight,
    onPrimary = PhosphorOnPrimaryLight,
    primaryContainer = PhosphorContainerLight,
    onPrimaryContainer = PhosphorOnContainerLight,
    secondary = CharcoalSecondaryLight,
    onSecondary = CharcoalOnSecondaryLight,
    secondaryContainer = CharcoalContainerLight,
    onSecondaryContainer = CharcoalOnContainerLight,
    tertiary = TelemetryCyanLight,
    onTertiary = TelemetryOnCyanLight,
    tertiaryContainer = TelemetryContainerLight,
    onTertiaryContainer = TelemetryOnContainerLight,
    background = PaperCanvasLight,
    onBackground = InkPrimaryLight,
    surface = BentoWhiteLight,
    onSurface = InkPrimaryLight,
    surfaceVariant = BentoWellLight,
    onSurfaceVariant = InkSecondaryLight,
    outline = HairlineLight,
    outlineVariant = HairlineSubtleLight,
    error = StatusErrorLight,
    onError = Color.White,
    errorContainer = StatusErrorBgLight,
    onErrorContainer = StatusErrorLight,
  )

private val DarkColors =
  darkColorScheme(
    primary = PhosphorGreenDark,
    onPrimary = PhosphorOnPrimaryDark,
    primaryContainer = PhosphorContainerDark,
    onPrimaryContainer = PhosphorOnContainerDark,
    secondary = TitaniumSecondaryDark,
    onSecondary = TitaniumOnSecondaryDark,
    secondaryContainer = TitaniumContainerDark,
    onSecondaryContainer = TitaniumOnContainerDark,
    tertiary = TelemetryCyanDark,
    onTertiary = TelemetryOnCyanDark,
    tertiaryContainer = TelemetryContainerDark,
    onTertiaryContainer = TelemetryOnContainerDark,
    background = OledCharcoalDark,
    onBackground = InkPrimaryDark,
    surface = BentoCharcoalDark,
    onSurface = InkPrimaryDark,
    surfaceVariant = BentoElevatedDark,
    onSurfaceVariant = InkSecondaryDark,
    outline = HairlineDark,
    outlineVariant = HairlineSubtleDark,
    error = StatusErrorDark,
    onError = Color(0xFF2B0808),
    errorContainer = StatusErrorBgDark,
    onErrorContainer = StatusErrorDark,
  )

@Immutable
data class SemanticStatusColors(
  val ready: Color,
  val readyContainer: Color,
  val warning: Color,
  val warningContainer: Color,
  val error: Color,
  val errorContainer: Color,
  val info: Color,
  val infoContainer: Color,
  val dockSurface: Color,
  val dockBorder: Color,
  val glassSurface: Color,
  val glassElevated: Color,
  val glassSpecular: Color,
  val phosphorGlow: Color,
  val dotMatrix: Color,
  val isDark: Boolean,
)

private val LightStatusColors =
  SemanticStatusColors(
    ready = StatusReadyLight,
    readyContainer = StatusReadyBgLight,
    warning = StatusWarningLight,
    warningContainer = StatusWarningBgLight,
    error = StatusErrorLight,
    errorContainer = StatusErrorBgLight,
    info = StatusInfoLight,
    infoContainer = StatusInfoBgLight,
    dockSurface = Color(0xD8FFFFFF),
    dockBorder = Color(0xCCFFFFFF),
    glassSurface = Color(0xCCFFFFFF),
    glassElevated = Color(0xE6FFFFFF),
    glassSpecular = Color(0xE6FFFFFF),
    phosphorGlow = Color(0x2E0B9E55),
    dotMatrix = Color(0x18102018),
    isDark = false,
  )

private val DarkStatusColors =
  SemanticStatusColors(
    ready = StatusReadyDark,
    readyContainer = StatusReadyBgDark,
    warning = StatusWarningDark,
    warningContainer = StatusWarningBgDark,
    error = StatusErrorDark,
    errorContainer = StatusErrorBgDark,
    info = StatusInfoDark,
    infoContainer = StatusInfoBgDark,
    dockSurface = Color(0xD4121815),
    dockBorder = Color(0x3D4ADE80),
    glassSurface = Color(0xBD111614),
    glassElevated = Color(0xCC18201C),
    glassSpecular = Color(0x2EFFFFFF),
    phosphorGlow = Color(0x3D22C55E),
    dotMatrix = Color(0x2434D399),
    isDark = true,
  )

val LocalStatusColors = staticCompositionLocalOf { DarkStatusColors }

val AppShapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun OtgPrintTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColors else LightColors
  val statusColors = if (darkTheme) DarkStatusColors else LightStatusColors

  CompositionLocalProvider(LocalStatusColors provides statusColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = AppTypography,
      shapes = AppShapes,
      content = content,
    )
  }
}
