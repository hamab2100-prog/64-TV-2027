package com.example.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.border

/**
 * A TV Remote Focus modifier tailored for Android TV D-Pad navigation.
 * Applies a prominent, large 3D Zoom/Scale, Lift, and a bright high-contrast glowing border 
 * so the TV remote user clearly sees the currently focused element.
 */
fun Modifier.tvFocus(
    shape: Shape = RoundedCornerShape(10.dp),
    focusedBorderColor: Color = Color(0xFFFFD700), // High visibility Bright Gold by default
    unfocusedBorderColor: Color = Color.Transparent,
    focusedBorderWidth: Dp = 3.5.dp,
    unfocusedBorderWidth: Dp = 0.dp,
    scaleOnFocus: Boolean = true,
    scaleFactor: Float = 1.15f,
    translationYDp: Dp = (-8).dp,
    elevationDp: Dp = 24.dp,
    cornerRadius: Dp = 10.dp
): Modifier = composed {
    var isFocused by remember { mutableStateOf(false) }

    val animatedScale by animateFloatAsState(
        targetValue = if (isFocused && scaleOnFocus) scaleFactor else 1.0f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "tvFocusScale"
    )

    val animatedTranslationY by animateFloatAsState(
        targetValue = if (isFocused) translationYDp.value else 0f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "tvFocusTranslationY"
    )

    val animatedElevation by animateFloatAsState(
        targetValue = if (isFocused) elevationDp.value else 0f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "tvFocusElevation"
    )

    val currentBorderWidth = if (isFocused) focusedBorderWidth else unfocusedBorderWidth
    val currentBorderColor = if (isFocused) {
        if (focusedBorderColor != Color.Unspecified) focusedBorderColor else Color(0xFFFFD700)
    } else {
        if (unfocusedBorderColor != Color.Unspecified) unfocusedBorderColor else Color.Transparent
    }

    this
        .zIndex(if (isFocused) 50f else 0f)
        .onFocusChanged { state ->
            isFocused = state.isFocused
        }
        .focusable()
        .graphicsLayer {
            scaleX = animatedScale
            scaleY = animatedScale
            translationY = animatedTranslationY * density
            shadowElevation = animatedElevation * density
            this.shape = shape
            clip = false
        }
        .then(
            if (currentBorderWidth > 0.dp && currentBorderColor != Color.Transparent) {
                Modifier.border(
                    width = currentBorderWidth,
                    color = currentBorderColor,
                    shape = shape
                )
            } else {
                Modifier
            }
        )
}


