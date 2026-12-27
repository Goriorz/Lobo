package com.music.spotui.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.music.spotui.data.preferences.Look
import com.music.spotui.data.preferences.LookPref
import com.music.spotui.ui.kinetic.Kinetic

private val isKineticTheme: Boolean get() = LookPref.look == Look.KINETIC

/** The page: Kinetic Dark Obsidian / Studio Light in Kinetic 3D, black with AMOLED setting, else #121212. */
val AppBackground: Color get() = when {
    isKineticTheme -> Kinetic.Bg
    app.myspoti.power.EnergySettings.oledBlack -> Color.Black
    else -> com.music.spotui.extensions.ExtensionLook.color(app.myspoti.extensions.UiStyle.BACKGROUND) ?: Color(0xFF121212)
}

/**
 * What a page paints behind itself: [AppBackground], or nothing while the wallpaper shows
 * (Settings > Display > Wallpaper) so it comes through.
 */
val PageFill: Color get() =
    if (!isKineticTheme && com.music.spotui.data.preferences.WallpaperPref.active) Color.Transparent else AppBackground

/** The far end of a header's fade into the page. */
val PageFade: Color get() =
    if (!isKineticTheme && com.music.spotui.data.preferences.WallpaperPref.active) AppBackground.copy(alpha = 0f) else AppBackground

val GridBackground: Color get() =
    if (isKineticTheme) Kinetic.Surface
    else com.music.spotui.extensions.ExtensionLook.color(app.myspoti.extensions.UiStyle.SURFACE) ?: tone(0xFF2A2A2A)

/** The accent (Kinetic adaptive accent in Kinetic 3D, else Spotify green / chosen accent / Material You). */
val AppPalette: Color get() = AppAccent
val AppAccent: Color get() =
    if (isKineticTheme) Kinetic.Accent
    else com.music.spotui.extensions.ExtensionLook.color(app.myspoti.extensions.UiStyle.ACCENT)
        ?: com.music.spotui.data.preferences.DynamicColorPref.accent() ?: com.music.spotui.data.api.SupportReminder.accentColor

/** Primary text and icons. */
val AppText: Color get() =
    if (isKineticTheme) Kinetic.Ink
    else com.music.spotui.extensions.ExtensionLook.themeColor("text") ?: Color.White

/** Secondary text and icons. */
val AppMuted: Color get() =
    if (isKineticTheme) Kinetic.Muted
    else com.music.spotui.extensions.ExtensionLook.themeColor("muted") ?: Color(0xFFB3B3B3)

/** Destructive actions (delete, leave, block) and failures shown as text. */
val AppDestructive = Color(0xFFF15E6C)

/** What a tint is mixed with to make a header. */
val AppShade: Color get() = if (isKineticTheme) Kinetic.Bg else Color.Black

/**
 * Raised surface tones: dark greys (#181818..#3E3E3E) in Classic/Immersive, automatically mapped
 * to **Kinetic Dark Obsidian** or **Studio Light** surfaces in [Look.KINETIC] so 100% of secondary
 * screens (Downloads, Local Files, Queue, All Settings, Track Menu, Dialogs) match seamlessly!
 */
fun tone(argb: Long): Color {
    if (!isKineticTheme) return Color(argb)
    val a = ((argb ushr 24) and 0xFFL).toInt()
    val r = ((argb ushr 16) and 0xFFL).toInt()
    val g = ((argb ushr 8) and 0xFFL).toInt()
    val b = (argb and 0xFFL).toInt()
    if (a == 0xFF && r == g && g == b && r <= 0x55) {
        return if (Kinetic.isLight) {
            when {
                r <= 0x18 -> Color(0xFFEAEAEB)
                r <= 0x23 -> Color(0xFFFFFFFF)
                r <= 0x29 -> Color(0xFFF6F6F8)
                r <= 0x36 -> Color(0xFFE5E5EA)
                else -> Color(0xFFD1D1D8)
            }
        } else {
            when {
                r <= 0x18 -> Color(0xFF07070A)
                r <= 0x23 -> Color(0xFF101015)
                r <= 0x29 -> Color(0xFF15151B)
                r <= 0x36 -> Color(0xFF1D1D24)
                else -> Color(0xFF292933)
            }
        }
    }
    return Color(argb)
}

/** The cover's colour as a page header: darkened toward Kinetic Bg / Black. */
fun headerTint(tint: Color, amount: Float): Color =
    lerp(tint, if (isKineticTheme) Kinetic.Bg else Color.Black, amount)
