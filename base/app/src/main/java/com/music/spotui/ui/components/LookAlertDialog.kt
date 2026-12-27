package com.music.spotui.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.music.spotui.ui.immersive.sheets.ImmersiveAlertDialog
import com.music.spotui.ui.kinetic.Kinetic
import com.music.spotui.ui.navigation.isImmersive
import com.music.spotui.ui.navigation.isKinetic

/**
 * The alert shared across all looks: Material [AlertDialog] in Classic, Liquid Glass dialog in
 * Immersive, and Dark Obsidian / Studio Light dialog in Kinetic 3D.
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
        isKinetic() -> AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            icon = icon,
            title = title,
            text = text,
            shape = RoundedCornerShape(22.dp),
            containerColor = Kinetic.Surface,
            titleContentColor = Kinetic.Ink,
            textContentColor = Kinetic.Muted,
            iconContentColor = Kinetic.Accent,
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
