package com.jing.sakura.compose.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.NativeKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val ClickKeys = intArrayOf(
    NativeKeyEvent.KEYCODE_DPAD_CENTER,
    NativeKeyEvent.KEYCODE_ENTER,
    NativeKeyEvent.KEYCODE_NUMPAD_ENTER
)
fun Modifier.customClick(
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onKeyEvent: ((KeyEvent) -> Boolean)? = null
): Modifier {
    if (onClick == null && onLongClick == null) {
        return this
    }
    var keyDownCount by Value(0)
    return onPreviewKeyEvent { keyEvent ->
        if (onKeyEvent?.invoke(keyEvent) == true) {
            return@onPreviewKeyEvent true
        }
        // 自定义click和long click
        if (keyEvent.nativeKeyEvent.keyCode in ClickKeys) {
            // 长按时会触发多次key down event
            if (keyEvent.type == KeyEventType.KeyDown) {
                keyDownCount++
            } else {
                if (keyDownCount > 1) {
                    (onLongClick ?: onClick)?.invoke()
                } else {
                    onClick?.invoke()
                }
                keyDownCount = 0
            }
            true
        } else {
            false
        }
    }
}

/**
 * 焦点高亮光晕：聚焦时叠加柔和阴影 + 粉色描边，对齐 home_final.png 视觉风格。
 *
 * @param focused 当前是否聚焦
 * @param color 描边/光晕颜色，默认使用主题 border (pink400)
 * @param corner 圆角
 * @param elevation 阴影高度
 */
fun Modifier.focusGlow(
    focused: Boolean,
    color: Color,
    corner: Dp = 12.dp,
    elevation: Dp = 12.dp,
    borderWidth: Dp = 2.dp,
): Modifier {
    val shape: Shape = RoundedCornerShape(corner)
    return if (focused) {
        this
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = color.copy(alpha = 0.45f),
                spotColor = color.copy(alpha = 0.55f)
            )
            .border(BorderStroke(borderWidth, color), shape)
    } else {
        this
    }
}
