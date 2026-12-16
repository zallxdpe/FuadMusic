/*
 * FuadMusic Project (C) 2026
 * Based on Metrolist (C) MetrolistGroup, GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.metrolist.shared.ui.player.PlayerArtworkCrossfade
import com.metrolist.shared.ui.player.PlayerBackgroundArtwork
import com.metrolist.shared.ui.player.PlayerBlurredArtworkBackground

/**
 * Liquid-glass (iOS 26 style) player background.
 *
 * Layers a heavily blurred artwork under a translucent "glass" sheen:
 * a soft vertical light gradient, a slowly sweeping specular highlight,
 * and a subtle darkening scrim so foreground content stays legible.
 */
@Composable
fun LiquidGlassBackground(
    artworkUrl: String?,
    modifier: Modifier = Modifier,
    isLyricsVisible: Boolean = false,
    animate: Boolean = true,
) {
    Box(modifier) {
        if (artworkUrl != null) {
            PlayerBackgroundArtwork(artworkUrl, PlayerArtworkCrossfade()) { url ->
                PlayerBlurredArtworkBackground(
                    thumbnailUrl = url,
                    alpha = 1f,
                    isLyricsVisible = isLyricsVisible,
                )
            }
        } else {
            Box(Modifier.fillMaxSize())
        }
        LiquidGlassSheen(animate = animate)
    }
}

/**
 * Glassmorphism overlay: translucent gradient + specular highlight + legibility scrim.
 */
@Composable
fun LiquidGlassSheen(
    animate: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val highlightProgress =
        if (animate) {
            val transition = rememberInfiniteTransition(label = "liquidGlassSheen")
            val progress =
                transition.animateFloat(
                    initialValue = -0.6f,
                    targetValue = 1.6f,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(durationMillis = 14_000, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart,
                        ),
                    label = "liquidGlassSheenProgress",
                )
            progress.value
        } else {
            0.15f
        }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.10f),
                        0.45f to Color.White.copy(alpha = 0.03f),
                        1f to Color.Black.copy(alpha = 0.16f),
                    ),
                )
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush =
                            Brush.linearGradient(
                                0f to Color.Transparent,
                                0.5f to Color.White.copy(alpha = 0.07f),
                                1f to Color.Transparent,
                                start = Offset(size.width * highlightProgress, 0f),
                                end = Offset(size.width * (highlightProgress + 0.9f), size.height),
                            ),
                    )
                },
    )
}
