package com.music.spotui.ui.kinetic

import android.content.Context
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.music.spotui.ui.immersive.Immersive

/** Studio color polarity for **Lobo Kinetic 3D** (Dark Obsidian default + toggleable Studio Light). */
enum class KineticThemeMode(val label: String, val subtitle: String) {
    DARK("Dark Obsidian", "Pure black 3D corridor with glowing artwork (Ref 2/3/5)"),
    LIGHT("Studio Light", "Crisp silver gallery studio with ink typography (Ref 4/6)"),
}

/** Lightweight 3D horizontal carousel layout (DISC™ Archive style). */
enum class KineticCarouselMode(val label: String) {
    WAVE("Wave"),
    SHELF("Shelf"),
}

/**
 * Persisted preferences & live reactive Compose state for **Lobo Kinetic 3D**.
 */
object KineticPref {
    private const val PREFS = "lobo_kinetic_3d"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_CAROUSEL = "carousel_mode"
    private const val KEY_LANDING = "landing_on_launch"
    private const val KEY_WIREFRAME = "corridor_wireframe"
    private const val KEY_PARALLAX = "parallax_3d"

    var themeMode by mutableStateOf(KineticThemeMode.DARK)
        private set
    var carouselMode by mutableStateOf(KineticCarouselMode.WAVE)
        private set
    var landingOnLaunch by mutableStateOf(true)
        private set
    var corridorWireframe by mutableStateOf(true)
        private set
    var parallax3d by mutableStateOf(true)
        private set

    @Volatile private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        themeMode = runCatching { KineticThemeMode.valueOf(p.getString(KEY_THEME, null) ?: "DARK") }
            .getOrDefault(KineticThemeMode.DARK)
        carouselMode = runCatching { KineticCarouselMode.valueOf(p.getString(KEY_CAROUSEL, null) ?: "WAVE") }
            .getOrDefault(KineticCarouselMode.WAVE)
        landingOnLaunch = p.getBoolean(KEY_LANDING, true)
        corridorWireframe = p.getBoolean(KEY_WIREFRAME, true)
        parallax3d = p.getBoolean(KEY_PARALLAX, true)
    }

    fun setThemeMode(context: Context, mode: KineticThemeMode) {
        ensureLoaded(context)
        themeMode = mode
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_THEME, mode.name).apply()
    }

    fun toggleThemeMode(context: Context) {
        setThemeMode(context, if (themeMode == KineticThemeMode.DARK) KineticThemeMode.LIGHT else KineticThemeMode.DARK)
    }

    fun setCarouselMode(context: Context, mode: KineticCarouselMode) {
        ensureLoaded(context)
        carouselMode = mode
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_CAROUSEL, mode.name).apply()
    }

    fun setLandingOnLaunch(context: Context, enabled: Boolean) {
        ensureLoaded(context)
        landingOnLaunch = enabled
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_LANDING, enabled).apply()
    }

    fun setCorridorWireframe(context: Context, enabled: Boolean) {
        ensureLoaded(context)
        corridorWireframe = enabled
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_WIREFRAME, enabled).apply()
    }

    fun setParallax3d(context: Context, enabled: Boolean) {
        ensureLoaded(context)
        parallax3d = enabled
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_PARALLAX, enabled).apply()
    }
}

/**
 * Cold-launch state controller for Kinetic's interactive Viewfinder Landing Page.
 * Opens automatically once per cold launch (when [KineticPref.landingOnLaunch] is true),
 * and can be replayed on demand via the viewfinder HUD icon on Home.
 */
object KineticLandingController {
    var visible by mutableStateOf(true)
        private set
    private var dismissedOnce = false

    fun syncForLaunch(enabled: Boolean) {
        if (!dismissedOnce) {
            visible = enabled
        }
    }

    fun dismiss() {
        dismissedOnce = true
        visible = false
    }

    fun replay() {
        visible = true
    }
}

/**
 * Design tokens for **Lobo Kinetic 3D** — dynamically switches between **Dark Obsidian**
 * (`#050507`, crisp `1px` silver perspective wireframe, glowing album art) and **Studio Light**
 * (`#EAEAEA` studio canvas, pure white matte cards, ink-black editorial type).
 */
object Kinetic {
    val isLight: Boolean get() = KineticPref.themeMode == KineticThemeMode.LIGHT

    val Bg: Color get() = if (isLight) Color(0xFFEAEAEB) else Color(0xFF050507)
    val BgVignette: Color get() = if (isLight) Color(0xFFC8C8CE) else Color(0xFF000000)
    val Surface: Color get() = if (isLight) Color(0xFFFFFFFF) else Color(0xFF111115)
    val SurfaceRaised: Color get() = if (isLight) Color(0xFFF4F4F6) else Color(0xFF1A1A20)
    val SurfaceGlass: Color get() = if (isLight) Color(0xEBFFFFFF) else Color(0xE0111116)
    val Ink: Color get() = if (isLight) Color(0xFF0E0E11) else Color(0xFFF6F6F8)
    val Muted: Color get() = if (isLight) Color(0xFF5D5D66) else Color(0xFF9494A0)
    val Subtle: Color get() = if (isLight) Color(0xFF8C8C96) else Color(0xFF62626E)
    val Hairline: Color get() = if (isLight) Color(0x26000000) else Color(0x24FFFFFF)
    val StrongBorder: Color get() = if (isLight) Color(0x42000000) else Color(0x38FFFFFF)
    val GridLine: Color get() = if (isLight) Color(0x22000000) else Color(0x22FFFFFF)
    val PillActiveBg: Color get() = if (isLight) Color(0xFF111114) else Color(0xFFF6F6F8)
    val PillActiveFg: Color get() = if (isLight) Color(0xFFFFFFFF) else Color(0xFF070709)

    /** Live artwork-adaptive neon glow accent, with Lobo electric mint fallback. */
    val Accent: Color get() = Immersive.trackAccent ?: Color(0xFF1EFF9C)
    val ElectricMint = Color(0xFF1EFF9C)
    val ElectricCyan = Color(0xFF00E5FF)
    val ElectricAmber = Color(0xFFFFB020)
    val ElectricCrimson = Color(0xFFFF3D6E)

    val Mono = FontFamily.Monospace
    val BorderWidth = 1.dp

    /** Continuous spatial morph spring (AWSMD style — zero harsh cuts, fluid settle). */
    fun <T> morphSpring() = spring<T>(dampingRatio = 0.84f, stiffness = 240f)

    /** Tactile HUD pill & carousel snap spring. */
    fun <T> spatialSpring() = spring<T>(dampingRatio = 0.78f, stiffness = 310f)

    /** Stiff micro-press feedback spring. */
    fun <T> pressSpring() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 700f)
}
