package com.music.spotui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.music.spotui.ui.immersive.sheets.ImmersiveGlassSheet
import com.music.spotui.ui.navigation.isImmersive
import com.music.spotui.ui.navigation.isPlayful
import com.music.spotui.ui.playful.Playful

/**
 * The bottom sheet of the screens shared by all looks: Material's [ModalBottomSheet] on
 * [containerColor] in Classic, a glass sheet in Immersive, and a Neo-Brutalist Cream sheet
 * with bold ink handle in Playful.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LookSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(),
    containerColor: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    when {
        isImmersive() -> ImmersiveGlassSheet(onDismissRequest, sheetState, content)
        isPlayful() -> ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = sheetState,
            containerColor = Playful.Cream,
            contentColor = Playful.Ink,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = {
                Box(
                    Modifier
                        .padding(top = 12.dp, bottom = 10.dp)
                        .size(width = 50.dp, height = 6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Playful.Ink),
                )
            },
            content = content,
        )
        else -> ModalBottomSheet(onDismissRequest = onDismissRequest, sheetState = sheetState, containerColor = containerColor, content = content)
    }
}
