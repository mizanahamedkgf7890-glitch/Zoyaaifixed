package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AssistantStatus
import com.example.ui.theme.CosmicDeep
import com.example.ui.theme.ZoyaCyan
import com.example.ui.theme.ZoyaRose
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.random.Random

/**
 * Full-screen 9:16 portrait presentation of the exact uploaded Zoya character photo,
 * with natural periodic blinking mapped accurately to the character's eye coordinates
 * and subtle pink/purple neon aura feedback while listening or speaking.
 */
@Composable
fun ZoyaFullScreenStage(
    status: AssistantStatus,
    modifier: Modifier = Modifier
) {
    val blinkProgress = remember { Animatable(0f) }

    // Natural periodic blinking animation (~every 3.5 to 5.5 seconds)
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(3400L, 5400L))
            blinkProgress.animateTo(1f, animationSpec = tween(durationMillis = 70, easing = FastOutSlowInEasing))
            blinkProgress.animateTo(0f, animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing))
            // Occasional natural double blink
            if (Random.nextFloat() < 0.22f) {
                delay(140L)
                blinkProgress.animateTo(1f, animationSpec = tween(durationMillis = 65))
                blinkProgress.animateTo(0f, animationSpec = tween(durationMillis = 85))
            }
        }
    }

    val auraTransition = rememberInfiniteTransition(label = "neon_aura")
    val auraPulse by auraTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_pulse"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(CosmicDeep),
        contentAlignment = Alignment.Center
    ) {
        val isPortraitScreen = maxHeight >= maxWidth

        if (!isPortraitScreen) {
            // Wide / landscape / tablet ambient backdrop so 9:16 character never stretches or gets cropped awkwardly
            Image(
                painter = painterResource(id = R.drawable.img_zoya_character),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(26.dp)
                    .alpha(0.38f)
            )
        }

        val frameModifier = if (isPortraitScreen) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxHeight()
                .aspectRatio(941f / 1672f)
        }

        Box(modifier = frameModifier) {
            // Exact uploaded Zoya anime character photo — untouched, uncropped face/bow/clothes
            Image(
                painter = painterResource(id = R.drawable.img_zoya_character),
                contentDescription = "Zoya AI Full Screen Character",
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            )

            // Subtle blinking overlay drawn ONLY during the ~160ms blink frame
            val blink = blinkProgress.value
            if (blink > 0.02f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val imgW = 941f
                    val imgH = 1672f
                    val scale = max(size.width / imgW, size.height / imgH)
                    val renderedW = imgW * scale
                    val offsetX = (size.width - renderedW) / 2f
                    val offsetY = 0f // Alignment.TopCenter

                    fun mapX(px: Float) = offsetX + px * scale
                    fun mapY(py: Float) = offsetY + py * scale

                    // Left eye (viewer's left) measured bounds on 941x1672: x=348..430, y=322..378
                    drawNaturalEyelidBlink(
                        leftX = mapX(344f),
                        rightX = mapX(436f),
                        topY = mapY(316f),
                        bottomY = mapY(378f),
                        blinkAmount = blink,
                        skinTop = Color(0xFFF6C2B5),
                        skinBottom = Color(0xFFF2AFA2),
                        lashColor = Color(0xFF281010),
                        tiltY = mapY(324f) - mapY(316f)
                    )

                    // Right eye (viewer's right) measured bounds on 941x1672: x=538..628, y=346..404
                    drawNaturalEyelidBlink(
                        leftX = mapX(534f),
                        rightX = mapX(632f),
                        topY = mapY(342f),
                        bottomY = mapY(404f),
                        blinkAmount = blink,
                        skinTop = Color(0xFFF8BFB0),
                        skinBottom = Color(0xFFF3AEA0),
                        lashColor = Color(0xFF281010),
                        tiltY = mapY(350f) - mapY(342f)
                    )
                }
            }

            // Neon edge glow when actively listening or speaking
            if (status == AssistantStatus.LISTENING || status == AssistantStatus.SPEAKING || status == AssistantStatus.THINKING) {
                val glowColor = if (status == AssistantStatus.LISTENING) ZoyaCyan else ZoyaRose
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                glowColor.copy(alpha = 0.24f * auraPulse),
                                Color.Transparent,
                                Color.Transparent,
                                ZoyaRose.copy(alpha = 0.30f * auraPulse)
                            )
                        )
                    )
                }
            }
        }

        // Subtle scrims ONLY at extreme top & bottom so HUD text is crisp while Zoya stays clear
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to CosmicDeep.copy(alpha = 0.45f),
                        0.12f to Color.Transparent,
                        0.68f to Color.Transparent,
                        0.86f to CosmicDeep.copy(alpha = 0.62f),
                        1.0f to CosmicDeep.copy(alpha = 0.86f)
                    )
                )
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNaturalEyelidBlink(
    leftX: Float,
    rightX: Float,
    topY: Float,
    bottomY: Float,
    blinkAmount: Float,
    skinTop: Color,
    skinBottom: Color,
    lashColor: Color,
    tiltY: Float
) {
    val midX = (leftX + rightX) / 2f
    val eyeHeight = (bottomY - topY)
    val currentBottomY = topY + eyeHeight * blinkAmount
    val upperArchY = topY - eyeHeight * 0.16f
    val lowerArchY = currentBottomY + eyeHeight * (0.14f * (1f - blinkAmount) - 0.08f * blinkAmount)

    val lidPath = Path().apply {
        moveTo(leftX, topY + eyeHeight * 0.28f)
        quadraticTo(midX, upperArchY, rightX, topY + eyeHeight * 0.28f + tiltY)
        lineTo(rightX, currentBottomY + tiltY * 0.5f)
        quadraticTo(midX, lowerArchY, leftX, currentBottomY)
        close()
    }

    drawPath(
        path = lidPath,
        brush = Brush.verticalGradient(
            colors = listOf(skinTop, skinBottom),
            startY = topY,
            endY = currentBottomY + 4f
        ),
        alpha = (blinkAmount * 1.15f).coerceIn(0f, 0.96f)
    )

    val lashPath = Path().apply {
        moveTo(leftX, currentBottomY)
        quadraticTo(midX, lowerArchY, rightX, currentBottomY + tiltY * 0.5f)
    }

    drawPath(
        path = lashPath,
        color = lashColor.copy(alpha = (blinkAmount * 1.1f).coerceIn(0f, 0.95f)),
        style = Stroke(width = (eyeHeight * 0.11f).coerceAtLeast(2.2f), cap = StrokeCap.Round)
    )
}
