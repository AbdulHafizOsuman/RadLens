package com.example.ui.theme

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

@Immutable
data class DiagnosticColors(
    val routine: Color,
    val routineContainer: Color,
    val followUp: Color,
    val followUpContainer: Color,
    val urgent: Color,
    val urgentContainer: Color,
    val emergent: Color,
    val emergentContainer: Color,
    val viewerBackground: Color
)

private val DarkDiagnosticColors = DiagnosticColors(
    routine = TriageRoutine,
    routineContainer = TriageRoutineContainerDark,
    followUp = TriageFollowUp,
    followUpContainer = TriageFollowUpContainerDark,
    urgent = TriageUrgent,
    urgentContainer = TriageUrgentContainerDark,
    emergent = TriageEmergent,
    emergentContainer = TriageEmergentContainerDark,
    viewerBackground = Color(0xFF03060B)
)

private val LightDiagnosticColors = DiagnosticColors(
    routine = Color(0xFF047857),
    routineContainer = TriageRoutineContainerLight,
    followUp = Color(0xFF0369A1),
    followUpContainer = TriageFollowUpContainerLight,
    urgent = Color(0xFFB45309),
    urgentContainer = TriageUrgentContainerLight,
    emergent = Color(0xFFB91C1C),
    emergentContainer = TriageEmergentContainerLight,
    viewerBackground = Color(0xFF05080F)
)

val LocalDiagnosticColors = staticCompositionLocalOf { DarkDiagnosticColors }

private val DarkColorScheme = darkColorScheme(
    primary = DiagnosticCyan,
    onPrimary = OnDiagnosticCyan,
    primaryContainer = DiagnosticCyanContainer,
    onPrimaryContainer = OnDiagnosticCyanContainer,
    secondary = TealSecondary,
    onSecondary = Color(0xFF042623),
    secondaryContainer = TealContainer,
    onSecondaryContainer = OnTealContainer,
    tertiary = IndigoTertiary,
    onTertiary = Color(0xFF161A3E),
    tertiaryContainer = IndigoContainer,
    onTertiaryContainer = OnIndigoContainer,
    background = ObsidianCanvas,
    onBackground = TextPrimaryDark,
    surface = SlateSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = Color(0xFF060A11),
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceHigh,
    surfaceContainerHigh = SlateSurfaceHighest,
    surfaceContainerHighest = Color(0xFF263651),
    outline = SlateBorder,
    outlineVariant = SlateBorderSubtle,
    error = TriageEmergent,
    onError = Color.White,
    errorContainer = TriageEmergentContainerDark,
    onErrorContainer = Color(0xFFFCA5A5)
)

private val LightColorScheme = lightColorScheme(
    primary = DiagnosticCyanLight,
    onPrimary = Color.White,
    primaryContainer = DiagnosticCyanLightContainer,
    onPrimaryContainer = OnDiagnosticCyanLightContainer,
    secondary = Color(0xFF0F766E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF115E59),
    tertiary = Color(0xFF4338CA),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE0E7FF),
    onTertiaryContainer = Color(0xFF312E81),
    background = ClinicalCanvasLight,
    onBackground = TextPrimaryLight,
    surface = ClinicalSurfaceLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = ClinicalSurfaceHighLight,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = ClinicalSurfaceLight,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = ClinicalSurfaceHighLight,
    surfaceContainerHigh = ClinicalSurfaceHighestLight,
    surfaceContainerHighest = Color(0xFFD5DFEA),
    outline = ClinicalBorderLight,
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = TriageEmergentContainerLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

val RadLensShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RadLensTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val diagnosticColors = if (darkTheme) DarkDiagnosticColors else LightDiagnosticColors

    CompositionLocalProvider(LocalDiagnosticColors provides diagnosticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RadLensTypography,
            shapes = RadLensShapes,
            content = content
        )
    }
}
