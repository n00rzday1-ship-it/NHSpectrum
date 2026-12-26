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
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noorzzz.nhspectrum.BuildConfig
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
            Emblem(Modifier.size(diameter).graphicsLayer {
                val t = intro.value
                val k = when {
                    t < .22f -> .50f + .55f * LinearOutSlowInEasing.transform(t / .22f)
                    t < .34f -> 1.05f - .07f * (t - .22f) / .12f
                    else -> .98f + .02f * ((t - .34f) / .18f).coerceAtMost(1f)
                }
                scaleX = k
                scaleY = k
                alpha = (.06f + 4.6f * t).coerceAtMost(1f)
            })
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
            Row(Modifier.padding(top = 8.dp).graphicsLayer {
                alpha = ((intro.value - .47f)*5).coerceIn(0f,1f)
            }, verticalAlignment = Alignment.CenterVertically) {
                VersionRule(false)
                Text("  V.${BuildConfig.VERSION_NAME}  ", fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp, color = Color(0xFFD1CAD0), letterSpacing = 3.sp)
                VersionRule(true)
            }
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

@Composable
private fun VersionRule(reverse: Boolean) {
    Canvas(Modifier.size(54.dp,8.dp)) {
        val e = if (reverse) 0f else size.width
        drawLine(Brush.horizontalGradient(listOf(Color.Transparent,Color.Gray,Color.Transparent)),
            Offset(0f,center.y),Offset(size.width,center.y),1.dp.toPx())
        rotate(45f, Offset(e,center.y)) {
            drawRect(BootRed, Offset(e-2.dp.toPx(),center.y-2.dp.toPx()), Size(4.dp.toPx(),4.dp.toPx()))
        }
    }
}

// Reuse the 300 × 300 coordinates of the supplied NH SVG at any screen density.
@Composable
private fun Emblem(modifier: Modifier) {
    Canvas(modifier) {
        val unit = size.minDimension / 300f
        scale(unit, unit, Offset.Zero) {
            val origin = Offset(150f,150f)
            val silver = Brush.linearGradient(listOf(Color(0xFFF2F2F2),Color(0xFFBBBBBB),
                Color(0xFF707070),Color(0xFF393939)), Offset(85f,60f), Offset(225f,240f))
            val dark = Brush.verticalGradient(listOf(Color(0xFF8A8A8A),Color(0xFF2A2A2A)), 68f,232f)
            val red = Brush.linearGradient(listOf(Color(0xFFFF4A5A),BootRed,Color(0xFF920016)),
                Offset(82f,42f), Offset(224f,252f))
            drawCircle(Brush.radialGradient(listOf(BootRed.copy(alpha = .19f), Color.Transparent),
                origin, 164f), 164f, origin)
            drawCircle(Color(0xFF2B2427),110f,origin,style = Stroke(1f))
            fun arc(brush: Brush, start: Float, width: Float, opacity: Float) =
                drawArc(brush,start,169f,false, Offset(28f,28f), Size(244f,244f),
                    alpha = opacity, style = Stroke(width))
            arc(silver, -90f, 3f, 1f)
            arc(red, 79f, 18f, .06f)
            arc(red, 79f, 9f, .18f)
            arc(red, 79f, 4f, 1f)
            repeat(4) { i ->
                rotate(i*90f, origin) {
                    drawLine(Color.White,Offset(150f,6f),Offset(150f,26f),1f)
                    drawRect(Color.White,Offset(147f,3f),Size(6f,4f),style=Stroke(.8f))
                }
            }
            for (x in listOf(118f,182f)) {
                drawLine(Color.Gray,Offset(x,30f),Offset(x,55f))
                drawLine(Color.Gray,Offset(x,55f),Offset(if (x < 150) 128f else 172f,65f))
                drawCircle(BootRed,3f,Offset(x,30f))
                drawCircle(Color.White,1.3f,Offset(x,30f))
            }
            fun bar(x: Float, width: Float, shift: Float, paint: Brush) {
                drawPath(Path().apply {
                    moveTo(x,68f)
                    lineTo(x+width,68f)
                    lineTo(x+width+shift,232f)
                    lineTo(x+shift,232f)
                    close()
                },paint)
            }
            bar(72f,20f,0f,silver)
            bar(72f,20f,86f,dark)
            bar(178f,20f,0f,silver)
            bar(96f,10f,86f,red)
            bar(198f,20f,0f,silver)
            bar(238f,20f,0f,silver)
            drawRect(dark,Offset(198f,138f),Size(60f,20f))
            drawRect(BootRed,Offset(203f,180f),Size(10f,45f))
            for (x in listOf(82f,188f,248f)) for (y in listOf(100f,115f)) {
                drawCircle(Color(0xFF1A1A1A),1.5f,Offset(x,y))
            }
        }
    }
}
