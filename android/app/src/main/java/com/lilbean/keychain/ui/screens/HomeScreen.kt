package com.lilbean.keychain.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lilbean.keychain.ble.AppUiState
import com.lilbean.keychain.core.model.BeanMood
import com.lilbean.keychain.core.model.ConnectionState
import com.lilbean.keychain.core.model.GotchaComboConfig
import com.lilbean.keychain.core.model.GotchaExpression
import com.lilbean.keychain.core.model.GotchaPack
import com.lilbean.keychain.core.model.GotchaShader
import com.lilbean.keychain.core.video.ExtractedOledClip
import com.lilbean.keychain.core.video.OledMediaExtractor
import com.lilbean.keychain.core.video.OledVideoCodec
import com.lilbean.keychain.ui.components.ChassisTab
import com.lilbean.keychain.ui.components.DeerflowBentoTile
import com.lilbean.keychain.ui.components.DeerflowMatrixSwitchRow
import com.lilbean.keychain.ui.components.FlipUpSafetyGuardPanel
import com.lilbean.keychain.ui.components.HapticRotaryDial
import com.lilbean.keychain.ui.components.LilBeanPrimaryButton
import com.lilbean.keychain.ui.components.LilBeanSecondaryButton
import com.lilbean.keychain.ui.components.PianoKeyTabStrip
import com.lilbean.keychain.ui.components.RecessedDotMatrixOledDisplay
import com.lilbean.keychain.ui.components.SpeckledChassisContainer
import com.lilbean.keychain.ui.components.TactileHardwareButton
import com.lilbean.keychain.ui.components.openAppSettings
import com.lilbean.keychain.ui.components.openBluetoothSettings
import com.lilbean.keychain.ui.theme.LilBeanColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.random.Random

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    uiState: AppUiState,
    onOpenPairing: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFirmwareUpdate: () -> Unit,
    onPingFind: () -> Unit,
    onSelectMood: (BeanMood) -> Unit,
    onPauseMinutes: (Long) -> Unit,
    onPauseUntilResumed: () -> Unit,
    onResumeAlerts: () -> Unit,
    onRequestPermissions: () -> Unit,
    onSendHeartbeat: () -> Unit = {},
    onSetNightlight: (Boolean) -> Unit = {},
    onSetLoveNote: (Int, String) -> Unit = { _, _ -> },
    onSetDecisionChoices: (List<String>) -> Unit = {},
    onSaveFinderPhone: (String) -> Unit = {},
    onToggleFeature: (String, Boolean) -> Unit = { _, _ -> },
    onTestAlert: () -> Unit = {},
    onToggleReducedMotion: (Boolean) -> Unit = {},
    onForgetDevice: () -> Unit = {},
    onToggleObsidianSkin: (Boolean) -> Unit = {},
    onSelectGotchaExpression: (GotchaExpression, Boolean) -> Unit = { _, _ -> },
    onSelectGotchaShader: (GotchaShader) -> Unit = {},
    onSelectGotchaPack: (GotchaPack) -> Unit = {},
    onSyncGotchaCombo: (GotchaComboConfig, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onSyncServerTracker: (String, String, String, Int, String) -> Unit = { _, _, _, _, _ -> },
    onToggleServerMonitor: (Boolean) -> Unit = {},
    onStreamVideoFrame: (ByteArray) -> Unit = {},
    onStopVideoStream: () -> Unit = {},
) {
    val context = LocalContext.current
    val uiScope = rememberCoroutineScope()
    val obsidianSkin = uiState.persisted.obsidianNightSkin
    val toggles = uiState.persisted.featureToggles
    val isConnected = uiState.connectionState == ConnectionState.CONNECTED

    var activeTab by rememberSaveable { mutableStateOf(ChassisTab.HOME) }
    var studioProMode by rememberSaveable { mutableStateOf(false) }
    var rotaryMode by rememberSaveable { mutableStateOf("SPINNER") } // SPINNER, NOTES, MOOD
    val selectedMood = BeanMood.LOVE
    var selectedGotchaExpr by remember(uiState.effectiveGotchaExpression) {
        mutableStateOf(uiState.effectiveGotchaExpression)
    }
    var selectedShader by remember(uiState.effectiveGotchaShader) {
        mutableStateOf(uiState.effectiveGotchaShader)
    }
    var selectedPack by remember(uiState.effectiveGotchaPack) {
        mutableStateOf(uiState.effectiveGotchaPack)
    }

    // #3 Combo Sequencer state (Slot 0 = Heartbeat, Slot 1 = Greeting)
    var activeComboSlot by rememberSaveable { mutableIntStateOf(0) }
    var hbCombo by remember(uiState.persisted.heartbeatComboSerialized) {
        mutableStateOf(GotchaComboConfig.deserialize(0, uiState.persisted.heartbeatComboSerialized))
    }
    var grCombo by remember(uiState.persisted.greetingComboSerialized) {
        mutableStateOf(GotchaComboConfig.deserialize(1, uiState.persisted.greetingComboSerialized))
    }
    val editingCombo = if (activeComboSlot == 0) hbCombo else grCombo
    var armedStepIdx by remember { mutableStateOf<Int?>(null) }

    // Non-blocking local OLED Combo Preview player
    var previewTriggerId by remember { mutableIntStateOf(0) }
    var previewPlaying by remember { mutableStateOf(false) }
    var previewExpr by remember { mutableStateOf(GotchaExpression.GOTCHA_ZERO) }
    var previewShaderOverride by remember { mutableIntStateOf(0xFF) }

    LaunchedEffect(previewTriggerId) {
        if (previewTriggerId > 0) {
            val comboToPlay = if (activeComboSlot == 0) hbCombo else grCombo
            previewPlaying = true
            previewShaderOverride = comboToPlay.shaderOverride
            val stepDelayMs = (comboToPlay.stepDuration100ms.coerceIn(3, 15) * 100L)
            for (step in comboToPlay.steps) {
                previewExpr = step
                delay(stepDelayMs)
            }
            previewPlaying = false
            previewShaderOverride = 0xFF
        }
    }

    val displayedExpr = if (previewPlaying) previewExpr else selectedGotchaExpr
    val displayedShader = if (previewPlaying && previewShaderOverride in 0..2) {
        GotchaShader.fromCode(previewShaderOverride)
    } else {
        selectedShader
    }

    var nightlightOn by remember { mutableStateOf(false) }
    var heartbeatPulseCounter by remember { mutableIntStateOf(0) }
    var wifiStudioMode by remember { mutableStateOf(false) }
    var safetyGuardOpen by remember { mutableStateOf(false) }

    // Universal 128x64 1-Bit OLED Video / GIF Player state
    var loadedVideoClip by remember { mutableStateOf<ExtractedOledClip?>(null) }
    var videoPlaying by remember { mutableStateOf(false) }
    var videoInvert by rememberSaveable { mutableStateOf(false) }
    var videoFrameIdx by remember { mutableIntStateOf(0) }
    var videoLoadingMsg by remember { mutableStateOf<String?>(null) }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            videoPlaying = false
            videoLoadingMsg = "DITHERING TO 128×64 1-BIT..."
            val inv = videoInvert
            uiScope.launch {
                val fileName = withContext(Dispatchers.IO) {
                    var name: String? = null
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (col >= 0 && cursor.moveToFirst()) {
                            name = cursor.getString(col)
                        }
                    }
                    name
                }
                val extracted = withContext(Dispatchers.IO) {
                    OledMediaExtractor.loadFromUri(context, uri, fileName, invert = inv)
                }
                extracted.onSuccess { clip ->
                    loadedVideoClip = clip
                    videoFrameIdx = 0
                    videoLoadingMsg = null
                    videoPlaying = true
                }.onFailure { err ->
                    videoLoadingMsg = "ERR: ${err.message ?: "Decode failed"}"
                }
            }
        }
    }

    LaunchedEffect(videoPlaying, loadedVideoClip) {
        val clip = loadedVideoClip
        if (videoPlaying && clip != null && clip.framesXbm.isNotEmpty()) {
            while (videoPlaying) {
                val frame = clip.framesXbm[videoFrameIdx % clip.framesXbm.size]
                onStreamVideoFrame(frame)
                delay(clip.frameDelayMs.coerceAtLeast(65L))
                videoFrameIdx = (videoFrameIdx + 1) % clip.framesXbm.size
            }
        }
    }

    val activeVideoFrame = loadedVideoClip?.let { clip ->
        if (videoPlaying && clip.framesXbm.isNotEmpty()) {
            clip.framesXbm[videoFrameIdx % clip.framesXbm.size]
        } else {
            null
        }
    }

    // Auto-off local UI state after 22s when Nightlight flood is activated
    LaunchedEffect(nightlightOn) {
        if (nightlightOn) {
            delay(22_000L)
            nightlightOn = false
        }
    }

    // Auto-close translucent red safety guard after 8s if left open
    LaunchedEffect(safetyGuardOpen) {
        if (safetyGuardOpen) {
            delay(8_000L)
            safetyGuardOpen = false
        }
    }

    // Rotary Spinner state
    var decisionChoicesText by rememberSaveable {
        mutableStateOf("Pizza, Boba, Coffee, Movie, Cuddles")
    }
    val parsedChoices = remember(decisionChoicesText) {
        decisionChoicesText.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf("PIZZA", "BOBA", "COFFEE", "MOVIE") }
    }
    var selectedChoiceIdx by remember { mutableIntStateOf(1.coerceAtMost(parsedChoices.lastIndex)) }
    var rotaryAngleDeg by remember { mutableFloatStateOf(72f) }

    // Dialog states
    var showLoveNoteDialog by remember { mutableStateOf(false) }
    var noteIndex by remember(uiState.persisted.lastLoveNoteSlot) {
        mutableIntStateOf(uiState.persisted.lastLoveNoteSlot)
    }
    var noteText by remember { mutableStateOf("") }
    var showDecisionDialog by remember { mutableStateOf(false) }
    var showPauseDialog by remember { mutableStateOf(false) }
    var showUnpairConfirm by remember { mutableStateOf(false) }

    val chassisBg = if (obsidianSkin) LilBeanColors.MatteObsidian else LilBeanColors.CeramicStone

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(chassisBg),
    ) {
        // 1. TOP ZONE: Recessed Dot-Matrix OLED Window
        RecessedDotMatrixOledDisplay(
            activeTab = activeTab,
            connectionState = uiState.connectionState,
            mood = selectedMood,
            gotchaExpression = displayedExpr,
            gotchaShader = displayedShader,
            rotaryMode = rotaryMode,
            comboPreviewActive = previewPlaying,
            activeVideoFrameXbm = activeVideoFrame,
            activeVideoTitle = loadedVideoClip?.title,
            batteryPct = uiState.effectiveBatteryPercentage,
            batteryMv = uiState.effectiveBatteryMv,
            finderPhone = uiState.persisted.customFinderPhone,
            sosArmed = toggles.emergencySos,
            nightlightActive = nightlightOn,
            heartbeatPulseTrigger = heartbeatPulseCounter,
            rotaryAngleDeg = rotaryAngleDeg,
            activeSpinnerChoice = parsedChoices.getOrElse(selectedChoiceIdx % parsedChoices.size) { "BOBA" },
            wifiStudioMode = wifiStudioMode,
            obsidianSkin = obsidianSkin,
            reducedMotion = uiState.reducedMotionEnabled,
            onToggleSkin = { onToggleObsidianSkin(!obsidianSkin) },
            onMascotTap = {
                val packList = selectedPack.expressions
                val curIdx = packList.indexOf(selectedGotchaExpr)
                val nextExpr = if (curIdx >= 0) packList[(curIdx + 1) % packList.size] else packList.first()
                selectedGotchaExpr = nextExpr
                onSelectGotchaExpression(nextExpr, false)
            },
            onMascotDoubleTap = {
                if (isConnected && toggles.heartbeatSync) {
                    heartbeatPulseCounter++
                    onSendHeartbeat()
                }
            },
            onMascotLongPress = {
                if (isConnected && toggles.nightlight) {
                    val next = !nightlightOn
                    nightlightOn = next
                    onSetNightlight(next)
                }
            },
        )

        // 2. CENTER SEAM: 4 Flush Physical Piano Keys + Ribbed Metallic Divider
        PianoKeyTabStrip(
            activeTab = activeTab,
            obsidianSkin = obsidianSkin,
            onSelectTab = { tab -> activeTab = tab },
        )

        // 3. BOTTOM ZONE: Speckled Ceramic Stone / Matte Obsidian Hardware Chassis
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            SpeckledChassisContainer(
                obsidianSkin = obsidianSkin,
                badgeText = if (obsidianSkin) "LB-01 • NIGHT" else "LB-01 • TATAI",
                modifier = Modifier.fillMaxWidth(),
            ) {
                // Compact Permissions Alert Bar if needed
                val perms = uiState.permissions
                if (!perms.bluetoothEnabled || !perms.scanGranted || !perms.connectGranted || !perms.notificationsGranted) {
                    DeerflowBentoTile(accentBorder = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "● ACTION NEEDED",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LilBeanColors.SignalCoral,
                                )
                                Text(
                                    text = if (!perms.bluetoothEnabled) {
                                        "Bluetooth is off — enable to link Lil Bean."
                                    } else {
                                        "Grant BLE & Notification permissions for live sync."
                                    },
                                    fontSize = 12.sp,
                                    color = LilBeanColors.OledPhosphorWhite,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = LilBeanColors.WarmCoralRose,
                                modifier = Modifier.clickable {
                                    if (!perms.bluetoothEnabled) {
                                        openBluetoothSettings(context)
                                    } else if (!perms.scanGranted || !perms.connectGranted || !perms.notificationsGranted) {
                                        onRequestPermissions()
                                    } else {
                                        openAppSettings(context)
                                    }
                                },
                            ) {
                                Text(
                                    text = if (!perms.bluetoothEnabled) "ENABLE BT" else "GRANT",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                when (activeTab) {
                    ChassisTab.HOME -> {
                        if (!uiState.persisted.isPaired) {
                            // Unpaired Onboarding Inset Module
                            DeerflowBentoTile(accentBorder = true) {
                                Text(
                                    text = "00 // NO KEYCHAIN BONDED",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LilBeanColors.WarmCoralRose,
                                )
                                Text(
                                    text = "Tap Lil Bean 4 times rapidly (within 1.8s) to open the 60s Bluetooth Secure Pairing window, then pair below.",
                                    fontSize = 13.sp,
                                    color = LilBeanColors.OledPhosphorWhite,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                TactileHardwareButton(
                                    text = "PAIR LIL BEAN",
                                    iconText = "⚡",
                                    obsidianSkin = obsidianSkin,
                                    onClick = onOpenPairing,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            // 2-Column DeerFlow Bento Tiles: Love Note + Nightlight Flood
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                // 04 LOVE NOTE Tile
                                DeerflowBentoTile(
                                    modifier = Modifier.weight(1f),
                                    onClick = { showLoveNoteDialog = true },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "LOVE NOTE",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            color = LilBeanColors.OledPhosphorMuted,
                                        )
                                        Text(
                                            text = "%02d/20".format(uiState.persisted.lastLoveNoteSlot + 1),
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = LilBeanColors.WarmCoralRose,
                                        )
                                    }
                                    Text(
                                        text = "♥",
                                        fontSize = 22.sp,
                                        color = LilBeanColors.WarmCoralRose,
                                    )
                                    Text(
                                        text = "\"${uiState.persisted.lastLoveNotePreview}\"",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LilBeanColors.OledPhosphorWhite,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                // 06 NIGHTLIGHT Tile
                                DeerflowBentoTile(
                                    modifier = Modifier.weight(1f),
                                    accentBorder = nightlightOn,
                                    onClick = {
                                        if (isConnected && toggles.nightlight) {
                                            val next = !nightlightOn
                                            nightlightOn = next
                                            onSetNightlight(next)
                                        }
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "NIGHTLIGHT",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            color = LilBeanColors.OledPhosphorMuted,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (nightlightOn) Color.White else Color(0xFF434652)),
                                        )
                                    }
                                    Text(
                                        text = if (nightlightOn) "☀" else "☼",
                                        fontSize = 22.sp,
                                        color = if (nightlightOn) Color.White else LilBeanColors.OledPhosphorWhite,
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (nightlightOn) LilBeanColors.SignalCoral else Color(0xFF252730),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = if (nightlightOn) "ACTIVE • 22S" else "22S FLOOD",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }

                            // Centerpiece Tactile Raised SEND HEART ♥ Button
                            TactileHardwareButton(
                                text = if (toggles.heartbeatSync) "SEND HEART" else "HEARTBEAT OFF",
                                iconText = "♥",
                                obsidianSkin = obsidianSkin,
                                enabled = isConnected && toggles.heartbeatSync,
                                accentIconColor = LilBeanColors.WarmCoralRose,
                                onClick = {
                                    heartbeatPulseCounter++
                                    onSendHeartbeat()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )

                            // Secondary Quick Tactile Strip: PING BEAN + MUTE ALERTS
                            val pauseUntil = uiState.persisted.pauseUntilEpochMs
                            val isPaused = pauseUntil != null && System.currentTimeMillis() < pauseUntil
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TactileHardwareButton(
                                    text = "PING BEAN",
                                    iconText = "🔔",
                                    obsidianSkin = obsidianSkin,
                                    enabled = isConnected,
                                    onClick = onPingFind,
                                    modifier = Modifier.weight(1f),
                                )
                                TactileHardwareButton(
                                    text = if (isPaused) "RESUME" else "SNOOZE",
                                    iconText = if (isPaused) "🔊" else "🔕",
                                    obsidianSkin = obsidianSkin,
                                    onClick = {
                                        if (isPaused) onResumeAlerts() else showPauseDialog = true
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    ChassisTab.PLAY -> {
                        // 3-Mode Contextual Smart-Surface Selector (SPINNER / NOTES / MOOD)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf("SPINNER", "NOTES", "MOOD").forEach { mode ->
                                val active = rotaryMode == mode
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (active) LilBeanColors.WarmCoralRose else LilBeanColors.DeerflowTile,
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) LilBeanColors.WarmCoralRose else LilBeanColors.DeerflowTileBorder,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { rotaryMode = mode },
                                ) {
                                    Text(
                                        text = mode,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) Color.White else LilBeanColors.OledPhosphorMuted,
                                        modifier = Modifier.padding(vertical = 7.dp),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    )
                                }
                            }
                        }

                        val dialChoices = when (rotaryMode) {
                            "NOTES" -> (1..6).map { "NOTE %02d".format(it) }
                            "MOOD" -> GotchaExpression.entries.map { it.shortLabel }
                            else -> parsedChoices
                        }
                        val dialIdx = when (rotaryMode) {
                            "NOTES" -> noteIndex % 6
                            "MOOD" -> selectedGotchaExpr.id
                            else -> selectedChoiceIdx
                        }

                        // Full-size Option 02 Haptic Rotary Knob Dial (Scrubs all 20 Gotcha faces in MOOD mode!)
                        HapticRotaryDial(
                            choices = dialChoices,
                            selectedIndex = dialIdx,
                            angleDeg = rotaryAngleDeg,
                            obsidianSkin = obsidianSkin,
                            onAngleChanged = { deg, idx ->
                                rotaryAngleDeg = deg
                                when (rotaryMode) {
                                    "NOTES" -> noteIndex = idx
                                    "MOOD" -> {
                                        val expr = GotchaExpression.fromId(idx % GotchaExpression.entries.size)
                                        if (expr != selectedGotchaExpr) {
                                            selectedGotchaExpr = expr
                                            // Live-only BLE preview during drag so NVS Flash never wears out!
                                            onSelectGotchaExpression(expr, true)
                                        }
                                    }
                                    else -> selectedChoiceIdx = idx
                                }
                            },
                            onTapSpin = {
                                when (rotaryMode) {
                                    "NOTES" -> showLoveNoteDialog = true
                                    "MOOD" -> {
                                        onSelectGotchaExpression(selectedGotchaExpr, false)
                                        if (!isConnected) onSelectMood(BeanMood.HAPPY)
                                    }
                                    else -> {
                                        val nextIdx = Random.nextInt(parsedChoices.size)
                                        selectedChoiceIdx = nextIdx
                                        rotaryAngleDeg = (rotaryAngleDeg + 180f + nextIdx * 45f) % 360f
                                    }
                                }
                            },
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TactileHardwareButton(
                                text = "EDIT CHOICES",
                                iconText = "🎲",
                                obsidianSkin = obsidianSkin,
                                onClick = { showDecisionDialog = true },
                                modifier = Modifier.weight(1f),
                            )
                            TactileHardwareButton(
                                text = "WRITE NOTE",
                                iconText = "💌",
                                obsidianSkin = obsidianSkin,
                                onClick = { showLoveNoteDialog = true },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    ChassisTab.STUDIO -> {
                        DeerflowBentoTile {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        text = "STUDIO MODE",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LilBeanColors.WarmCoralRose,
                                    )
                                    Text(
                                        text = if (studioProMode) "Pro Engineering View" else "Simple Gift View (Tatai)",
                                        fontSize = 11.sp,
                                        color = LilBeanColors.OledPhosphorMuted,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(false to "SIMPLE ♥", true to "PRO ⚙").forEach { (isPro, lbl) ->
                                        val sel = (studioProMode == isPro)
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = if (sel) LilBeanColors.WarmCoralRose else Color(0xFF23252E),
                                            modifier = Modifier.clickable { studioProMode = isPro },
                                        ) {
                                            Text(
                                                text = lbl,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (sel) Color.White else LilBeanColors.OledPhosphorMuted,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 08 PERSONALITY PACKS (#1) + OLED SHADER ENGINE (#4)
                        DeerflowBentoTile {
                            Text(
                                text = "08 // PERSONALITY PACK & OLED SHADER",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = LilBeanColors.WarmCoralRose,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                GotchaPack.entries.forEach { pack ->
                                    val active = selectedPack == pack
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (active) LilBeanColors.WarmCoralRose else Color(0xFF23252E),
                                        border = BorderStroke(
                                            1.dp,
                                            if (active) LilBeanColors.WarmCoralRose else Color(0xFF363945),
                                        ),
                                        modifier = Modifier.clickable {
                                            selectedPack = pack
                                            if (pack != GotchaPack.ALL && selectedGotchaExpr !in pack.expressions) {
                                                selectedGotchaExpr = pack.expressions.first()
                                            }
                                            onSelectGotchaPack(pack)
                                        },
                                    ) {
                                        Text(
                                            text = pack.label,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) Color.White else LilBeanColors.OledPhosphorWhite,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "POST-PROCESSING SHADER (AUTO-ECO = <30% DOT-MATRIX)",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                color = LilBeanColors.OledPhosphorMuted,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                GotchaShader.entries.forEach { shader ->
                                    val active = selectedShader == shader
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (active) LilBeanColors.ChampagneGold else Color(0xFF1D1F27),
                                        border = BorderStroke(
                                            1.dp,
                                            if (active) LilBeanColors.ChampagneGold else Color(0xFF343744),
                                        ),
                                        modifier = Modifier.clickable {
                                            selectedShader = shader
                                            onSelectGotchaShader(shader)
                                        },
                                    ) {
                                        Text(
                                            text = shader.label,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) LilBeanColors.OledObsidian else LilBeanColors.OledPhosphorWhite,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // 09 GOTCHA 20-EXPRESSION MATRIX
                        DeerflowBentoTile {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "09 // GOTCHA EXPRESSION MATRIX (${selectedPack.expressions.size})",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LilBeanColors.OledPhosphorMuted,
                                )
                                if (armedStepIdx != null) {
                                    Text(
                                        text = "ASSIGN → STEP ${(armedStepIdx ?: 0) + 1}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LilBeanColors.WarmCoralRose,
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                selectedPack.expressions.forEach { expr ->
                                    val active = selectedGotchaExpr == expr
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (active) LilBeanColors.WarmCoralRose else Color(0xFF23252E),
                                        border = BorderStroke(
                                            1.dp,
                                            if (active) LilBeanColors.WarmCoralRose else Color(0xFF363945),
                                        ),
                                        modifier = Modifier.clickable {
                                            val targetStep = armedStepIdx
                                            if (targetStep != null && targetStep in editingCombo.steps.indices) {
                                                val updatedSteps = editingCombo.steps.toMutableList().apply {
                                                    set(targetStep, expr)
                                                }
                                                val updatedCombo = editingCombo.copy(steps = updatedSteps)
                                                if (activeComboSlot == 0) hbCombo = updatedCombo else grCombo = updatedCombo
                                                selectedGotchaExpr = expr
                                                armedStepIdx = null
                                            } else {
                                                selectedGotchaExpr = expr
                                                onSelectGotchaExpression(expr, false)
                                            }
                                        },
                                    ) {
                                        Text(
                                            text = "%02d %s".format(expr.id, expr.shortLabel),
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) Color.White else LilBeanColors.OledPhosphorWhite,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // 10 COMBO SEQUENCER (#3 — HEARTBEAT & GREETING NVS CHAIN)
                        DeerflowBentoTile(accentBorder = armedStepIdx != null || previewPlaying) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "10 // COMBO SEQUENCER (ESP32 NVS)",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LilBeanColors.WarmCoralRose,
                                )
                                Text(
                                    text = "${editingCombo.stepDuration100ms * 100}MS/STEP",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LilBeanColors.ChampagneGold,
                                )
                            }

                            // Slot Switcher: Heartbeat Combo vs Greeting/Pet Combo
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(0 to "♥ HEARTBEAT", 1 to "✦ GREETING").forEach { (slot, label) ->
                                    val selected = activeComboSlot == slot
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) LilBeanColors.WarmCoralRose else Color(0xFF1F212A),
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) LilBeanColors.WarmCoralRose else Color(0xFF343744),
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                activeComboSlot = slot
                                                armedStepIdx = null
                                            },
                                    ) {
                                        Text(
                                            text = label,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) Color.White else LilBeanColors.OledPhosphorMuted,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 6.dp),
                                        )
                                    }
                                }
                            }

                            // Interactive 2..4 Step Chain
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                editingCombo.steps.forEachIndexed { idx, stepExpr ->
                                    val isArmed = armedStepIdx == idx
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isArmed) LilBeanColors.WarmCoralRose.copy(alpha = 0.25f) else Color(0xFF1B1D24),
                                        border = BorderStroke(
                                            1.2.dp,
                                            if (isArmed) LilBeanColors.WarmCoralRose else Color(0xFF3A3E4C),
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                if (armedStepIdx == idx) {
                                                    val nextExpr = GotchaExpression.fromId((stepExpr.id + 1) % GotchaExpression.entries.size)
                                                    val nextSteps = editingCombo.steps.toMutableList().apply { set(idx, nextExpr) }
                                                    val updated = editingCombo.copy(steps = nextSteps)
                                                    if (activeComboSlot == 0) hbCombo = updated else grCombo = updated
                                                    selectedGotchaExpr = nextExpr
                                                } else {
                                                    armedStepIdx = idx
                                                    selectedGotchaExpr = stepExpr
                                                }
                                            },
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
                                        ) {
                                            Text(
                                                text = "S${idx + 1}",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 9.sp,
                                                color = LilBeanColors.OledPhosphorMuted,
                                            )
                                            Text(
                                                text = stepExpr.shortLabel,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = LilBeanColors.OledPhosphorWhite,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }

                            // Step Count + Speed + Shader Override Quick Pills
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                // Step count cycle (2 / 3 / 4)
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xFF23252E),
                                    border = BorderStroke(1.dp, Color(0xFF383C4A)),
                                    modifier = Modifier.clickable {
                                        val nextCount = when (editingCombo.steps.size) {
                                            2 -> 3
                                            3 -> 4
                                            else -> 2
                                        }
                                        val resized = if (nextCount > editingCombo.steps.size) {
                                            editingCombo.steps + List(nextCount - editingCombo.steps.size) { GotchaExpression.HAPPY }
                                        } else {
                                            editingCombo.steps.take(nextCount)
                                        }
                                        val updated = editingCombo.copy(steps = resized)
                                        if (activeComboSlot == 0) hbCombo = updated else grCombo = updated
                                        armedStepIdx = null
                                    },
                                ) {
                                    Text(
                                        text = "${editingCombo.steps.size} STEPS",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LilBeanColors.OledPhosphorWhite,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }

                                // Speed cycle (400ms / 600ms / 900ms)
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xFF23252E),
                                    border = BorderStroke(1.dp, Color(0xFF383C4A)),
                                    modifier = Modifier.clickable {
                                        val nextDur = when (editingCombo.stepDuration100ms) {
                                            4 -> 6
                                            6 -> 9
                                            else -> 4
                                        }
                                        val updated = editingCombo.copy(stepDuration100ms = nextDur)
                                        if (activeComboSlot == 0) hbCombo = updated else grCombo = updated
                                    },
                                ) {
                                    Text(
                                        text = "SPEED ${editingCombo.stepDuration100ms * 100}MS",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LilBeanColors.OledPhosphorWhite,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }

                                // Combo Shader Override cycle
                                val shOverrideLabel = when (editingCombo.shaderOverride) {
                                    0 -> "SHD: SOLID"
                                    1 -> "SHD: SCAN"
                                    2 -> "SHD: DOTS"
                                    else -> "SHD: KEEP"
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xFF23252E),
                                    border = BorderStroke(1.dp, Color(0xFF383C4A)),
                                    modifier = Modifier.clickable {
                                        val nextSh = when (editingCombo.shaderOverride) {
                                            0xFF -> 1
                                            1 -> 2
                                            2 -> 0
                                            else -> 0xFF
                                        }
                                        val updated = editingCombo.copy(shaderOverride = nextSh)
                                        if (activeComboSlot == 0) hbCombo = updated else grCombo = updated
                                    },
                                ) {
                                    Text(
                                        text = shOverrideLabel,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LilBeanColors.ChampagneGold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }

                            // PREVIEW & SAVE TO NVS Buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                LilBeanSecondaryButton(
                                    text = if (previewPlaying) "PLAYING..." else "▶ PREVIEW",
                                    onClick = {
                                        wifiStudioMode = false
                                        previewTriggerId++
                                        onSyncGotchaCombo(editingCombo, true, false)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                LilBeanPrimaryButton(
                                    text = "SAVE COMBO",
                                    onClick = {
                                        armedStepIdx = null
                                        onSyncGotchaCombo(editingCombo, true, true)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        // 11 SERVER TRACKER IOT (On-Demand Wi-Fi Monitor)
                        var srvSsid by rememberSaveable { mutableStateOf("") }
                        var srvPass by rememberSaveable { mutableStateOf("") }
                        var srvHost by rememberSaveable { mutableStateOf("192.168.1.100") }
                        var srvPort by rememberSaveable { mutableStateOf("9876") }
                        var srvMonitorOn by rememberSaveable { mutableStateOf(false) }

                        DeerflowBentoTile {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "11 // SERVER TRACKER IOT",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LilBeanColors.WarmCoralRose,
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (srvMonitorOn) LilBeanColors.SignalCoral else Color(0xFF262832),
                                    modifier = Modifier.clickable {
                                        srvMonitorOn = !srvMonitorOn
                                        onToggleServerMonitor(srvMonitorOn)
                                    },
                                ) {
                                    Text(
                                        text = if (srvMonitorOn) "LIVE ON" else "WI-FI OFF",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = srvSsid,
                                    onValueChange = { if (it.length <= 31) srvSsid = it },
                                    singleLine = true,
                                    label = { Text("Wi-Fi SSID", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = LilBeanColors.WarmCoralRose,
                                        unfocusedBorderColor = LilBeanColors.DeerflowTileBorder,
                                        focusedTextColor = LilBeanColors.OledPhosphorWhite,
                                        unfocusedTextColor = LilBeanColors.OledPhosphorWhite,
                                    ),
                                )
                                OutlinedTextField(
                                    value = srvPass,
                                    onValueChange = { if (it.length <= 31) srvPass = it },
                                    singleLine = true,
                                    label = { Text("Password", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = LilBeanColors.WarmCoralRose,
                                        unfocusedBorderColor = LilBeanColors.DeerflowTileBorder,
                                        focusedTextColor = LilBeanColors.OledPhosphorWhite,
                                        unfocusedTextColor = LilBeanColors.OledPhosphorWhite,
                                    ),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = srvHost,
                                    onValueChange = { if (it.length <= 47) srvHost = it },
                                    singleLine = true,
                                    label = { Text("Agent IP / Host", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1.4f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = LilBeanColors.WarmCoralRose,
                                        unfocusedBorderColor = LilBeanColors.DeerflowTileBorder,
                                        focusedTextColor = LilBeanColors.OledPhosphorWhite,
                                        unfocusedTextColor = LilBeanColors.OledPhosphorWhite,
                                    ),
                                )
                                OutlinedTextField(
                                    value = srvPort,
                                    onValueChange = { if (it.length <= 5) srvPort = it.filter(Char::isDigit) },
                                    singleLine = true,
                                    label = { Text("Port", fontSize = 10.sp) },
                                    modifier = Modifier.weight(0.7f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = LilBeanColors.WarmCoralRose,
                                        unfocusedBorderColor = LilBeanColors.DeerflowTileBorder,
                                        focusedTextColor = LilBeanColors.OledPhosphorWhite,
                                        unfocusedTextColor = LilBeanColors.OledPhosphorWhite,
                                    ),
                                )
                                LilBeanPrimaryButton(
                                    text = "SYNC",
                                    onClick = {
                                        onSyncServerTracker(
                                            srvSsid,
                                            srvPass,
                                            srvHost,
                                            srvPort.toIntOrNull() ?: 9876,
                                            "",
                                        )
                                    },
                                )
                            }
                        }

                        // 12 UNIVERSAL 128x64 1-BIT VIDEO / GIF PLAYER (0x19 BLE Stream)
                        DeerflowBentoTile(accentBorder = videoPlaying) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "12 // UNIVERSAL IPS/OLED VIDEO PLAYER",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LilBeanColors.WarmCoralRose,
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (videoInvert) LilBeanColors.ChampagneGold else Color(0xFF23252E),
                                    border = BorderStroke(1.dp, Color(0xFF383C4A)),
                                    modifier = Modifier.clickable { videoInvert = !videoInvert },
                                ) {
                                    Text(
                                        text = if (videoInvert) "INVERT: ON" else "INVERT: OFF",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (videoInvert) LilBeanColors.OledObsidian else LilBeanColors.OledPhosphorMuted,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            val clipSummary = when {
                                videoLoadingMsg != null -> videoLoadingMsg ?: ""
                                loadedVideoClip != null -> {
                                    val c = loadedVideoClip
                                    "${c?.title} • ${c?.framesXbm?.size ?: 0} FRAMES (ATKINSON 1-BIT)"
                                }
                                else -> "Pick any MP4, GIF, or Photo — Atkinson-dithers & streams 2× to 1.69\" ST7789V IPS over BLE"
                            }
                            Text(
                                text = clipSummary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = LilBeanColors.OledPhosphorWhite,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )

                            // Built-in 1-Tap Universal Clip Presets (Batman, Heartwave, Starfield)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(
                                    "LOVE_ME_NOT" to "🎵 LOVE ME NOT",
                                    "BATMAN" to "🦇 BATMAN",
                                    "HEARTWAVE" to "♥ HEARTWAVE",
                                    "STARFIELD" to "✦ STARFIELD",
                                ).forEach { (presetId, label) ->
                                    val isCurrent = loadedVideoClip?.title == presetId && videoPlaying
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (isCurrent) LilBeanColors.WarmCoralRose else Color(0xFF23252E),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isCurrent) LilBeanColors.WarmCoralRose else Color(0xFF363945),
                                        ),
                                        modifier = Modifier.clickable {
                                            val frames = OledVideoCodec.generatePresetClip(presetId, frameCount = 24)
                                            loadedVideoClip = ExtractedOledClip(
                                                title = presetId,
                                                framesXbm = frames,
                                                frameDelayMs = 85L,
                                            )
                                            videoFrameIdx = 0
                                            videoLoadingMsg = null
                                            videoPlaying = true
                                        },
                                    ) {
                                        Text(
                                            text = label,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isCurrent) Color.White else LilBeanColors.OledPhosphorWhite,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                LilBeanSecondaryButton(
                                    text = "PICK MP4 / GIF",
                                    onClick = { mediaPickerLauncher.launch("*/*") },
                                    modifier = Modifier.weight(1f),
                                )
                                LilBeanPrimaryButton(
                                    text = if (videoPlaying) "■ STOP" else "▶ STREAM",
                                    enabled = loadedVideoClip != null || videoPlaying,
                                    containerColor = if (videoPlaying) LilBeanColors.SignalCoral else LilBeanColors.WarmCoralRose,
                                    onClick = {
                                        if (videoPlaying) {
                                            videoPlaying = false
                                            onStopVideoStream()
                                        } else if (loadedVideoClip != null) {
                                            videoPlaying = true
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        // OLED Studio Stream Mode (BLE Lyrics vs On-Demand Wi-Fi Port 81)
                        DeerflowBentoTile {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "07 // LIVE 1.69\" ST7789V + MAX98357A STUDIO",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LilBeanColors.WarmCoralRose,
                                    )
                                    Text(
                                        text = if (wifiStudioMode) {
                                            "On-Demand Wi-Fi WebSocket (Port 81) • Home / Hotspot"
                                        } else {
                                            "BLE Low-Power Lyric & Visualizer Sync • Ready"
                                        },
                                        fontSize = 12.sp,
                                        color = LilBeanColors.OledPhosphorWhite,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (wifiStudioMode) LilBeanColors.SignalCoral else Color(0xFF262832),
                                    modifier = Modifier.clickable { wifiStudioMode = !wifiStudioMode },
                                ) {
                                    Text(
                                        text = if (wifiStudioMode) "WIFI:81" else "BLE MODE",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TactileHardwareButton(
                                text = "FIRMWARE OTA",
                                iconText = "↑",
                                obsidianSkin = obsidianSkin,
                                onClick = onOpenFirmwareUpdate,
                                modifier = Modifier.weight(1f),
                            )
                            TactileHardwareButton(
                                text = if (uiState.persisted.isPaired) "RE-PAIR" else "PAIR",
                                iconText = "⚡",
                                obsidianSkin = obsidianSkin,
                                onClick = onOpenPairing,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    ChassisTab.SAFETY -> {
                        // Emergency Finder Contact Sync Card
                        DeerflowBentoTile {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "EMERGENCY SOS & FINDER",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LilBeanColors.OledPhosphorWhite,
                                )
                                Text(
                                    text = if (toggles.emergencySos) "● ARMED" else "○ STANDBY",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (toggles.emergencySos) LilBeanColors.SignalCoral else LilBeanColors.OledPhosphorMuted,
                                )
                            }
                            var phoneInput by remember(uiState.persisted.customFinderPhone) {
                                mutableStateOf(uiState.persisted.customFinderPhone)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = phoneInput,
                                    onValueChange = { if (it.length <= 19) phoneInput = it },
                                    singleLine = true,
                                    label = { Text("SOS / Finder Phone", fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = LilBeanColors.WarmCoralRose,
                                        unfocusedBorderColor = LilBeanColors.DeerflowTileBorder,
                                        focusedTextColor = LilBeanColors.OledPhosphorWhite,
                                        unfocusedTextColor = LilBeanColors.OledPhosphorWhite,
                                    ),
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = LilBeanColors.WarmCoralRose,
                                    modifier = Modifier.clickable(enabled = phoneInput.isNotBlank()) {
                                        onSaveFinderPhone(phoneInput)
                                    },
                                ) {
                                    Text(
                                        text = "SYNC",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                    )
                                }
                            }
                        }

                        // DeerFlow 9/9 Feature Matrix Card
                        val featureRows = listOf(
                            Triple("emergencySos", "SOS LIFELINE", "3s stealth squeeze & voice SMS/Call/WA") to toggles.emergencySos,
                            Triple("heartbeatSync", "HEARTBEAT SYNC", "Couple tap explosions & return alerts") to toggles.heartbeatSync,
                            Triple("tamagotchiCare", "POOKIE CARE", "Affection meter & sleepy Zzz mood") to toggles.tamagotchiCare,
                            Triple("micBlowPet", "MIC BLOW-PET", "INMP441 gentle breath petting") to toggles.micBlowPet,
                            Triple("loveNotes", "LOVE NOTES", "20 custom notes stored in ESP32 NVS") to toggles.loveNotes,
                            Triple("decisionMaker", "DATE SPINNER", "OLED choice wheel mini-game") to toggles.decisionMaker,
                            Triple("nightlight", "NIGHTLIGHT", "100% white OLED floodlight (22s)") to toggles.nightlight,
                            Triple("ambientSleep", "SLEEP 80MHZ", "Low-power 0.5 FPS standby throttle") to toggles.ambientSleep,
                            Triple("separationAlert", "20S ALARM", "Phone alarm on >20s disconnect") to toggles.separationAlert,
                        )
                        val activeCount = featureRows.count { it.second }
                        DeerflowBentoTile {
                            Text(
                                text = "FEATURE MATRIX ($activeCount/9 ACTIVE)",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = LilBeanColors.WarmCoralRose,
                            )
                            featureRows.forEach { (meta, isOn) ->
                                val (key, title, desc) = meta
                                DeerflowMatrixSwitchRow(
                                    title = title,
                                    subtitle = desc,
                                    checked = isOn,
                                    onCheckedChange = { onToggleFeature(key, it) },
                                )
                            }
                            DeerflowMatrixSwitchRow(
                                title = "REDUCED MOTION",
                                subtitle = "Static portrait & minimal animations",
                                checked = uiState.reducedMotionEnabled,
                                onCheckedChange = onToggleReducedMotion,
                            )
                        }

                        // Option 02: Flip-Up Translucent Red Safety Guard
                        FlipUpSafetyGuardPanel(
                            guardOpen = safetyGuardOpen,
                            obsidianSkin = obsidianSkin,
                            onToggleGuard = { safetyGuardOpen = !safetyGuardOpen },
                            onTestAlert = onTestAlert,
                            onUnpairDevice = { showUnpairConfirm = true },
                            isPaired = uiState.persisted.isPaired,
                        )

                        TactileHardwareButton(
                            text = "DIAGNOSTICS & PERMISSIONS",
                            obsidianSkin = obsidianSkin,
                            onClick = onOpenSettings,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    // Love Notes Editor Dialog
    if (showLoveNoteDialog) {
        AlertDialog(
            onDismissRequest = { showLoveNoteDialog = false },
            containerColor = LilBeanColors.DeerflowTile,
            titleContentColor = LilBeanColors.OledPhosphorWhite,
            textContentColor = LilBeanColors.OledPhosphorWhite,
            title = { Text("WRITE LOVE NOTE (ESP32 NVS)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Select Slot (01–20):", fontSize = 12.sp, color = LilBeanColors.OledPhosphorMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (0..19).forEach { idx ->
                            FilterChip(
                                selected = noteIndex == idx,
                                onClick = { noteIndex = idx },
                                label = { Text("%02d".format(idx + 1), fontFamily = FontFamily.Monospace) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LilBeanColors.WarmCoralRose,
                                    selectedLabelColor = Color.White,
                                ),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { if (it.toByteArray(Charsets.UTF_8).size <= 47) noteText = it },
                        label = { Text("Note Text (max 47 UTF-8 bytes)") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LilBeanColors.WarmCoralRose,
                            unfocusedBorderColor = LilBeanColors.DeerflowTileBorder,
                            focusedTextColor = LilBeanColors.OledPhosphorWhite,
                            unfocusedTextColor = LilBeanColors.OledPhosphorWhite,
                            cursorColor = LilBeanColors.WarmCoralRose,
                        ),
                    )
                }
            },
            confirmButton = {
                LilBeanPrimaryButton(
                    text = "SYNC TO BEAN",
                    enabled = noteText.isNotBlank() && isConnected && toggles.loveNotes,
                    onClick = {
                        onSetLoveNote(noteIndex, noteText)
                        showLoveNoteDialog = false
                    },
                )
            },
            dismissButton = {
                LilBeanSecondaryButton(text = "CANCEL", onClick = { showLoveNoteDialog = false })
            },
        )
    }

    // Decision Maker Choices Dialog
    if (showDecisionDialog) {
        AlertDialog(
            onDismissRequest = { showDecisionDialog = false },
            containerColor = LilBeanColors.DeerflowTile,
            titleContentColor = LilBeanColors.OledPhosphorWhite,
            textContentColor = LilBeanColors.OledPhosphorWhite,
            title = { Text("CONFIGURE ROTARY SPINNER") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter 2 to 8 comma-separated choices (max 15 UTF-8 bytes each):",
                        fontSize = 12.sp,
                        color = LilBeanColors.OledPhosphorMuted,
                    )
                    OutlinedTextField(
                        value = decisionChoicesText,
                        onValueChange = { decisionChoicesText = it },
                        label = { Text("Choices") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LilBeanColors.WarmCoralRose,
                            unfocusedBorderColor = LilBeanColors.DeerflowTileBorder,
                            focusedTextColor = LilBeanColors.OledPhosphorWhite,
                            unfocusedTextColor = LilBeanColors.OledPhosphorWhite,
                            cursorColor = LilBeanColors.WarmCoralRose,
                        ),
                    )
                }
            },
            confirmButton = {
                LilBeanPrimaryButton(
                    text = "SYNC SPINNER",
                    enabled = isConnected &&
                        toggles.decisionMaker &&
                        decisionChoicesText.split(",").let { items ->
                            items.size in 2..8 && items.all {
                                it.trim().isNotEmpty() && it.trim().toByteArray(Charsets.UTF_8).size <= 15
                            }
                        },
                    onClick = {
                        val items = decisionChoicesText.split(",")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .take(8)
                        if (items.size >= 2) {
                            onSetDecisionChoices(items)
                        }
                        showDecisionDialog = false
                    },
                )
            },
            dismissButton = {
                LilBeanSecondaryButton(text = "CLOSE", onClick = { showDecisionDialog = false })
            },
        )
    }

    // Pause Separation Alerts Dialog
    if (showPauseDialog) {
        val pauseUntil = uiState.persisted.pauseUntilEpochMs
        val statusMsg = if (pauseUntil != null && System.currentTimeMillis() < pauseUntil) {
            if (pauseUntil == Long.MAX_VALUE) {
                "Currently muted until manually resumed."
            } else {
                "Muted until ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(pauseUntil))}."
            }
        } else {
            "Phone alerts notify after 20s of disconnect. Choose mute duration:"
        }
        AlertDialog(
            onDismissRequest = { showPauseDialog = false },
            containerColor = LilBeanColors.DeerflowTile,
            titleContentColor = LilBeanColors.OledPhosphorWhite,
            textContentColor = LilBeanColors.OledPhosphorWhite,
            title = { Text("SNOOZE PHONE ALERTS") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(statusMsg, fontSize = 13.sp, color = LilBeanColors.OledPhosphorMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LilBeanSecondaryButton(
                            text = "30 MIN",
                            onClick = {
                                onPauseMinutes(30L)
                                showPauseDialog = false
                            },
                            modifier = Modifier.weight(1f),
                        )
                        LilBeanSecondaryButton(
                            text = "2 HOURS",
                            onClick = {
                                onPauseMinutes(120L)
                                showPauseDialog = false
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    LilBeanSecondaryButton(
                        text = "UNTIL RESUMED",
                        onClick = {
                            onPauseUntilResumed()
                            showPauseDialog = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                LilBeanPrimaryButton(text = "DONE", onClick = { showPauseDialog = false })
            },
        )
    }

    // Unpair Confirmation Dialog
    if (showUnpairConfirm) {
        AlertDialog(
            onDismissRequest = { showUnpairConfirm = false },
            containerColor = LilBeanColors.DeerflowTile,
            titleContentColor = LilBeanColors.OledPhosphorWhite,
            textContentColor = LilBeanColors.OledPhosphorWhite,
            title = { Text("UNPAIR LIL BEAN?") },
            text = {
                Text("Clears the saved bond from this phone and instructs Lil Bean to clear its owner slot.")
            },
            confirmButton = {
                LilBeanPrimaryButton(
                    text = "UNPAIR",
                    containerColor = LilBeanColors.SignalCoral,
                    onClick = {
                        showUnpairConfirm = false
                        safetyGuardOpen = false
                        onForgetDevice()
                    },
                )
            },
            dismissButton = {
                LilBeanSecondaryButton(text = "CANCEL", onClick = { showUnpairConfirm = false })
            },
        )
    }
}
