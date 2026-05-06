package com.fullthrottlediag.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Color palette lifted from docs/leroy-button-logos.html (Concept B · Pulse Badge)
private val CyanPrimary = Color(0xFF6DDCFF)
private val CyanSoft = Color(0xFFCFEAFF)
private val TickBlue = Color(0xFF6EC8F0)
private val InnerFill = Color(0xFF081830)

/**
 * Animated "Pulse Badge" — Leroy's official brand mark.
 *
 * Three layered loops drive the animation:
 * - Radar sweep wedge rotating every 2.8s.
 * - ECG heartbeat trace that draws, sweeps away, and fades every 2.2s.
 * - Expanding ring that pulses outward every 2.8s.
 *
 * At small sizes the "LEROY" wordmark is hidden automatically so the mark stays legible.
 */
@Composable
fun LeroyPulseBadge(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    showWordmark: Boolean = true,
    contentDescription: String? = null,
) {
    val infinite = rememberInfiniteTransition(label = "leroy-pulse")

    val sweepRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
        ),
        label = "sweep",
    )
    val heartT by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
        ),
        label = "heart",
    )
    val ringT by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
        ),
        label = "ring",
    )

    val textMeasurer = rememberTextMeasurer()

    val accessibleModifier = if (contentDescription != null) {
        modifier
            .size(size)
            .semantics { this.contentDescription = contentDescription }
    } else {
        modifier.size(size)
    }

    Canvas(modifier = accessibleModifier) {
        val minDim = minOf(this.size.width, this.size.height)
        val k = minDim / 50f // scale from SVG viewBox (50x50) to canvas pixels
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val center = Offset(cx, cy)

        val outerR = 23f * k
        val innerR = 20f * k
        val tickLen = 3f * k

        // 1) Expanding ring behind everything (scale 0.55→1.05, alpha 0.9→0)
        val ringScale = 0.55f + ringT * (1.05f - 0.55f)
        val ringAlpha = (1f - ringT).coerceIn(0f, 1f) * 0.9f
        drawCircle(
            color = CyanPrimary.copy(alpha = ringAlpha),
            radius = innerR * ringScale,
            center = center,
            style = Stroke(width = 1.2f * k),
        )

        // 2) Outer tick-ring stroke
        drawCircle(
            color = CyanPrimary.copy(alpha = 0.35f),
            radius = outerR,
            center = center,
            style = Stroke(width = 1.2f * k),
        )

        // 3) Inner dark fill + soft cyan outline
        drawCircle(
            color = InnerFill.copy(alpha = 0.6f),
            radius = innerR,
            center = center,
        )
        drawCircle(
            color = CyanPrimary.copy(alpha = 0.5f),
            radius = innerR,
            center = center,
            style = Stroke(width = 0.8f * k),
        )

        // 4) N / S / E / W tick marks in the gutter between rings
        val tickColor = TickBlue.copy(alpha = 0.4f)
        val tickStart = innerR
        val tickEnd = innerR + tickLen
        drawLine(tickColor, Offset(cx, cy - tickEnd), Offset(cx, cy - tickStart), strokeWidth = 1f * k)
        drawLine(tickColor, Offset(cx, cy + tickStart), Offset(cx, cy + tickEnd), strokeWidth = 1f * k)
        drawLine(tickColor, Offset(cx - tickEnd, cy), Offset(cx - tickStart, cy), strokeWidth = 1f * k)
        drawLine(tickColor, Offset(cx + tickStart, cy), Offset(cx + tickEnd, cy), strokeWidth = 1f * k)

        // 5) Radar sweep wedge (rotating)
        val sweepSpan = 70f
        rotate(degrees = sweepRotation - sweepSpan, pivot = center) {
            drawArc(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CyanPrimary.copy(alpha = 0.55f),
                        CyanPrimary.copy(alpha = 0f),
                    ),
                    center = center,
                    radius = innerR,
                ),
                startAngle = 0f,
                sweepAngle = sweepSpan,
                useCenter = true,
                topLeft = Offset(cx - innerR, cy - innerR),
                size = Size(innerR * 2f, innerR * 2f),
            )
        }

        // 6) ECG heartbeat — dashoffset + alpha over a single 2.2s cycle
        val ox = cx - 25f * k
        val oy = cy - 25f * k
        val ecg = Path().apply {
            moveTo(10f * k + ox, 25f * k + oy)
            lineTo(16f * k + ox, 25f * k + oy)
            lineTo(19f * k + ox, 18f * k + oy)
            lineTo(23f * k + ox, 32f * k + oy)
            lineTo(27f * k + ox, 22f * k + oy)
            lineTo(31f * k + ox, 25f * k + oy)
            lineTo(40f * k + ox, 25f * k + oy)
        }
        val measure = PathMeasure().apply { setPath(ecg, false) }
        val totalLen = measure.length
        // Match HTML keyframes: 0%→45%: draw in (offset 60→0); 45%→75%: sweep out (offset 0→-60).
        val dashOffset = when {
            heartT <= 0.45f -> 60f - (heartT / 0.45f) * 60f
            heartT <= 0.75f -> -((heartT - 0.45f) / 0.30f) * 60f
            else -> -60f
        } * k
        val dashLen = 60f * k
        val visStart = (-dashOffset).coerceAtLeast(0f).coerceAtMost(totalLen)
        val visEnd = (-dashOffset + dashLen).coerceAtLeast(0f).coerceAtMost(totalLen)
        if (visEnd > visStart) {
            val ecgAlpha = when {
                heartT <= 0.45f -> 1f
                heartT <= 0.75f -> 1f - (heartT - 0.45f) / 0.30f * 0.6f // 1.0 → 0.4
                else -> (0.4f * (1f - (heartT - 0.75f) / 0.25f)).coerceAtLeast(0f) // 0.4 → 0
            }
            val segment = Path()
            measure.getSegment(visStart, visEnd, segment, true)
            drawPath(
                path = segment,
                color = CyanPrimary.copy(alpha = ecgAlpha),
                style = Stroke(width = 1.4f * k, cap = StrokeCap.Round),
            )
        }

        // 7) LEROY wordmark (hidden at tiny sizes so it stays legible)
        val wordmarkMinDp = 32.dp
        if (showWordmark && minDim >= wordmarkMinDp.toPx()) {
            val fontPx = 7.2f * k
            val textStyle = TextStyle(
                color = CyanSoft,
                fontSize = fontPx.toSp(),
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (1.4f * k).toSp(),
            )
            val layout = textMeasurer.measure("LEROY", style = textStyle)
            // In viewBox, text baseline sits at y=40 on a 50x50 canvas (i.e. 15/50 below center).
            val textCenterY = cy + (15f * k)
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    x = cx - layout.size.width / 2f,
                    y = textCenterY - layout.size.height / 2f,
                ),
            )
        }
    }
}
