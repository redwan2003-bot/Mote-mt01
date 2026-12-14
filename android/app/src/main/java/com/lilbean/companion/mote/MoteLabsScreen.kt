package com.lilbean.companion.mote

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

private val MoteOrange = Color(0xFFFF5A1F)
private val MoteObsidian = Color(0xFF0B0B0D)
private val MoteOat = Color(0xFFF4EFE6)

@Composable
fun MoteLabsScreen(
    onPushPack: (ByteArray, Long) -> Unit = { _, _ -> }
) {
    var pitchPx by remember { mutableIntStateOf(8) }
    var mirrorX by remember { mutableStateOf(true) }
    var selectedTab by remember { mutableIntStateOf(0) }
    val (cols, rows, _) = remember(pitchPx) { MotePackCodec.gridDimensions(pitchPx) }
    val dots = remember(cols, rows) { mutableStateListOf<Boolean>().apply { repeat(cols * rows) { add(false) } } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MoteObsidian)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("MOTE LABS · MT-01", color = MoteOat, style = MaterialTheme.typography.titleLarge)

        TabRow(selectedTabIndex = selectedTab, containerColor = Color(0xFF141518)) {
            listOf("Design", "Draw", "Dope Sheet", "Rituals").forEachIndexed { i, title ->
                Tab(
                    selected = selectedTab == i,
                    onClick = { selectedTab = i },
                    text = { Text(title, color = if (selectedTab == i) MoteOrange else MoteOat) }
                )
            }
        }

        // 240x280 Dot-Matrix Canvas with 39px (R4.5mm) corner radius
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(240f / 280f)
                .clip(RoundedCornerShape(39.dp))
                .background(MoteObsidian)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(cols, rows, mirrorX) {
                        detectTapGestures { offset ->
                            val gx = ((offset.x / size.width) * cols).toInt().coerceIn(0, cols - 1)
                            val gy = ((offset.y / size.height) * rows).toInt().coerceIn(0, rows - 1)
                            val next = !dots[gy * cols + gx]
                            dots[gy * cols + gx] = next
                            if (mirrorX) {
                                val mx = cols - 1 - gx
                                dots[gy * cols + mx] = next
                            }
                        }
                    }
            ) {
                val cellW = size.width / cols
                val cellH = size.height / rows
                val radius = minOf(cellW, cellH) * 0.37f
                for (gy in 0 until rows) {
                    for (gx in 0 until cols) {
                        if (!dots[gy * cols + gx]) continue
                        val cx = gx * cellW + cellW / 2f
                        val cy = gy * cellH + cellH / 2f
                        val logX = gx * pitchPx + pitchPx / 2f
                        val logY = gy * pitchPx + pitchPx / 2f
                        val isAccent = logX > 148f && logY < 95f
                        drawCircle(
                            color = if (isAccent) MoteOrange else MoteOat,
                            radius = radius,
                            center = Offset(cx, cy)
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = mirrorX,
                onClick = { mirrorX = !mirrorX },
                label = { Text("Mirror X") }
            )
            Button(
                onClick = {
                    val packed = MotePackCodec.packMsbFirst(dots.toBooleanArray(), cols, rows)
                    val crc = MotePackCodec.crc32(packed)
                    onPushPack(packed, crc)
                },
                colors = ButtonDefaults.buttonColors(containerColor = MoteOrange)
            ) {
                Text("Sync to MOTE", color = MoteObsidian)
            }
        }
    }
}
