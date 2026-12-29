package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/**
 * Converts physical millimeters into Compose [Dp] using the device's vertical display DPI (`ydpi`),
 * falling back to `160 * density` when a device reports an unrealistic `ydpi`.
 */
@Composable
fun rememberMmToDp(mm: Float): Dp {
    val context = LocalContext.current
    val density = LocalDensity.current
    return remember(mm, density.density, context.resources.displayMetrics.ydpi) {
        val metrics = context.resources.displayMetrics
        val effectiveYdpi = if (metrics.ydpi in 100f..1000f) metrics.ydpi else 160f * metrics.density
        val px = (mm / 25.4f) * effectiveYdpi
        with(density) { px.toDp() }
    }
}

/**
 * Converts physical centimeters into Compose [Dp] for the current display.
 */
@Composable
fun rememberCmToDp(cm: Float): Dp = rememberMmToDp(cm * 10f)
