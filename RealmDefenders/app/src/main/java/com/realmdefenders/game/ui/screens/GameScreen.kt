package com.realmdefenders.game.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.realmdefenders.game.engine.*
import com.realmdefenders.game.ui.theme.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.activity.compose.BackHandler
import kotlin.random.Random

@Composable
fun GameScreen(
    difficulty: DifficultyLevel = DifficultyLevel.NORMAL,
    onBackToMenu: () -> Unit,
    vm: GameViewModel = viewModel()
) {
    val snap by vm.state.collectAsStateWithLifecycle()
    var hasInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(difficulty) {
        vm.setDifficulty(difficulty)
        vm.restart()
    }

    BackHandler(enabled = snap.state == GameState.PLAYING) {
        vm.togglePause()
    }

    Box(modifier = Modifier
        .fillMaxSize()
        .background(Color(0xFF0A0E1A))
        .onGloballyPositioned { layoutCoordinates ->
            if (!hasInitialized) {
                val size = layoutCoordinates.size
                if (size.width > 0 && size.height > 0) {
                    vm.onScreenReady(size.width.toFloat(), size.height.toFloat())
                    hasInitialized = true
                }
            }
        }
    ) {

        // ── Game Canvas ───────────────────────────────────────────────────────
        val textMeasurer = rememberTextMeasurer()
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        vm.onTap(Offset(offset.x, offset.y))
                    }
                }
        ) {
            val shake = snap.shakeIntensity
            if (shake > 0f) {
                val dx = (Random.nextFloat() - 0.5f) * shake
                val dy = (Random.nextFloat() - 0.5f) * shake
                drawContext.canvas.translate(dx, dy)
            }

            drawLivingWorld(snap, size, textMeasurer)

            if (shake > 0f) {
                drawContext.canvas.translate(0f, 0f) // reset is handled by Canvas scope but explicit for clarity
            }
        }

        // ── HUD overlay ───────────────────────────────────────────────────────
        GameHUD(
            snap = snap,
            onPause = { vm.togglePause() },
            onSetSpeed = { vm.setSpeed(it) },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // ── Ultimates Bar ─────────────────────────────────────────────────────
        UltimatesBar(
            energy = snap.energy,
            cooldowns = snap.ultimateCooldowns,
            onUse = { vm.useUltimate(it) },
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp)
        )

        // ── Bottom Action Bar ─────────────────────────────────────────────────
        if (snap.state != GameState.DEFEAT && snap.state != GameState.VICTORY) {
            ActionBottomBar(
                snap = snap,
                onSelectType = { vm.selectTowerType(it) },
                onStartWave = { vm.startWave() },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // ── Tower info panel ──────────────────────────────────────────────────
        if (snap.selectedTowerId != null) {
            val tower = snap.towers.find { it.id == snap.selectedTowerId }
            tower?.let {
                TowerInfoPanel(
                    tower = it,
                    gold = snap.gold,
                    onUpgrade = { branch -> vm.upgradeTower(it.id, branch) },
                    onSell = { vm.sellTower(it.id) },
                    onDismiss = { vm.selectTower(null) },
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 80.dp, end = 12.dp)
                )
            }
        }
        
        // ── Floating Texts (Moved to Canvas for performance) ───────────────────
        // (Handled inside drawLivingWorld)

        // ── Pause / Victory / Defeat Overlays ─────────────────────────────────
        if (snap.state == GameState.PAUSED) {
            PauseOverlay(onResume = { vm.togglePause() }, onRestart = { vm.restart() }, onMenu = onBackToMenu)
        }
        AnimatedVisibility(visible = snap.state == GameState.VICTORY, enter = fadeIn() + scaleIn(), exit = fadeOut()) {
            VictoryOverlay(score = snap.score, onRestart = { vm.restart() }, onMenu = onBackToMenu)
        }
        AnimatedVisibility(visible = snap.state == GameState.DEFEAT, enter = fadeIn() + scaleIn(), exit = fadeOut()) {
            DefeatOverlay(score = snap.score, wave = snap.waveNumber, onRestart = { vm.restart() }, onMenu = onBackToMenu)
        }
    }
}

// ── Rendering Functions ───────────────────────────────────────────────────────

