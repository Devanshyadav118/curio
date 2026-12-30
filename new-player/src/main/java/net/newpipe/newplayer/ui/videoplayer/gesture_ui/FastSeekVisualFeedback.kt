/*
 * SPDX-FileCopyrightText: 2024-2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package net.newpipe.newplayer.ui.videoplayer.gesture_ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import net.newpipe.newplayer.R
import net.newpipe.newplayer.ui.theme.VideoPlayerDarkTheme
import net.newpipe.newplayer.ui.videoplayer.INDICATOR_BACKGROUND_COLOR

/** @hide */
internal const val SEEK_ANIMATION_DURATION_IN_MS = 600

/** @hide */
internal const val SEEK_ANIMATION_FADE_IN = 200

/** @hide */
internal const val SEEK_ANIMATION_FADE_OUT = 500

/** @hide */
@Composable
internal fun FastSeekVisualFeedback(
    modifier: Modifier = Modifier,
    seconds: Int,
    backwards: Boolean,
) {
    val contentDescription =
        if (backwards) {
            // "Fast seeking backward by %d seconds."
            stringResource(id = R.string.fast_seeking_backward, seconds)
        } else {
            // "Fast seeking forward by %d seconds."
            stringResource(id = R.string.fast_seeking_forward, seconds)
        }

    val secondsString = stringResource(id = R.string.seconds)

    Surface(
        color = INDICATOR_BACKGROUND_COLOR,
        modifier = modifier.clip(RoundedCornerShape(50.dp)),
    ) {
        Box(
            modifier =
                Modifier
                    .padding(10.dp, 5.dp)
                    .clearAndSetSemantics { this.contentDescription = contentDescription },
        ) {
            Column(modifier = Modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                SeekerIcons(backwards = backwards)
                Row {
                    AnimatedContent(
                        targetState = seconds,
                        transitionSpec = {
                            (slideInVertically { it } + fadeIn())
                                .togetherWith(slideOutVertically { -it } + fadeOut())
                        },
                        label = "Seconds animation",
                    ) { secondsToDisplay ->
                        Text(text = "$secondsToDisplay")
                    }
                    Text(text = " $secondsString")
                }
            }
        }
    }
}

@Composable
private fun SeekerIcons(backwards: Boolean) {
    val arrowAnimationProgress =
        rememberInfiniteTransition(label = "Arrow icons animation").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(SEEK_ANIMATION_DURATION_IN_MS, easing = LinearEasing),
                ),
            label = "Arrow animation",
        )

    Row(
        modifier =
            Modifier
                // Draw into an own layer so the gradient only lands on the triangles and not the background
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithCache {
                    val gradientWidth = size.width / 2
                    val dimColor = Color.White.copy(alpha = 0.4f)
                    val gradientBrush =
                        Brush.horizontalGradient(
                            colors = listOf(dimColor, Color.White, dimColor),
                            startX = 0f,
                            endX = gradientWidth,
                        )
                    // The gradient starts fully left of the triangles and ends fully right of them
                    val gradientStartX = -gradientWidth
                    val gradientEndX = size.width

                    onDrawWithContent {
                        drawContent()
                        val progress =
                            if (backwards) {
                                1f - arrowAnimationProgress.value
                            } else {
                                arrowAnimationProgress.value
                            }

                        val gradientX = lerp(gradientStartX, gradientEndX, progress)

                        // Only the gradient moves, the rect stays on top of the triangles
                        translate(left = gradientX) {
                            drawRect(
                                brush = gradientBrush,
                                topLeft = Offset(-gradientX, 0f),
                                size = size,
                                blendMode = BlendMode.SrcIn,
                            )
                        }
                    }
                },
    ) {
        repeat(3) {
            SeekerIcon(backwards = backwards)
        }
    }
}

@Composable
private fun SeekerIcon(backwards: Boolean) {
    Icon(
        modifier =
            if (backwards) {
                Modifier.scale(-1f, 1f)
            } else {
                Modifier
            },
        tint = Color.White,
        painter = painterResource(id = R.drawable.ic_play_seek_triangle),
        contentDescription = null,
    )
}

@Preview(device = "spec:width=1080px,height=600px,dpi=440,orientation=landscape")
@Composable
private fun FastSeekVisualFeedbackPreviewBackwards() {
    VideoPlayerDarkTheme {
        Surface(modifier = Modifier.wrapContentSize(), color = Color.Gray) {
            FastSeekVisualFeedback(seconds = 10, backwards = true)
        }
    }
}

@Preview(device = "spec:width=1080px,height=600px,dpi=440,orientation=landscape")
@Composable
private fun FastSeekVisualFeedbackPreview() {
    VideoPlayerDarkTheme {
        Surface(modifier = Modifier.wrapContentSize(), color = Color.Gray) {
            FastSeekVisualFeedback(seconds = 10, backwards = false)
        }
    }
}
