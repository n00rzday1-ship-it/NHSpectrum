package com.noorzzz.nhspectrum.ui.screens

import android.animation.ValueAnimator
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noorzzz.nhspectrum.R
import kotlinx.coroutines.delay

private val BootRed = Color(0xFFFF3244)
private val BootGreen = Color(0xFF46FBA3)

@Composable
fun BootScreen(reducedMotion: Boolean, onFinished: () -> Unit) {
    val animate = !reducedMotion && ValueAnimator.areAnimatorsEnabled()
    val intro = remember { Animatable(if (animate) 0f else 1f) }
    var done by remember { mutableStateOf(false) }
    val finishAction by rememberUpdatedState(onFinished)
    val context = LocalContext.current
    val log = remember {
        val pm = context.packageManager
        fun feature(id: String) = if (pm.hasSystemFeature(id)) "SUPPORTED" else "UNAVAILABLE"
        listOf("ANDROID  /  API ${Build.VERSION.SDK_INT}",
            "WI-FI    /  ${feature(PackageManager.FEATURE_WIFI)}",
            "BLE      /  ${feature(PackageManager.FEATURE_BLUETOOTH_LE)}",
            "GNSS     /  ${feature(PackageManager.FEATURE_LOCATION_GPS)}",
            "USB HOST /  ${feature(PackageManager.FEATURE_USB_HOST)}",
            "NH SPECTRUM  /  OPENING RADAR")
    }
    fun finish() {
        if (done) return
        done = true
        finishAction()
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        if (animate) intro.animateTo(1f, tween(2600, easing = LinearEasing))
        delay(if (animate) 200L else 240L)
        finish()
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF050507))
        .clickable(onClickLabel = "Skip intro") { finish() }
        .windowInsetsPadding(WindowInsets.safeDrawing)) {
        val small = maxHeight < 480.dp
        val diameter = minOf(maxWidth * .66f, maxHeight * .41f, 236.dp)
        Canvas(Modifier.fillMaxSize()) {
            val t = intro.value
            val fade = (1f - t).coerceIn(0f,.45f)
            val line = FastOutSlowInEasing.transform((t * 1.9f).coerceAtMost(1f)) * size.height
            val glow = Brush.horizontalGradient(listOf(Color.Transparent, BootRed, Color.Transparent))
            drawLine(glow, Offset(0f,line), Offset(size.width,line), 13.dp.toPx(), alpha = fade * .13f)
            drawLine(glow, Offset(0f,line), Offset(size.width,line), 1.5.dp.toPx(), alpha = fade * 2f)
        }
        Column(Modifier.align(Alignment.Center).offset(y = if (small) (-8).dp else -maxHeight * .07f),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.logo),
                contentDescription = null,
                modifier = Modifier.size(diameter).graphicsLayer {
                    shape = CircleShape
                    clip = true
                    val t = intro.value
                    val k = when {
                        t < .22f -> .50f + .55f * LinearOutSlowInEasing.transform(t / .22f)
                        t < .34f -> 1.05f - .07f * (t - .22f) / .12f
                        else -> .98f + .02f * ((t - .34f) / .18f).coerceAtMost(1f)
                    }
                    scaleX = k
                    scaleY = k
                    alpha = (.06f + 4.6f * t).coerceAtMost(1f)
                }
            )
            Spacer(Modifier.height(if (small) 6.dp else 12.dp))
            Text(buildAnnotatedString {
                append("NH ")
                withStyle(SpanStyle(color = BootRed)) { append("SPECTRUM") }
            }, color = Color(0xFFF1F0F2), fontSize = if (small) 18.sp else 24.sp, letterSpacing = 4.sp,
                fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, maxLines = 1,
                style = TextStyle(shadow = Shadow(BootRed.copy(alpha = .5f), Offset.Zero, 18f)),
                modifier = Modifier.graphicsLayer {
                    alpha = ((intro.value - .26f)*4).coerceIn(0f,1f)
                    translationY = (1f-alpha)*14.dp.toPx()
                    scaleX = 1f + .16f * (1f-alpha)
                })
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 22.dp, vertical = 16.dp)) {
            if (animate && !small) {
                log.forEachIndexed { i, line ->
                    val delayMs = 240 + i * 400
                    Text(buildAnnotatedString {
                        withStyle(SpanStyle(color = Color(0xFF858991))) { append("[%04d]  ".format(delayMs)) }
                        append(line)
                    }, color = if (line.endsWith("UNAVAILABLE")) Color(0xFFFFCE6D) else BootGreen,
                        fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 16.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.graphicsLayer {
                            alpha = ((intro.value*2600 - delayMs)/135f).coerceIn(0f,1f)
                        })
                }
                Spacer(Modifier.height(14.dp))
            }
            Canvas(Modifier.fillMaxWidth().height(3.dp)) {
                drawRect(Color(0xFF27191D))
                drawRect(Brush.horizontalGradient(listOf(Color(0xFF9B071C), BootRed)),
                    size = Size(size.width * intro.value, size.height))
            }
        }
    }
}
