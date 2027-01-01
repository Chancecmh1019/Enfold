package com.enfold.studio.design

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CaptureDetailSheet(
    onDismissRequest: () -> Unit, sheetState: SheetState, sheetMaxWidth: Dp,
    shape: Shape, containerColor: Color, scrimColor: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(onDismissRequest, sheetState = sheetState, sheetMaxWidth = sheetMaxWidth,
        shape = shape, containerColor = containerColor, scrimColor = scrimColor,
        dragHandle = null, content = content)
}