fun DrawScope.drawLivingWorld(snap: GameEngine.GameSnapshot, canvasSize: Size, textMeasurer: TextMeasurer) {
    drawGrid(canvasSize)
    // drawTerrainDetails(canvasSize) // Removed visual noise
    drawClouds(snap.dayNightPhase, canvasSize)
    drawPath(snap)

    // Tower Range
    snap.selectedTowerId?.let { id ->
        snap.towers.find { it.id == id }?.let { tower ->
            val color = Color(tower.type.color)
            drawCircle(color = color.copy(alpha = 0.05f), radius = tower.range, center = tower.position)
            drawCircle(
                brush = Brush.radialGradient(0.0f to color.copy(alpha = 0.3f), 1.0f to Color.Transparent, center = tower.position, radius = tower.range),
                radius = tower.range, center = tower.position
            )
            drawCircle(color = color.copy(alpha = 0.5f), radius = tower.range, center = tower.position, style = Stroke(2f))
        }
    }

    snap.towers.forEach { drawTower(it, snap.selectedTowerId == it.id) }
    snap.projectiles.forEach { drawProjectile(it) }
    snap.enemies.forEach { drawEnemy(it) }
    snap.particles.forEach { p ->
        drawCircle(color = Color(p.color).copy(alpha = p.life.coerceIn(0f, 1f)), radius = p.size, center = p.position)
    }

    // ── Optimized Floating Text Rendering ──
    snap.floatingTexts.forEach { ft ->
        val textLayout = textMeasurer.measure(
            text = AnnotatedString(ft.text),
            style = TextStyle(
                color = Color(ft.color).copy(alpha = ft.alpha),
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                shadow = Shadow(Color.Black, Offset(1f, 1f), 2f)
            )
        )
        drawText(textLayout, topLeft = ft.position)
    }

    drawDayNightFilter(snap.dayNightPhase, canvasSize)
}

fun DrawScope.drawClouds(phase: Float, size: Size) {
    repeat(4) { i ->
        val x = (phase * 1500f + i * 400f) % (size.width + 600f) - 300f
        val y = 80f + i * 120f
        drawCircle(Color.White.copy(alpha = 0.04f), 120f, Offset(x, y))
        drawCircle(Color.White.copy(alpha = 0.04f), 80f, Offset(x + 60f, y + 20f))
    }
}

fun DrawScope.drawDayNightFilter(phase: Float, size: Size) {
    // phase 0 (noon) -> 0.5 (midnight) -> 1.0 (noon)
    val intensity = if (phase < 0.5f) phase * 2f else (1f - phase) * 2f
    if (intensity > 0.02f) {
        drawRect(
            color = Color(0xFF1E1B4B).copy(alpha = intensity * 0.45f),
            size = size,
            blendMode = BlendMode.Multiply
        )
    }
}

// (Reuse existing drawGrid, drawPath, drawTower, drawEnemy, drawProjectile from previous v18 implementation...)
// (Adding these back for completeness)

fun DrawScope.drawGrid(canvasSize: Size) {
    val cellSize = 64f; val gridColor = Color(0xFF1A2840)
    var x = 0f; while (x <= canvasSize.width) { drawLine(gridColor, Offset(x, 0f), Offset(x, canvasSize.height), 1f); x += cellSize }
    var y = 0f; while (y <= canvasSize.height) { drawLine(gridColor, Offset(0f, y), Offset(canvasSize.width, y), 1f); y += cellSize }
}

fun DrawScope.drawPath(snap: GameEngine.GameSnapshot) {
    val scaled = snap.scaledPath
    if (scaled.isEmpty()) return
    val pathWidth = 52f
    for (i in 0 until scaled.size - 1) { drawLine(Color(0xFF1C3A5E), scaled[i], scaled[i+1], pathWidth, cap = StrokeCap.Round) }
    for (i in 0 until scaled.size - 1) { drawLine(Color(0xFF2A5A8E).copy(alpha = 0.6f), scaled[i], scaled[i+1], pathWidth - 16f, cap = StrokeCap.Round) }
    drawCircle(Color(0xFF22C55E).copy(alpha = 0.8f), 10f, scaled.first())
    drawCircle(Color(0xFFEF4444).copy(alpha = 0.8f), 10f, scaled.last())
}

