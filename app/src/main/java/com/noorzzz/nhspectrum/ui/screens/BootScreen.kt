package com.noorzzz.nhspectrum.ui.screens

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noorzzz.nhspectrum.BuildConfig
import com.noorzzz.nhspectrum.R
import com.noorzzz.nhspectrum.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.sin

@Composable
fun BootScreen(reducedMotion: Boolean, onFinished: () -> Unit) {
    val animate = !reducedMotion && ValueAnimator.areAnimatorsEnabled()
    val intro = remember { Animatable(if (animate) 0f else 1f) }
    var done by remember { mutableStateOf(false) }
    val finishAction by rememberUpdatedState(onFinished)
    fun finish() {
        if (done) return
        done = true
        finishAction()
    }
    LaunchedEffect(Unit) {
        // Start on the first rendered frame, after cold-start resource loading.
        withFrameNanos { }
        if (animate) intro.animateTo(1f, tween(2380, easing = LinearEasing))
        delay(if (animate) 180L else 280L)
        finish()
    }
    val ink = Color(0xFF030709)
    BoxWithConstraints(Modifier.fillMaxSize().background(ink)
        .clickable(onClickLabel = "Skip intro") { finish() }
        .windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
        val sizeDp = minOf(maxWidth * .79f, maxHeight * .52f, 310.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(sizeDp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val t = intro.value
                    val r = size.minDimension * .41f
                    val bloom = sin(t * 3.14159f)
                    drawCircle(Brush.radialGradient(listOf(Accent.copy(alpha = .14f + .20f * bloom),
                        Color.Transparent), radius = r * 1.25f), r * 1.25f)
                    for (i in 0..2) {
                        val radius = r * (.76f + i * .12f)
                        val fraction = FastOutSlowInEasing.transform(((t - i * .08f) * 1.65f).coerceIn(0f,1f))
                        drawCircle(Accent.copy(alpha = .1f), radius, style = Stroke(1.dp.toPx()))
                        drawArc(if (i == 1) WifiColor.copy(alpha = .55f) else Accent.copy(alpha = .8f),
                            -90f + (if (i == 1) -360f else 360f) * t,
                            fraction * (if (i == 1) -265f else 360f), false,
                            center - Offset(radius, radius), Size(radius * 2, radius * 2),
                            style = Stroke((if (i == 1) 2.dp else 1.dp).toPx(), cap = StrokeCap.Round))
                    }
                    rotate(t * 720f - 90f) {
                        drawArc(Brush.sweepGradient(0f to Color.Transparent, .76f to Color.Transparent,
                            1f to Accent.copy(alpha = .42f * bloom)), -86f, 86f, true,
                            center - Offset(r,r), Size(r*2,r*2))
                        drawCircle(TextPrimary, 3.dp.toPx(), center + Offset(r,0f))
                    }
                }
                Image(painterResource(R.drawable.logo), "NHSpectrum", Modifier.fillMaxSize(.56f)
                    .graphicsLayer {
                        val t = FastOutSlowInEasing.transform((intro.value * 2.8f).coerceAtMost(1f))
                        alpha = .2f + .8f * t
                        scaleX = .68f + .32f * t
                        scaleY = scaleX
                    }.clip(CircleShape))
            }
            Text("NH SPECTRUM", color = TextPrimary, fontSize = 23.sp, letterSpacing = 3.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.graphicsLayer {
                    alpha = ((intro.value - .11f)*4).coerceIn(0f,1f)
                    translationY = (1f-alpha)*14.dp.toPx()
                })
            val messages = listOf("RADAR", "WI-FI SPECTRUM", "GNSS  /  MAP", "HUNTWARE  /  USB", BuildConfig.VERSION_NAME)
            val step by remember { derivedStateOf { (intro.value * messages.size).toInt().coerceAtMost(messages.lastIndex) } }
            Text(">  " + messages[step], fontFamily = FontFamily.Monospace, color = Accent, fontSize = 12.sp,
                letterSpacing = 1.sp, modifier = Modifier.padding(vertical = 12.dp))
            Canvas(Modifier.width(sizeDp * .78f).height(2.dp)) {
                drawRect(Border)
                drawRect(Brush.horizontalGradient(listOf(Accent, WifiColor)), size = size.copy(width = size.width * intro.value))
            }
        }
    }
}
