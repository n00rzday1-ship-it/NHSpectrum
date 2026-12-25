package com.noorzzz.nhspectrum.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noorzzz.nhspectrum.BuildConfig
import com.noorzzz.nhspectrum.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun BootScreen(reducedMotion: Boolean, onFinished: () -> Unit) {
    var entered by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val progress by animateFloatAsState(if (entered) 1f else 0f, tween(1120), label = "Radar sweep")
    fun finish() {
        if (!done) { done = true; onFinished() }
    }
    LaunchedEffect(Unit) {
        entered = true
        delay(if (reducedMotion) 150L else 1260L)
        finish()
    }
    Column(Modifier.fillMaxSize().background(Bg).clickable(onClickLabel = "Skip intro") { finish() },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Canvas(Modifier.size(156.dp)) {
            val fraction = if (reducedMotion) 1f else progress
            val r = size.minDimension * .46f
            for (i in 1..3) {
                val radius = r * i / 3f
                drawCircle(Border, radius, style = Stroke(1.dp.toPx()))
                drawArc(Accent.copy(alpha = .8f - i * .14f), -90f, fraction * 360f, false,
                    Offset(center.x-radius,center.y-radius), Size(radius*2,radius*2),
                    style = Stroke(1.4.dp.toPx(), cap = StrokeCap.Round))
            }
            drawArc(Accent.copy(alpha = .16f * (1 - fraction)), fraction*360f - 154f, 64f, true,
                Offset(center.x-r,center.y-r), Size(r*2,r*2))
            drawCircle(Bg, r * .51f)
            listOf(.25f,.5f,.85f,.42f,.95f,.54f,.28f).forEachIndexed { i, h ->
                val x = center.x + (i-3)*r*.11f
                val y = r * .42f * h * (fraction*2f-i*.12f).coerceIn(.1f,1f)
                drawLine(if (i < 4) Accent else WifiColor, Offset(x,center.y-y), Offset(x,center.y+y),
                    3.dp.toPx(), StrokeCap.Round)
            }
        }
        Text("NHSpectrum", color = TextPrimary, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("RF MONITOR   /   ${BuildConfig.VERSION_NAME}", color = TextDim, fontSize = 11.sp,
            letterSpacing = 1.sp, modifier = Modifier.padding(top = 8.dp))
    }
}