fun DrawScope.drawTower(tower: TowerEntity, selected: Boolean) {
    val c = tower.position; val color = Color(tower.type.color)
    val baseSize = 28f
    
    // 1. Draw Base/Pedestal
    drawCircle(Color.Black.copy(alpha = 0.4f), baseSize + 4, Offset(c.x + 3, c.y + 3)) // Shadow
    drawCircle(DarkSlate, baseSize + 2, c) // Outer ring
    drawCircle(SlateGray, baseSize, c)     // Surface
    drawCircle(color.copy(alpha = 0.3f), baseSize - 4, c) // Glow/Energy indicator
    
    // 2. Draw Top-Down Character
    val headRadius = 10f
    val bodyRadius = 16f
    
    // Shoulders/Body
    drawCircle(Color(0xFF2D3748), bodyRadius, c) 
    
    // Specialization visuals
    when (tower.type) {
        TowerType.ARCHER, TowerType.RANGER, TowerType.SNIPER -> {
            // Bow
            drawArc(color, 240f, 60f, false, topLeft = Offset(c.x - 20f, c.y - 20f), size = Size(40f, 40f), style = Stroke(3f))
        }
        TowerType.MAGE, TowerType.INFERNO -> {
            // Staff
            drawLine(color, c, Offset(c.x + 18f, c.y - 12f), strokeWidth = 5f, cap = StrokeCap.Round)
            drawCircle(color, 6f, Offset(c.x + 18f, c.y - 12f)) // Glowing tip
        }
        TowerType.CANNON, TowerType.MORTAR -> {
            // Heavy barrel
            drawRect(Color.DarkGray, topLeft = Offset(c.x - 6f, c.y - 18f), size = Size(12f, 22f))
            drawRect(color, topLeft = Offset(c.x - 4f, c.y - 20f), size = Size(8f, 24f))
        }
        TowerType.FROST -> {
            // Frost aura / Staff
            drawCircle(IceBlue.copy(alpha = 0.4f), 22f, c, style = Stroke(2f))
            drawLine(IceBlue, c, Offset(c.x - 15f, c.y - 15f), strokeWidth = 4f, cap = StrokeCap.Round)
        }
        TowerType.LIGHTNING, TowerType.TESLA -> {
            // Coils
            repeat(3) { i ->
                drawCircle(color.copy(alpha = 0.6f), 8f + i * 4f, c, style = Stroke(2f))
            }
        }
    }
    
    // Head
    drawCircle(Color(0xFFE2E8F0), headRadius, c) // Skin-ish color for top of head
    drawCircle(Color.Black.copy(alpha = 0.5f), headRadius, c, style = Stroke(1f))

    // Level indicators (Small pips on the base)
    repeat(tower.level) { i ->
        val angle = (i * 45f).toDouble() * (Math.PI / 180.0)
        val px = c.x + (baseSize - 4) * Math.cos(angle).toFloat()
        val py = c.y + (baseSize - 4) * Math.sin(angle).toFloat()
        drawCircle(color, 3f, Offset(px, py))
    }

    if (selected) {
        drawCircle(Color.White.copy(alpha = 0.6f), baseSize + 6, c, style = Stroke(3f))
    }
}

fun DrawScope.drawEnemy(enemy: EnemyEntity) {
    val c = enemy.position; val s = enemy.size; val color = Color(enemy.type.color)
    drawCircle(Color.Black.copy(alpha = 0.35f), s * 0.6f, Offset(c.x + 2, c.y + 2))
    drawCircle(color.copy(alpha = 0.9f), s * 0.55f, c)
    if (enemy.slowTimer > 0) drawCircle(Color(0xFF38BDF8).copy(alpha = 0.5f), s * 0.7f, c, style = Stroke(2f))
    val barW = s * 1.4f; val barH = 5f; val barX = c.x - barW / 2f; val barY = c.y - s * 0.75f
    drawRect(Color.Black.copy(alpha = 0.7f), Offset(barX, barY), Size(barW, barH))
    val hpColor = when { enemy.hpPercent > 0.6f -> Color(0xFF22C55E); enemy.hpPercent > 0.3f -> Color(0xFFFBBF24); else -> Color(0xFFEF4444) }
    drawRect(hpColor, Offset(barX, barY), Size(barW * enemy.hpPercent, barH))
}

fun DrawScope.drawProjectile(proj: ProjectileEntity) {
    val color = Color(proj.towerType.color)
    drawCircle(color, 6f, proj.position)
    drawCircle(Color.White.copy(alpha = 0.6f), 3f, proj.position)
}

fun DrawScope.drawTerrainDetails(canvasSize: Size) {
    val random = java.util.Random(42L)
    repeat(40) {
        val px = random.nextFloat() * canvasSize.width; val py = random.nextFloat() * canvasSize.height
        drawCircle(Color(0xFF1E293B).copy(alpha = 0.4f), random.nextFloat() * 4f + 2f, Offset(px, py))
    }
}

