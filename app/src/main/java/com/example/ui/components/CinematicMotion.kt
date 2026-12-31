package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Shared focus motion used by TV cards, category tiles and catalog entries.
 * Scale + lift + perspective + elevation provide a consistent parallax response.
 */
@Composable
fun Modifier.cinematicParallaxFocus(
    focused: Boolean,
    scale: Float = 1.075f,
    liftDp: Float = 6f
): Modifier {
    val animatedScale = animateFloatAsState(
        targetValue = if (focused) scale else 1f,
        animationSpec = tween(durationMillis = 210),
        label = "cinematic_focus_scale"
    )
    val animatedLift = animateFloatAsState(
        targetValue = if (focused) -liftDp else 0f,
        animationSpec = tween(durationMillis = 210),
        label = "cinematic_focus_lift"
    )
    return this.graphicsLayer {
        scaleX = animatedScale.value
        scaleY = animatedScale.value
        translationY = animatedLift.value * density
        cameraDistance = 26f * density
        shadowElevation = if (focused) 16f * density else 0f
    }
}
