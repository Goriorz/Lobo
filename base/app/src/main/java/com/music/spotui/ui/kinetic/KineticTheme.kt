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

/** Studio color polarity for **Lobo Kinetic 3D** (Pure Pitch Black default + Studio Gallery Light toggle). */
enum class KineticThemeMode(val label: String, val subtitle: String) {
    DARK("Pure Obsidian", "Pitch #000000 3D corridor, DISC™ cases & viewfinder"),
    LIGHT("Studio Gallery", "Crisp #E6E6E8 silver studio canvas with ink type"),
}

/** Home browse spatial view: Fluid hybrid 3D Flow (default), Ref 2 3D Corridor Tunnel, or Ref 3 DISC™ 3D Archive. */
enum class KineticHomeMode(val label: String) {
    FLOW("Flow"),
    CORRIDOR("Corridor"),
    DISC("Disc"),
}

/** Ref 3 DISC™ horizontal carousel layout (`Wave` diagonal cascading fan vs `Shelf` upright row). */
enum class KineticCarouselMode(val label: String) {
    WAVE("Wave"),
    SHELF("Shelf"),
}

/** Ref 6 AWSMD Library layout mode (`Flat` 2D ring, `Tilt` wave, `Ring` 3D orbital halo, `List` clean catalog). */
enum class KineticLibraryMode(val label: String) {
    FLAT("Flat"),
    TILT("Tilt"),
    RING("Ring"),
    LIST("List"),
}

/**
 * Persisted preferences & live reactive Compose state for **Lobo Kinetic 3D**.
 */
object KineticPref {
    private const val PREFS = "lobo_kinetic_3d"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_HOME_MODE = "home_mode_v2"
    private const val KEY_CAROUSEL = "carousel_mode"
    private const val KEY_LIBRARY_MODE = "library_mode"
    private const val KEY_LANDING = "landing_on_launch"
    private const val KEY_WIREFRAME = "corridor_wireframe"
    private const val KEY_PARALLAX = "parallax_3d"

    var themeMode by mutableStateOf(KineticThemeMode.DARK)
        private set
    var homeMode by mutableStateOf(KineticHomeMode.FLOW)
        private set
    var carouselMode by mutableStateOf(KineticCarouselMode.WAVE)
        private set
    var libraryMode by mutableStateOf(KineticLibraryMode.RING)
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
        homeMode = runCatching { KineticHomeMode.valueOf(p.getString(KEY_HOME_MODE, null) ?: "FLOW") }
            .getOrDefault(KineticHomeMode.FLOW)
        carouselMode = runCatching { KineticCarouselMode.valueOf(p.getString(KEY_CAROUSEL, null) ?: "WAVE") }
            .getOrDefault(KineticCarouselMode.WAVE)
        libraryMode = runCatching { KineticLibraryMode.valueOf(p.getString(KEY_LIBRARY_MODE, null) ?: "RING") }
            .getOrDefault(KineticLibraryMode.RING)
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

    fun setHomeMode(context: Context, mode: KineticHomeMode) {
        ensureLoaded(context)
        homeMode = mode
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_HOME_MODE, mode.name).apply()
    }

    fun setCarouselMode(context: Context, mode: KineticCarouselMode) {
        ensureLoaded(context)
        carouselMode = mode
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_CAROUSEL, mode.name).apply()
    }

    fun setLibraryMode(context: Context, mode: KineticLibraryMode) {
        ensureLoaded(context)
        libraryMode = mode
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LIBRARY_MODE, mode.name).apply()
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
 * Cold-launch state controller for Ref 5 Viewfinder Landing Page.
 * Starts hidden by default so it NEVER flashes or loops back to START when switching tabs,
 * navigating back to Home, or rotating the screen; opens at most once per cold process boot
 * (when [KineticPref.landingOnLaunch] is true), or when explicitly replayed from Settings.
 */
object KineticLandingController {
    var visible by mutableStateOf(false)
        private set
    @Volatile private var launchSynced = false

    fun syncForLaunch(enabled: Boolean, onHomeRoute: Boolean) {
        if (launchSynced) return
        launchSynced = true
        if (enabled && onHomeRoute) {
            visible = true
        }
    }

    fun dismiss() {
        launchSynced = true
        visible = false
    }

    fun replay() {
        launchSynced = true
        visible = true
    }
}

/**
 * Strict **Monochrome Swiss Editorial** design tokens matching all 6 Pinterest references:
 * - **Pure Obsidian (`DARK`)**: `#000000` pure black void, `#111113` subtle dark surfaces, pure
 *   `#FFFFFF` crisp ink, `#7E7E86` muted grey, `1px` crisp architectural wireframes.
 * - **Studio Gallery (`LIGHT`)**: `#E6E6E8` matte silver-grey studio canvas, `#FFFFFF` matte cards,
 *   `#0B0B0D` ink black typography, `#5F5F68` secondary ink.
 * - Zero neon/cyberpunk clutter — **the music artwork itself is the color**.
 */
object Kinetic {
    val isLight: Boolean get() = KineticPref.themeMode == KineticThemeMode.LIGHT

    val Bg: Color get() = if (isLight) Color(0xFFE6E6E8) else Color(0xFF000000)
    val BgVignette: Color get() = if (isLight) Color(0xFFC8C8CE) else Color(0xFF000000)
    val Surface: Color get() = if (isLight) Color(0xFFF6F6F7) else Color(0xFF0F0F12)
    val SurfaceRaised: Color get() = if (isLight) Color(0xFFECECEF) else Color(0xFF1A1A1E)
    val SurfaceGlass: Color get() = if (isLight) Color(0xE8F6F6F8) else Color(0xDB0C0C0E)
    val Ink: Color get() = if (isLight) Color(0xFF0B0B0D) else Color(0xFFFFFFFF)
    val Muted: Color get() = if (isLight) Color(0xFF5A5A63) else Color(0xFF86868F)
    val Subtle: Color get() = if (isLight) Color(0xFF8A8A94) else Color(0xFF55555E)
    val Hairline: Color get() = if (isLight) Color(0x1F000000) else Color(0x1FFFFFFF)
    val StrongBorder: Color get() = if (isLight) Color(0x3D000000) else Color(0x36FFFFFF)
    val GridLine: Color get() = if (isLight) Color(0x2E000000) else Color(0x30FFFFFF)
    val PillActiveBg: Color get() = if (isLight) Color(0xFF0B0B0D) else Color(0xFFFFFFFF)
    val PillActiveFg: Color get() = if (isLight) Color(0xFFFFFFFF) else Color(0xFF000000)

    /** Strict monochrome editorial primary accent (crisp white on dark, crisp black on light). */
    val Accent: Color get() = if (isLight) Color(0xFF0B0B0D) else Color(0xFFFFFFFF)
    val ElectricMint = Color(0xFFFFFFFF)
    val ElectricCyan = Color(0xFFD0D0D8)
    val ElectricAmber = Color(0xFFD8D8E0)
    val ElectricCrimson = Color(0xFFFF3B30)

    val Mono = FontFamily.Monospace
    val BorderWidth = 0.85.dp

    fun <T> morphSpring() = spring<T>(dampingRatio = 0.84f, stiffness = 240f)
    fun <T> spatialSpring() = spring<T>(dampingRatio = 0.80f, stiffness = 310f)
    fun <T> pressSpring() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 750f)
}
