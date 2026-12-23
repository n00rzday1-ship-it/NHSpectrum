package com.noorzzz.nhspectrum.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
fun BootScreen(onFinished: () -> Unit) {
    var entered by remember { mutableStateOf(false) }
    val progress by animateFloatAsState(if (entered) 1f else 0f, tween(420), label = "Wordmark")
    LaunchedEffect(Unit) {
        entered = true
        delay(540)
        onFinished()
    }
    Column(Modifier.fillMaxSize().background(Bg), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Canvas(Modifier.size(88.dp)) {
            listOf(.2f,.42f,.78f,.48f,.93f,.62f,.26f).forEachIndexed { i, amplitude ->
                val x = size.width * (i+1) / 8f
                val h = center.y * amplitude * progress
                drawLine(if (i < 4) Accent else WifiColor, Offset(x,center.y-h),
                    Offset(x,center.y+h), 6.dp.toPx(), StrokeCap.Round)
            }
        }
        Text("NHSpectrum", color = TextPrimary, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("RADIO DIAGNOSTICS   /   ${BuildConfig.VERSION_NAME}", color = TextDim,
            fontSize = 11.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 8.dp))
    }
}
