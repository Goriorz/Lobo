package com.music.spotui.ui.theme

import android.app.Activity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import com.music.spotui.data.preferences.Look
import com.music.spotui.data.preferences.LookPref
import com.music.spotui.ui.playful.Playful
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * Spotify's dark palette, so the Material components that read the scheme (switches,
 * sliders, dialogs, spinners, text fields, menus) look like the official app: accent
 * green on black, #121212 background, #1F1F1F/#282828 raised surfaces, #B3B3B3
 * secondary text, and no tonal tint on elevated surfaces.
 */
private fun spotifyColorScheme(accent: Color) = darkColorScheme(
    primary = accent,
    onPrimary = Color.Black,
    primaryContainer = accent,
    onPrimaryContainer = Color.Black,
    secondary = Color.White,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF2A2A2A),
    onSecondaryContainer = Color.White,
    tertiary = accent,
    onTertiary = Color.Black,
    background = AppBackground,
    onBackground = Color.White,
    surface = AppBackground,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF2A2A2A),
    onSurfaceVariant = Color(0xFFB3B3B3),
    surfaceTint = Color.Transparent,
    surfaceDim = AppBackground,
    surfaceBright = Color(0xFF2A2A2A),
    surfaceContainerLowest = AppBackground,
    surfaceContainerLow = Color(0xFF181818),
    surfaceContainer = Color(0xFF1F1F1F),
    surfaceContainerHigh = Color(0xFF282828),
    surfaceContainerHighest = Color(0xFF3E3E3E),
    inverseSurface = Color.White,
    inverseOnSurface = Color.Black,
    inversePrimary = accent,
    outline = Color(0xFF727272),
    outlineVariant = Color(0xFF3E3E3E),
    error = Color(0xFFF3727F),
    onError = Color.Black,
    scrim = Color.Black,
)

private fun playfulColorScheme() = lightColorScheme(
    primary = Playful.Coral,
    onPrimary = Color.White,
    primaryContainer = Playful.Lime,
    onPrimaryContainer = Playful.Ink,
    secondary = Playful.SunYellow,
    onSecondary = Playful.Ink,
    secondaryContainer = Playful.SunYellow,
    onSecondaryContainer = Playful.Ink,
    tertiary = Playful.Sky,
    onTertiary = Playful.Ink,
    background = Playful.Cream,
    onBackground = Playful.Ink,
    surface = Playful.Card,
    onSurface = Playful.Ink,
    surfaceVariant = Color(0xFFFFF1D6),
    onSurfaceVariant = Playful.MutedInk,
    surfaceTint = Color.Transparent,
    surfaceDim = Color(0xFFF6EBD5),
    surfaceBright = Playful.Card,
    surfaceContainerLowest = Playful.Card,
    surfaceContainerLow = Playful.Cream,
    surfaceContainer = Playful.Card,
    surfaceContainerHigh = Color(0xFFFFF9EE),
    surfaceContainerHighest = Color(0xFFF6EBD5),
    inverseSurface = Playful.Ink,
    inverseOnSurface = Color.White,
    inversePrimary = Playful.Lime,
    outline = Playful.Ink,
    outlineVariant = Color(0xFFE0D2B8),
    error = Playful.Coral,
    onError = Color.White,
    scrim = Playful.Ink,
)

@Composable
fun SpotuiTheme(
    content: @Composable () -> Unit
) {
    val energy by app.myspoti.power.EnergySettings.state.collectAsStateWithLifecycle()
    val policy = energy.policy
    androidx.compose.runtime.LaunchedEffect(policy.videoMaxHeight, policy.allowBackgroundLookups) {
        com.music.spotui.video.MusicVideoController.onEnergyPolicyChanged()
    }
    // A new wallpaper recreates the activity: its accent is read again (Material You, see DynamicColorPref).
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    androidx.compose.runtime.remember(configuration) { com.music.spotui.data.preferences.DynamicColorPref.refresh() }
    val playful = LookPref.look == Look.PLAYFUL
    val visualScheme: ColorScheme = if (playful) playfulColorScheme() else spotifyColorScheme(AppAccent)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            // The screen mode: 120 Hz when asked for (and the phone is not hot), 60 with the saver or the heat.
            // Set only when it changes: each change lays the window out again.
            val display = view.display
            val modeId = if (display == null) 0 else {
                val m = display.mode
                app.myspoti.power.DisplayModes.pick(
                    display.supportedModes.map { app.myspoti.power.DisplayModeInfo(it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate) },
                    app.myspoti.power.DisplayModeInfo(m.modeId, m.physicalWidth, m.physicalHeight, m.refreshRate),
                    policy.displayRefreshCap, policy.preferHighRefresh,
                )
            }
            val attrs = window.attributes
            if (attrs.preferredRefreshRate != policy.displayRefreshCap || attrs.preferredDisplayModeId != modeId) {
                window.attributes = attrs.apply { preferredRefreshRate = policy.displayRefreshCap; preferredDisplayModeId = modeId }
            }
            window.statusBarColor = Color.Transparent.toArgb()
            // Dark status/nav icons on bright Playful Cream/Yellow canvas, white icons on dark looks.
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = playful
            // B19: the navigation bar was left to the system — a white band under the always-dark
            // UI (reported in the modal sheets, where the bar was opaque) with dark icons on it.
            window.navigationBarColor = Color.Transparent.toArgb()
            // Without this Android lays its own translucent scrim on a transparent bar (API 29+),
            // which showed as a differently coloured strip under the full-screen Canvas.
            window.isNavigationBarContrastEnforced = false
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = playful
            // Behind the first frame and under overscroll: the palette's page colour.
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(AppBackground.toArgb()))
        }
    }

    MaterialTheme(
        colorScheme = visualScheme,
        typography = Typography,
    ) {
        // Bare Text() uses LocalTextStyle, which MaterialTheme does NOT derive
        // from the typography — so provide Montserrat as the global default so
        // every screen picks it up without touching each Text call.
        // An extension's look may make the text a little smaller or larger (ui.styles.text.scale).
        val density = androidx.compose.ui.platform.LocalDensity.current
        val scale = com.music.spotui.extensions.ExtensionLook.textScale
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides
                if (scale == 1f) density else androidx.compose.ui.unit.Density(density.density, density.fontScale * scale),
        ) {
            androidx.compose.material3.ProvideTextStyle(
                value = androidx.compose.material3.LocalTextStyle.current.copy(
                    fontFamily = Montserrat,
                    letterSpacing = (-0.2).sp,
                ),
                content = content,
            )
        }
    }
}