// ── Components ───────────────────────────────────────────────────────────────

@Composable
fun UltimatesBar(energy: Float, cooldowns: Map<UltimateType, Float>, onUse: (UltimateType) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(bottom = 100.dp), // Prevent overlap with bottom bar
        horizontalAlignment = Alignment.CenterHorizontally, 
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Energy Meter
        Box(
            modifier = Modifier
                .width(10.dp)
                .height(100.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MidnightBlue)
                .border(1.dp, SlateGray, RoundedCornerShape(5.dp)),
            contentAlignment = Alignment.BottomCenter
        ) {
            val fill = (energy / 100f).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().fillMaxHeight(fill).background(Brush.verticalGradient(listOf(IceBlue, PurpleAccent))))
        }
        Text("MANA", fontSize = 8.sp, color = IceBlue, fontWeight = FontWeight.Bold)
        
        Spacer(Modifier.height(4.dp))

        UltimateType.entries.forEach { type ->
            val cd = cooldowns[type] ?: 0f
            val hasEnergy = energy >= type.cost
            val isReady = cd <= 0f && hasEnergy
            
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (hasEnergy) MidnightBlue.copy(alpha = 0.9f) else Color.Black.copy(0.4f))
                        .border(2.dp, if (isReady) Color(type.color) else if (hasEnergy) SlateGray else Color.Red.copy(0.3f), CircleShape)
                        .clickable(enabled = isReady) { onUse(type) }
                ) {
                    Text(type.emoji, fontSize = 20.sp, modifier = Modifier.alpha(if (isReady) 1f else 0.4f))
                    if (cd > 0f) {
                        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
                        Text("${cd.toInt()}s", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                }
                Text("${type.cost}", fontSize = 9.sp, color = if (hasEnergy) IceBlue else Color.Red.copy(0.7f), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun TowerInfoPanel(tower: TowerEntity, gold: Int, onUpgrade: (TowerType?) -> Unit, onSell: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Card(modifier = modifier.width(180.dp), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MidnightBlue)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tower.type.displayName + " Lvl ${tower.level}", fontWeight = FontWeight.Bold, color = TextPrimary)
            HorizontalDivider(color = SlateGray)
            
            if (tower.level == 2) {
                // Branching UI
                val branchA = if (tower.type == TowerType.ARCHER) TowerType.SNIPER else if (tower.type == TowerType.CANNON) TowerType.MORTAR else null
                val branchB = if (tower.type == TowerType.ARCHER) TowerType.RANGER else if (tower.type == TowerType.CANNON) TowerType.TESLA else null
                
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    branchA?.let { SpecButton(it, gold >= it.cost) { onUpgrade(it) } }
                    branchB?.let { SpecButton(it, gold >= it.cost) { onUpgrade(it) } }
                }
            } else if (tower.canUpgrade()) {
                Button(onClick = { onUpgrade(null) }, modifier = Modifier.fillMaxWidth()) { Text("Upgrade (${tower.upgradeCost}g)") }
            }
            
            Button(onClick = onSell, colors = ButtonDefaults.buttonColors(containerColor = CrimsonDark), modifier = Modifier.fillMaxWidth()) { Text("Sell (${tower.sellValue}g)") }
        }
    }
}

@Composable
fun SpecButton(type: TowerType, canAfford: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(74.dp).clickable(enabled = canAfford) { onClick() }.alpha(if (canAfford) 1f else 0.5f)) {
        Box(modifier = Modifier.size(40.dp).background(DarkSlate, RoundedCornerShape(8.dp)).border(1.dp, GoldAccent, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            Text(type.emoji, fontSize = 22.sp)
        }
        Text(type.displayName, fontSize = 10.sp, maxLines = 1)
        Text("${type.cost}g", fontSize = 10.sp, color = GoldAccent)
    }
}


@Composable
fun GameHUD(snap: GameEngine.GameSnapshot, onPause: () -> Unit, onSetSpeed: (Float) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HudChip("❤️", "${snap.lives}", CrimsonRed)
            HudChip("🌊", "Wave ${snap.waveNumber}", IceBlue)
            HudChip("⭐", "${snap.score}", GoldAccent)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HudChip("💰", "${snap.gold}", GoldAccent)
            SpeedControl(snap.timeMultiplier, onSetSpeed)
            IconButton(onClick = onPause) { Text(if (snap.state == GameState.PAUSED) "▶" else "⏸", color = TextPrimary) }
        }
    }
}

