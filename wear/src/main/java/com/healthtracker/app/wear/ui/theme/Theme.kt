// wear/src/main/java/com/healthtracker/app/wear/ui/theme/Theme.kt
package com.healthtracker.app.wear.ui.theme

import androidx.compose.runtime.Composable
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Colors
import androidx.compose.ui.graphics.Color

// Renkler
val Primary = Color(0xFF6200EE)
val PrimaryVariant = Color(0xFF3700B3)
val Secondary = Color(0xFF03DAC6)
val SecondaryVariant = Color(0xFF018786)
val Error = Color(0xFFCF6679)
val OnPrimary = Color.White
val OnSecondary = Color.Black
val OnError = Color.Black
val Surface = Color(0xFF121212)
val OnSurface = Color.White
val OnBackground = Color.White

// Health veri renkleri
val HeartRateColor = Color(0xFFFF6B6B)
val SpO2Color = Color(0xFF4ECDC4)
val TemperatureColor = Color(0xFFFFD93D)
val SuccessColor = Color(0xFF4CAF50)
val WarningColor = Color(0xFFFFC107)
val DangerColor = Color(0xFFF44336)

private val WearColorPalette = Colors(
    primary = Primary,
    primaryVariant = PrimaryVariant,
    secondary = Secondary,
    secondaryVariant = SecondaryVariant,
    error = Error,
    onPrimary = OnPrimary,
    onSecondary = OnSecondary,
    onError = OnError,
    surface = Surface,
    onSurface = OnSurface,
    onSurfaceVariant = OnSurface.copy(alpha = 0.7f),
    background = Color.Black,
    onBackground = OnBackground
)

@Composable
fun HealthTrackerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colors = WearColorPalette,
        content = content
    )
}
