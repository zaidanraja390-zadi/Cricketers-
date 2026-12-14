package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AppLaunchSplash(
    isDataReady: Boolean,
    onSplashFinished: () -> Unit
) {
    val logoScale = remember { Animatable(0.35f) }
    val logoAlpha = remember { Animatable(0f) }
    val logoRotation = remember { Animatable(-14f) }
    val pulseRadius = remember { Animatable(0f) }
    val pulseAlpha = remember { Animatable(0.85f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetY = remember { Animatable(28f) }
    val lineProgress = remember { Animatable(0f) }
    var minAnimationElapsed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        launch {
            logoAlpha.animateTo(1f, tween(280))
        }
        launch {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            logoRotation.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            delay(140)
            launch { pulseRadius.animateTo(1f, tween(850, easing = FastOutSlowInEasing)) }
            launch { pulseAlpha.animateTo(0f, tween(850, easing = FastOutSlowInEasing)) }
        }
        launch {
            delay(260)
            launch { titleAlpha.animateTo(1f, tween(380)) }
            launch {
                titleOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
            delay(120)
            lineProgress.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        }
        delay(1250)
        minAnimationElapsed = true
    }

    LaunchedEffect(isDataReady, minAnimationElapsed) {
        if (isDataReady && minAnimationElapsed) {
            onSplashFinished()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF0E4A2D),
                        Color(0xFF062415),
                        Color(0xFF03100A)
                    )
                )
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        // Expanding stadium pulse rings behind the crest
        Canvas(modifier = Modifier.size(320.dp)) {
            val baseRadius = size.minDimension * 0.24f
            val expand = pulseRadius.value * (size.minDimension * 0.26f)
            if (pulseAlpha.value > 0.01f) {
                drawCircle(
                    color = Color(0xFF53FF1A).copy(alpha = pulseAlpha.value * 0.55f),
                    radius = baseRadius + expand,
                    style = Stroke(width = 4.dp.toPx())
                )
                drawCircle(
                    color = Color(0xFFFFC107).copy(alpha = pulseAlpha.value * 0.35f),
                    radius = baseRadius + expand * 0.65f,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(144.dp)
                    .scale(logoScale.value)
                    .graphicsLayer {
                        alpha = logoAlpha.value
                        rotationZ = logoRotation.value
                    }
                    .clip(CircleShape)
                    .background(Color(0xFFFDFDFD))
                    .border(3.dp, Color(0xFF53FF1A), CircleShape)
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.app_icon_cricketers),
                    contentDescription = "Cricketers Logo",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .alpha(titleAlpha.value)
                    .graphicsLayer { translationY = titleOffsetY.value }
            ) {
                Text(
                    text = "CRICKETERS",
                    style = MaterialTheme.typography.displayMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .width((160 * lineProgress.value).dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF53FF1A), Color(0xFFFFC107))
                            )
                        )
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "TEAMS • MATCHMAKING • LIVE SCORING",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    letterSpacing = 1.6.sp
                )
            }
        }
    }
}
