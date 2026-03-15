package com.realmdefenders.game.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.realmdefenders.game.ui.theme.*
import com.realmdefenders.game.engine.DifficultyLevel

@Composable
fun MainMenuScreen(onPlayClicked: (DifficultyLevel) -> Unit) {
    var selectedDifficulty by remember { mutableStateOf(DifficultyLevel.NORMAL) }

    // Pulsing glow animation
    val infiniteTransition = rememberInfiniteTransition(label = "glow")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f, targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ), label = "glowAlpha"
    )
    val titleScale by infiniteTransition.animateFloat(
        initialValue = 0.97f, targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ), label = "titleScale"
    )

    // Entry animation
    var visible by remember { mutableStateOf(false) }
    val contentAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(1200, easing = EaseOut),
        label = "contentAlpha"
    )
    LaunchedEffect(Unit) { visible = true }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF0D1B3E),
                        Color(0xFF050A18)
                    )
                )
            )
    ) {
        // Background starfield effect
        StarfieldBackground(modifier = Modifier.fillMaxSize())

        // Glowing orb
        Box(
            modifier = Modifier
                .size(300.dp)
                .align(Alignment.Center)
                .offset(y = (-50).dp)
                .alpha(glowAlpha * 0.25f)
                .background(
                    Brush.radialGradient(
                        colors = listOf(GoldAccent, Color.Transparent)
                    ),
                    shape = RoundedCornerShape(50)
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .alpha(contentAlpha),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Crown icon
            Text(
                text = "👑",
                fontSize = 64.sp,
                modifier = Modifier.scale(titleScale)
            )

            Spacer(Modifier.height(8.dp))

            // Title
            Text(
                text = "REALM",
                fontSize = 52.sp,
                fontWeight = FontWeight.Black,
                color = GoldAccent,
                letterSpacing = 8.sp,
                modifier = Modifier.scale(titleScale)
            )
            Text(
                text = "DEFENDERS",
                fontSize = 28.sp,
                fontWeight = FontWeight.Light,
                color = TextSecondary,
                letterSpacing = 12.sp
            )

            Spacer(Modifier.height(4.dp))

            // Divider
            Box(
                Modifier
                    .width(200.dp)
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, GoldAccent, Color.Transparent)
                        )
                    )
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Defend the realm across 10 waves of darkness",
                fontSize = 13.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )

            DifficultySelector(
                selected = selectedDifficulty,
                onSelected = { selectedDifficulty = it }
            )

            Spacer(Modifier.height(32.dp))

            // Play button
            MenuButton(
                text = "⚔️  BEGIN CAMPAIGN",
                primary = true,
                onClick = { onPlayClicked(selectedDifficulty) }
            )

            Spacer(Modifier.height(16.dp))

            // Tower preview row
            TowerPreviewRow()

            Spacer(Modifier.height(24.dp))

            Text(
                text = "v1.0  •  Offline Mode",
                fontSize = 11.sp,
                color = TextSecondary.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
fun MenuButton(text: String, primary: Boolean, onClick: () -> Unit) {
    val scale = remember { Animatable(1f) }
    val coroutineScope = rememberCoroutineScope()

    Button(
        onClick = {
            coroutineScope.launch {
                scale.animateTo(0.93f, animationSpec = tween(80))
                scale.animateTo(1f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy))
            }
            onClick()
        },
        shape = RoundedCornerShape(12.dp),
        colors = if (primary) ButtonDefaults.buttonColors(
            containerColor = GoldAccent,
            contentColor = DeepNavy
        ) else ButtonDefaults.buttonColors(
            containerColor = DarkSlate,
            contentColor = TextPrimary
        ),
        modifier = Modifier
            .width(260.dp)
            .height(52.dp)
            .scale(scale.value)
            .border(
                width = if (primary) 0.dp else 1.dp,
                color = if (primary) Color.Transparent else SlateGray,
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 1.sp)
    }
}

@Composable
fun TowerPreviewRow() {
    val towers = listOf(
        "🏹" to "Archer",
        "🔮" to "Mage",
        "💣" to "Cannon",
        "❄️" to "Frost",
        "⚡" to "Lightning"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        towers.forEach { (emoji, name) ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            DarkSlate,
                            RoundedCornerShape(12.dp)
                        )
                        .border(1.dp, SlateGray, RoundedCornerShape(12.dp))
                ) {
                    Text(emoji, fontSize = 22.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text(name, fontSize = 9.sp, color = TextSecondary)
            }
        }
    }
}

@Composable
fun StarfieldBackground(modifier: Modifier = Modifier) {
    // Simple static stars using text composables
    Box(modifier = modifier) {
        val stars = remember {
            List(60) { Triple(
                (5..95).random().toFloat() / 100f,
                (5..95).random().toFloat() / 100f,
                (6..14).random().toFloat()
            )}
        }
        val infiniteTransition = rememberInfiniteTransition(label = "stars")
        stars.forEachIndexed { i, (x, y, size) ->
            val alpha by infiniteTransition.animateFloat(
                initialValue = 0.2f,
                targetValue = 0.7f,
                animationSpec = infiniteRepeatable(
                    animation = tween((1500 + i * 80) % 3000 + 800, easing = EaseInOutSine),
                    repeatMode = RepeatMode.Reverse
                ), label = "star$i"
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .wrapContentSize(Alignment.TopStart)
                    .offset(
                        x = (x * 1000).dp,
                        y = (y * 600).dp
                    )
                    .size((size / 10f).dp)
                    .alpha(alpha)
                    .background(Color.White, RoundedCornerShape(50))
            )
        }
    }
}
@Composable
fun DifficultySelector(selected: DifficultyLevel, onSelected: (DifficultyLevel) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DifficultyLevel.entries.forEach { level ->
            val isSelected = selected == level
            Box(
                modifier = Modifier
                    .width(76.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) Color(level.color).copy(0.2f) else DarkSlate)
                    .border(
                        1.dp,
                        if (isSelected) Color(level.color) else SlateGray.copy(0.5f),
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { onSelected(level) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    level.displayName.uppercase(),
                    fontSize = 11.sp,
                    fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium,
                    color = if (isSelected) Color(level.color) else TextSecondary
                )
            }
        }
    }
}
