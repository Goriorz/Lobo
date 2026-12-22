package com.music.spotui.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.music.spotui.ui.immersive.sheets.ImmersiveAlertDialog
import com.music.spotui.ui.navigation.isImmersive
import com.music.spotui.ui.navigation.isPlayful
import com.music.spotui.ui.playful.Playful

/**
 * The alert of the screens shared by all looks: Material's [AlertDialog] on [containerColor] in
 * Classic, a glass dialog in Immersive, and a Neo-Brutalist Cream dialog in Playful.
 */
@Composable
fun LookAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    containerColor: Color,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    when {
        isImmersive() -> ImmersiveAlertDialog(onDismissRequest, confirmButton, dismissButton, icon, title, text)
        isPlayful() -> AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            icon = icon,
            title = title,
            text = text,
            shape = RoundedCornerShape(24.dp),
            containerColor = Playful.Cream,
            titleContentColor = Playful.Ink,
            textContentColor = Playful.MutedInk,
            iconContentColor = Playful.Coral,
        )
        else -> AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            icon = icon,
            title = title,
            text = text,
            containerColor = containerColor,
        )
    }
}
