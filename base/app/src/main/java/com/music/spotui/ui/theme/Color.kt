package com.music.spotui.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.music.spotui.data.preferences.Look
import com.music.spotui.data.preferences.LookPref
import com.music.spotui.ui.playful.Playful

private val isPlayfulTheme: Boolean get() = LookPref.look == Look.PLAYFUL

/** The page: Playful warm Cream in Playful look, black with AMOLED setting, else a look's background or #121212. */
val AppBackground: Color get() = when {
    isPlayfulTheme -> Playful.Cream
    app.myspoti.power.EnergySettings.oledBlack -> Color.Black
    else -> com.music.spotui.extensions.ExtensionLook.color(app.myspoti.extensions.UiStyle.BACKGROUND) ?: Color(0xFF121212)
}
/**
 * What a page paints behind itself: [AppBackground], or nothing while the wallpaper shows
 * (Settings > Display > Wallpaper) so it comes through. Only for the background of a whole page:
 * bars, sticky headers, fades and text colours keep [AppBackground], which stays solid.
 */
val PageFill: Color get() =
    if (!isPlayfulTheme && com.music.spotui.data.preferences.WallpaperPref.active) Color.Transparent else AppBackground
/** The far end of a header's fade into the page: [AppBackground], or see-through (same colour, no alpha) while the wallpaper shows. */
val PageFade: Color get() =
    if (!isPlayfulTheme && com.music.spotui.data.preferences.WallpaperPref.active) AppBackground.copy(alpha = 0f) else AppBackground
val GridBackground: Color get() =
    if (isPlayfulTheme) Playful.Card
    else com.music.spotui.extensions.ExtensionLook.color(app.myspoti.extensions.UiStyle.SURFACE) ?: tone(0xFF2A2A2A)
/** The accent (Pop Coral in Playful look, else Spotify green / chosen accent / Material You). */
val AppPalette: Color get() = AppAccent
val AppAccent: Color get() =
    if (isPlayfulTheme) Playful.Coral
    else com.music.spotui.extensions.ExtensionLook.color(app.myspoti.extensions.UiStyle.ACCENT)
        ?: com.music.spotui.data.preferences.DynamicColorPref.accent() ?: com.music.spotui.data.api.SupportReminder.accentColor

/** Primary text and icons. */
val AppText: Color get() =
    if (isPlayfulTheme) Playful.Ink
    else com.music.spotui.extensions.ExtensionLook.themeColor("text") ?: Color.White
/** Secondary text and icons. */
val AppMuted: Color get() =
    if (isPlayfulTheme) Playful.MutedInk
    else com.music.spotui.extensions.ExtensionLook.themeColor("muted") ?: Color(0xFFB3B3B3)
/** Destructive actions (delete, leave, block) and failures shown as text. */
val AppDestructive = Color(0xFFF15E6C)
/** What a tint is mixed with to make a header. */
val AppShade: Color get() = if (isPlayfulTheme) Playful.Cream else Color.Black

/**
 * One of the palette's raised surfaces: dark greys (#181818 ... #3E3E3E) in Classic/Immersive,
 * automatically mapped to warm Playful cream/white surfaces in [Look.PLAYFUL] so secondary pages
 * (All Settings, Downloads, Local Files, Queue, Dialogs, Track Menu) match seamlessly.
 */
fun tone(argb: Long): Color {
    if (!isPlayfulTheme) return Color(argb)
    val a = ((argb ushr 24) and 0xFFL).toInt()
    val r = ((argb ushr 16) and 0xFFL).toInt()
    val g = ((argb ushr 8) and 0xFFL).toInt()
    val b = (argb and 0xFFL).toInt()
    if (a == 0xFF && r == g && g == b && r <= 0x55) {
        return when {
            r <= 0x18 -> Playful.Cream
            r <= 0x23 -> Playful.Card
            r <= 0x29 -> Color(0xFFFFFBF2)
            r <= 0x36 -> Color(0xFFF6EBD5)
            else -> Color(0xFFE3D5BA)
        }
    }
    return Color(argb)
}

/** The cover's colour as a page header: darkened toward black in Classic, softened toward Cream in Playful. */
fun headerTint(tint: Color, amount: Float): Color =
    lerp(tint, if (isPlayfulTheme) Playful.Cream else Color.Black, amount)