@Composable
fun HudChip(icon: String, label: String, color: Color) {
    Row(Modifier.padding(4.dp).background(DarkSlate, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text(icon); Spacer(Modifier.width(4.dp)); Text(label, color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SpeedControl(current: Float, onSet: (Float) -> Unit) {
    Row(Modifier.background(MidnightBlue, RoundedCornerShape(8.dp))) {
        listOf(1f, 2f, 3f).forEach { s ->
            Text("${s.toInt()}x", modifier = Modifier.clickable { onSet(s) }.padding(8.dp), color = if (current == s) GoldAccent else TextSecondary)
        }
    }
}

@Composable
fun ActionBottomBar(snap: GameEngine.GameSnapshot, onSelectType: (TowerType?) -> Unit, onStartWave: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 12.dp).height(90.dp).background(MidnightBlue.copy(alpha = 0.9f), RoundedCornerShape(20.dp)).border(1.dp, SlateGray, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { 
                Text("NEXT WAVE", fontSize = 10.sp, color = TextSecondary)
                Text("${snap.waveNumber}", fontWeight = FontWeight.Black, fontSize = 18.sp, color = GoldAccent)
            }
            
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                TowerType.entries.take(5).forEach { type ->
                    val sel = snap.selectedTowerType == type
                    val canAfford = snap.gold >= type.cost
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Box(
                            Modifier
                                .size(46.dp)
                                .background(if (sel) GoldAccent else DarkSlate, RoundedCornerShape(10.dp))
                                .border(
                                    width = if (sel) 2.dp else 1.dp,
                                    color = if (sel) Color.White else SlateGray.copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectType(if (sel) null else type) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(type.emoji, fontSize = 22.sp, modifier = Modifier.alpha(if (canAfford) 1f else 0.4f))
                        }
                        Text(
                            text = "${type.cost}g",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (canAfford) GoldAccent else CrimsonDark.copy(alpha = 0.8f),
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
            
            val hasWavesLeft = snap.waveNumber <= snap.totalWaves
            if (hasWavesLeft) {
                Button(
                    onClick = onStartWave,
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (snap.state == GameState.WAVE_PREP) GoldAccent else CrimsonRed),
                    modifier = Modifier.height(50.dp).width(100.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("SPAWN", fontWeight = FontWeight.Black, fontSize = 14.sp)
                }
            } else {
                Text("ENDLESS", color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun PauseOverlay(onResume: () -> Unit, onRestart: () -> Unit, onMenu: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(0.6f)), Alignment.Center) {
        Card(modifier = Modifier.width(260.dp), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MidnightBlue.copy(0.9f))) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("PAUSED", fontSize = 32.sp, fontWeight = FontWeight.Black, color = Color.White)
                OutcomeButton("RESUME", GoldAccent, MidnightBlue, onResume)
                OutcomeButton("RESTART", DarkSlate, Color.White, onRestart)
                OutcomeButton("QUIT", CrimsonDark, Color.White, onMenu)
            }
        }
    }
}

@Composable
fun VictoryOverlay(score: Int, onRestart: () -> Unit, onMenu: () -> Unit) {
    Box(Modifier.fillMaxSize().background(MidnightBlue.copy(0.8f)), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text("VICTORY!", fontSize = 56.sp, fontWeight = FontWeight.Black, color = GoldAccent)
            Text("Final Score: $score", fontSize = 24.sp, color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = onRestart) { Text("PLAY AGAIN") }
                OutlinedButton(onClick = onMenu) { Text("MENU") }
            }
        }
    }
}

@Composable
fun DefeatOverlay(score: Int, wave: Int, onRestart: () -> Unit, onMenu: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xFF2D0A0A).copy(0.85f)), Alignment.Center) {
        Card(modifier = Modifier.width(280.dp), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF1A0505))) {
            Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("DEFEAT", fontSize = 48.sp, fontWeight = FontWeight.Black, color = CrimsonRed)
                Text("Died on Wave $wave", color = Color.Gray)
                OutcomeButton("TRY AGAIN", CrimsonRed, Color.White, onRestart)
                OutcomeButton("BACK TO MENU", Color.DarkGray, Color.White, onMenu)
            }
        }
    }
}

@Composable
private fun OutcomeButton(text: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Button(onClick = onClick, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg), modifier = Modifier.fillMaxWidth().height(46.dp)) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}
