package com.tremoresp32.phone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tremoresp32.phone.ble.ConnectionState
import com.tremoresp32.phone.ble.DeviceBannerState
import com.tremoresp32.phone.ble.SavedRecording
import com.tremoresp32.phone.ble.TelemetrySample
import com.tremoresp32.phone.ble.TremorRepository
import com.tremoresp32.phone.ble.TremorUiState
import com.tremoresp32.phone.data.PresetStore
import com.tremoresp32.phone.data.SessionSummaryEntry
import com.tremoresp32.phone.data.TremorPreset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val BgDark = Color(0xFF0B1120)
private val CardDark = Color(0xFF162033)
private val GraphBg = Color(0xFF090E1A)
private val ColorActive = Color(0xFF22C55E)
private val ColorStandby = Color(0xFF38BDF8)
private val ColorPaused = Color(0xFFF59E0B)
private val ColorSuspended = Color(0xFFFB923C)
private val ColorFault = Color(0xFFEF4444)
private val ColorOffline = Color(0xFF64748B)
private val ColorStimMed = Color(0x8CF59E0B)
private val ColorStimRad = Color(0x94EC4899)
private val ColorStimUln = Color(0x8C22C55E)
private val ColorWaveform = Color(0xFF38BDF8)

private val TremorColorScheme = darkColorScheme(
    primary = ColorStandby,
    onPrimary = Color.Black,
    secondary = ColorActive,
    background = BgDark,
    surface = CardDark,
    onBackground = Color.White,
    onSurface = Color.White
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TremorPhoneApp(
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onShareRecording: (String) -> Unit,
    onDeleteRecording: (String) -> Unit
) {
    val state by TremorRepository.uiState.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    val connected = state.connectionState == ConnectionState.CONNECTED

    MaterialTheme(colorScheme = TremorColorScheme) {
        Scaffold(
            containerColor = BgDark,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = BgDark,
                        titleContentColor = Color.White
                    ),
                    title = {
                        Column {
                            Text("Tremor Control", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            val subtitle = when {
                                state.firmwareVersion.isNotEmpty() -> "${state.deviceName} • ${state.firmwareVersion}"
                                state.deviceName.isNotEmpty() -> state.deviceName
                                else -> "ESP32-S3 BLE Companion"
                            }
                            Text(subtitle, color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }
                    },
                    actions = {
                        if (connected) {
                            IconButton(onClick = { TremorRepository.sendCommand("GET") }) {
                                Icon(Icons.Default.Refresh, contentDescription = "Sync", tint = ColorStandby)
                            }
                            FilledTonalButton(
                                onClick = onDisconnectClick,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color(0xFF334155),
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Default.BluetoothConnected, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Disconnect", fontSize = 12.sp)
                            }
                        } else {
                            val busy = state.connectionState == ConnectionState.SCANNING ||
                                state.connectionState == ConnectionState.CONNECTING
                            Button(
                                onClick = onConnectClick,
                                enabled = !busy,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.Bluetooth, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = when (state.connectionState) {
                                        ConnectionState.SCANNING -> "Scanning..."
                                        ConnectionState.CONNECTING -> "Linking..."
                                        else -> "Connect"
                                    },
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                )
            },
            bottomBar = {
                NavigationBar(containerColor = CardDark) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.MonitorHeart, contentDescription = "Dashboard") },
                        label = { Text("Dashboard") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.Tune, contentDescription = "Presets") },
                        label = {
                            val filled = state.presets.count { it != null }
                            Text("Presets ($filled/5)")
                        }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Folder, contentDescription = "Recordings") },
                        label = {
                            Text(
                                if (state.isRecording) "Recording •" else "Logs (${state.savedRecordings.size})"
                            )
                        }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        icon = { Icon(Icons.Default.Info, contentDescription = "Guide") },
                        label = { Text("Guide") }
                    )
                }
            }
        ) { innerPadding ->
            when (selectedTab) {
                0 -> DashboardTab(
                    state = state,
                    modifier = Modifier.padding(innerPadding),
                    onStartRecording = onStartRecording,
                    onStopRecording = onStopRecording
                )
                1 -> PresetsTab(
                    state = state,
                    modifier = Modifier.padding(innerPadding)
                )
                2 -> RecordingsTab(
                    state = state,
                    modifier = Modifier.padding(innerPadding),
                    onStartRecording = onStartRecording,
                    onStopRecording = onStopRecording,
                    onShareRecording = onShareRecording,
                    onDeleteRecording = onDeleteRecording
                )
                else -> GuideTab(
                    modifier = Modifier.padding(innerPadding)
                )
            }

            if (state.showComfortPrompt) {
                ComfortRatingDialog(
                    onDismiss = { TremorRepository.dismissComfortPrompt() },
                    onSubmit = { rating -> TremorRepository.submitComfortRating(rating) }
                )
            }
        }
    }
}

@Composable
private fun DashboardTab(
    state: TremorUiState,
    modifier: Modifier = Modifier,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit
) {
    val connected = state.connectionState == ConnectionState.CONNECTED
    val latest = state.latest
    var dashSubTab by rememberSaveable { mutableIntStateOf(0) }
    val effectiveSubTab = if (!state.isTpnsCapable && dashSubTab == 1) 0 else dashSubTab
    val otaSupported by TremorRepository.otaSupported.collectAsState()
    val otaProgress by TremorRepository.otaProgress.collectAsState()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Status Banner + Quick Record Pill
        item {
            StatusBannerCard(
                state = state,
                onToggleRecord = {
                    if (state.isRecording) onStopRecording() else onStartRecording()
                }
            )
        }

        // 2. Live 20 Hz Diagnostic Graph + KPI Strip
        item {
            LiveGraphCard(state = state)
        }

        // 3. Controls: Pause / Resume, Suspend (HV Off), Mode Switch
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Device Controls", fontWeight = FontWeight.SemiBold, color = Color(0xFF94A3B8), fontSize = 12.sp)

                    val canResume = latest.paused || latest.suspended
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                TremorRepository.sendCommand(if (canResume) "RESUME" else "PAUSE")
                            },
                            enabled = connected && !latest.fault,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (canResume) ColorActive else ColorPaused,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = if (canResume) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    latest.suspended -> "Resume HV"
                                    latest.paused -> "Resume"
                                    else -> "Pause"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = { TremorRepository.sendCommand("SUSPEND") },
                            enabled = connected && !latest.suspended && !latest.fault,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF9A3412),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.PowerSettingsNew, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (latest.suspended) "Suspended" else "Suspend HV",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        "Therapy Mode",
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFCBD5E1),
                        fontSize = 11.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { TremorRepository.sendCommand("MODE,FES") },
                            enabled = connected,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (connected && !latest.neuromodMode) Color(0xFF0D9488) else Color(0xFF1E293B),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                        ) { Text("FES", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                        FilledTonalButton(
                            onClick = { TremorRepository.sendCommand("MODE,NEURO") },
                            enabled = connected,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (connected && state.isNeuroMode) Color(0xFF0D9488) else Color(0xFF1E293B),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                        ) { Text("NEURO", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                        if (state.isTpnsCapable) {
                            FilledTonalButton(
                                onClick = { TremorRepository.selectTpnsMode() },
                                enabled = connected,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (connected && state.isTpnsMode) Color(0xFF0D9488) else Color(0xFF1E293B),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                            ) { Text("TPNS", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                        }
                    }
                }
            }
        }

        // 3b. Option A Task Sub-Tab Bar (keeps browsing separate from live mode switching)
        item {
            Surface(
                color = Color(0xFF0B1222),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val adaptTabLabel = if (latest.adaptOn) "Adaptive · ${state.adaptPct}%" else "Adaptive"
                    val tabs = buildList {
                        add(0 to "Therapy")
                        if (state.isTpnsCapable) add(1 to adaptTabLabel)
                        add(2 to "Hardware")
                    }
                    tabs.forEach { (idx, label) ->
                        val selected = effectiveSubTab == idx
                        FilledTonalButton(
                            onClick = { dashSubTab = idx },
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (selected) Color(0xFF0D9488) else Color.Transparent,
                                contentColor = if (selected) Color.White else Color(0xFF94A3B8)
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        when (effectiveSubTab) {
            0 -> {
                // Sub-Tab 0: THERAPY (only controls applicable to active mode + Calibration & Summary)
                item {
                    TuningCard(
                        enabled = connected,
                        latest = latest,
                        tpnsPattern = state.tpnsPattern
                    )
                }

                if (state.isTpnsCapable && (state.isTpnsMode || state.isPhaseMode || state.prcActive || state.isJitterRelevant || state.isRampRelevant)) {
                    item {
                        TherapyModeOptionsCard(
                            enabled = connected,
                            fesPhaseDeg = state.fesPhaseDeg,
                            tpnsPattern = state.tpnsPattern,
                            isTpnsMode = state.isTpnsMode,
                            isPhaseMode = state.isPhaseMode,
                            isJitterRelevant = state.isJitterRelevant,
                            isRampRelevant = state.isRampRelevant,
                            jitterOn = latest.jitterOn,
                            rampOn = state.rampOn,
                            prcActive = state.prcActive,
                            medMaxUs = state.medMaxUs,
                            radMaxUs = state.radMaxUs,
                            ulnMaxUs = state.ulnMaxUs
                        )
                    }
                }

                if (state.isTpnsCapable) {
                    item {
                        CalibrationSummaryCard(enabled = connected)
                    }
                }
            }

            1 -> {
                // Sub-Tab 1: ADAPTIVE (ADAPT v2.0, Multi-Knob, Nerve Wt & Tracker)
                item {
                    AdaptiveControlsCard(
                        enabled = connected,
                        latest = latest,
                        tpnsPattern = state.tpnsPattern,
                        isTpnsMode = state.isTpnsMode,
                        adaptPct = state.adaptPct,
                        adaptSt = state.adaptSt,
                        adaptRef = state.adaptRef,
                        adaptIntervalSec = state.adaptIntervalSec,
                        adaptMultiKnob = state.adaptMultiKnob,
                        adaptOffSec = state.adaptOffSec,
                        adaptNerveWeight = state.adaptNerveWeight,
                        nerveWeights = state.nerveWeights
                    )
                }
                item {
                    TrackerModelCard(
                        enabled = connected,
                        trackerMode = state.trackerMode
                    )
                }
            }

            else -> {
                // Sub-Tab 2: HARDWARE (Rev D/E Drivers & BLE OTA)
                if (latest.dacPresent || latest.adcPresent) {
                    item {
                        RevEHardwareCard(
                            enabled = connected,
                            latest = latest,
                            targetCurrentMa = state.targetCurrentMa,
                            targetHvVolts = state.targetHvVolts,
                            openLeadGuard = state.openLeadGuard,
                            adaptHwMode = state.adaptHwMode,
                            activeCurrentMa = state.activeCurrentMa,
                            activeHvVolts = state.activeHvVolts
                        )
                    }
                }
                if (otaSupported) {
                    item {
                        OtaFirmwareCard(
                            enabled = connected,
                            otaProgress = otaProgress
                        )
                    }
                }
                if (!latest.dacPresent && !latest.adcPresent && !otaSupported) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = CardDark),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("Hardware & OTA", fontWeight = FontWeight.SemiBold, color = Color(0xFF94A3B8), fontSize = 12.sp)
                                Text(
                                    "Connect a Rev D/E or OTA-capable device to access MCP4728/ADS1015 drivers, HW Adapt, and firmware updates.",
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4d. Multi-Session Daily Trends (0-4 Scale) & Comfort Ratings — always visible below sub-tabs
        item {
            TrendsAndHistoryCard(
                entries = state.sessionHistory,
                connected = connected,
                onRequestSummary = { TremorRepository.sendCommand("GET_SUM") },
                onRateLatest = { TremorRepository.openComfortPrompt() }
            )
        }

        // 5. Status / Command Feedback Line
        state.lastMessage?.let { msg ->
            item {
                Text(
                    text = msg,
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun TherapyModeOptionsCard(
    enabled: Boolean,
    fesPhaseDeg: Int,
    tpnsPattern: Int,
    isTpnsMode: Boolean,
    isPhaseMode: Boolean,
    isJitterRelevant: Boolean,
    isRampRelevant: Boolean,
    jitterOn: Boolean,
    rampOn: Boolean,
    prcActive: Boolean,
    medMaxUs: Int,
    radMaxUs: Int,
    ulnMaxUs: Int
) {
    var medUs by remember(medMaxUs) { mutableStateOf(medMaxUs.toFloat().coerceIn(20f, 180f)) }
    var radUs by remember(radMaxUs) { mutableStateOf(radMaxUs.toFloat().coerceIn(20f, 180f)) }
    var ulnUs by remember(ulnMaxUs) { mutableStateOf(ulnMaxUs.toFloat().coerceIn(20f, 180f)) }
    var localPhaseDeg by remember(fesPhaseDeg) { mutableStateOf(fesPhaseDeg.coerceIn(0, 359)) }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Mode Options",
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF94A3B8),
                fontSize = 12.sp
            )

            if (isTpnsMode) {
                Text(
                    "TPNS Channel Pattern",
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = { TremorRepository.sendCommand("MODE,TPNS2") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (tpnsPattern == 2) Color(0xFF0D9488) else Color(0xFF1E293B),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("2-Ch MED↔RAD", fontSize = 10.sp) }
                    FilledTonalButton(
                        onClick = { TremorRepository.sendCommand("MODE,TPNS3") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (tpnsPattern == 3) Color(0xFF0D9488) else Color(0xFF1E293B),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("3-Ch Rotate", fontSize = 10.sp) }
                    FilledTonalButton(
                        onClick = { TremorRepository.sendCommand("MODE,TPNS_PHASE") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (tpnsPattern == 4) Color(0xFF0D9488) else Color(0xFF1E293B),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("Phase Alt", fontSize = 10.sp) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = { TremorRepository.sendCommand("MODE,TPNS_CR") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (tpnsPattern == 5) Color(0xFF0D9488) else Color(0xFF1E293B),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("CR 3-Ch", fontSize = 10.sp) }
                    FilledTonalButton(
                        onClick = { TremorRepository.sendCommand("MODE,TPNS_SR") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (tpnsPattern == 6) Color(0xFF0D9488) else Color(0xFF1E293B),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("SR Noise", fontSize = 10.sp) }
                    FilledTonalButton(
                        onClick = { TremorRepository.sendCommand("MODE,TPNS_TAPS") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (tpnsPattern == 7) Color(0xFF0D9488) else Color(0xFF1E293B),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("TAPS Alt", fontSize = 10.sp) }
                }
            }

            if (isPhaseMode || prcActive) {
                Text(
                    "Phase Offset (0°–359° • FES & Phase Alt)",
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 90, 180, 270).forEach { deg ->
                        FilledTonalButton(
                            onClick = {
                                localPhaseDeg = deg
                                TremorRepository.sendCommand("PHASE,$deg")
                            },
                            enabled = enabled,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (localPhaseDeg == deg) Color(0xFF0D9488) else Color(0xFF1E293B),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                        ) { Text("$deg°", fontSize = 11.sp) }
                    }
                }
                TuningRow(
                    label = "Phase Angle",
                    valueText = "$localPhaseDeg°",
                    value = localPhaseDeg.toFloat(),
                    range = 0f..345f,
                    step = 15,
                    enabled = enabled,
                    onNewValue = { v ->
                        localPhaseDeg = v
                        TremorRepository.sendCommand("PHASE,$v")
                    }
                )
                OutlinedButton(
                    onClick = { TremorRepository.sendCommand(if (prcActive) "PRC_ABORT" else "PRC") },
                    enabled = enabled && (isPhaseMode || prcActive),
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) { Text(if (prcActive) "Abort PRC" else "Auto Phase (32s)", fontSize = 11.sp) }
            }

            if (isJitterRelevant || isRampRelevant) {
                Text(
                    "Burst Comfort",
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isJitterRelevant) {
                        FilledTonalButton(
                            onClick = { TremorRepository.sendCommand("JITTER,TOGGLE") },
                            enabled = enabled,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (jitterOn) Color(0xFF0D9488) else Color(0xFF1E293B),
                                contentColor = Color.White
                            )
                        ) { Text(if (jitterOn) "Jitter: ON" else "Jitter: OFF", fontSize = 12.sp) }
                    }
                    if (isRampRelevant) {
                        FilledTonalButton(
                            onClick = { TremorRepository.sendCommand("RAMP,TOGGLE") },
                            enabled = enabled,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (rampOn) Color(0xFF0D9488) else Color(0xFF1E293B),
                                contentColor = Color.White
                            )
                        ) { Text(if (rampOn) "Ramp: ON" else "Ramp: OFF", fontSize = 12.sp) }
                    }
                }
            }

            if (isTpnsMode) {
                Text(
                    "Per-Nerve Comfort Ceilings",
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.sp
                )
                TuningRow(
                    label = "Median (MED)",
                    valueText = "${medUs.toInt()} µs",
                    value = medUs,
                    range = 20f..180f,
                    step = 10,
                    enabled = enabled,
                    stepDown = { stepPulseUsDown(it, 180) },
                    stepUp = { stepPulseUsUp(it, 180) },
                    onNewValue = { v ->
                        medUs = v.toFloat()
                        TremorRepository.updateNerveMaxUs("MED", v)
                        TremorRepository.sendCommand("INT_CH,MED,$v")
                    }
                )
                if (tpnsPattern != 6) {
                    TuningRow(
                        label = "Radial (RAD)",
                        valueText = "${radUs.toInt()} µs",
                        value = radUs,
                        range = 20f..180f,
                        step = 10,
                        enabled = enabled,
                        stepDown = { stepPulseUsDown(it, 180) },
                        stepUp = { stepPulseUsUp(it, 180) },
                        onNewValue = { v ->
                            radUs = v.toFloat()
                            TremorRepository.updateNerveMaxUs("RAD", v)
                            TremorRepository.sendCommand("INT_CH,RAD,$v")
                        }
                    )
                }
                if (tpnsPattern == 3 || tpnsPattern == 5) {
                    TuningRow(
                        label = "Ulnar (ULN)",
                        valueText = "${ulnUs.toInt()} µs",
                        value = ulnUs,
                        range = 20f..180f,
                        step = 10,
                        enabled = enabled,
                        stepDown = { stepPulseUsDown(it, 180) },
                        stepUp = { stepPulseUsUp(it, 180) },
                        onNewValue = { v ->
                            ulnUs = v.toFloat()
                            TremorRepository.updateNerveMaxUs("ULN", v)
                            TremorRepository.sendCommand("INT_CH,ULN,$v")
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CalibrationSummaryCard(enabled: Boolean) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Calibration & Session Summary",
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF94A3B8),
                fontSize = 12.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { TremorRepository.sendCommand("CAL") },
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                ) { Text("Calibrate (10s FFT)", fontSize = 11.sp, maxLines = 1) }
                OutlinedButton(
                    onClick = { TremorRepository.sendCommand("GET_SUM") },
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                ) { Text("Summary", fontSize = 11.sp, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun AdaptiveControlsCard(
    enabled: Boolean,
    latest: TelemetrySample,
    tpnsPattern: Int,
    isTpnsMode: Boolean,
    adaptPct: Int,
    adaptSt: Int,
    adaptRef: Float,
    adaptIntervalSec: Int,
    adaptMultiKnob: Boolean,
    adaptOffSec: Int,
    adaptNerveWeight: Boolean,
    nerveWeights: List<Int>
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Closed-Loop ADAPT v2.0",
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
                val adaptStName = TelemetrySample.adaptStateLabel(adaptSt)
                Text(
                    if (latest.adaptOn) {
                        "Ch: ${latest.muxChannelName}  •  Pwr: ${"%.2f".format(latest.bandPwr)}  •  $adaptPct% $adaptStName"
                    } else {
                        "Ch: ${latest.muxChannelName}  •  Pwr: ${"%.2f".format(latest.bandPwr)}"
                    },
                    color = Color(0xFF2DD4BF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            FilledTonalButton(
                onClick = { TremorRepository.sendCommand("ADAPT,TOGGLE") },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (latest.adaptOn) Color(0xFF0D9488) else Color(0xFF1E293B),
                    contentColor = Color.White
                )
            ) { Text(if (latest.adaptOn) "Adapt: $adaptPct%" else "Adapt: OFF", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }

            if (!latest.adaptOn) {
                Text(
                    "Enable Adapt for fast-attack / slow-decay scaling, OFF-window sampling, ΔPwr guard, Multi-Knob, and per-nerve weighting (always floored ≥ 20 µs).",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
            } else {
                val (badgeBg, badgeFg, barColor) = when (adaptSt) {
                    1 -> Triple(Color(0xFF451A03), Color(0xFFFDE68A), Color(0xFFF59E0B))
                    2 -> Triple(Color(0xFF0C4A6E), Color(0xFFBAE6FD), Color(0xFF38BDF8))
                    3 -> Triple(Color(0xFF052E16), Color(0xFFBBF7D0), Color(0xFF22C55E))
                    4 -> Triple(Color(0xFF4C0519), Color(0xFFFECDD3), Color(0xFFFB7185))
                    5 -> Triple(Color(0xFF134E4A), Color(0xFF99F6E4), Color(0xFF2DD4BF))
                    else -> Triple(Color(0xFF1E293B), Color(0xFFCBD5E1), Color(0xFF94A3B8))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0F172A))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(badgeBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = TelemetrySample.adaptStateLabel(adaptSt),
                            color = badgeFg,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFF1E293B))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((adaptPct.coerceIn(20, 100) / 100f))
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(barColor)
                        )
                    }
                    Text(text = "$adaptPct%", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    if (adaptMultiKnob) {
                        Text(text = "Off ${adaptOffSec}s", color = Color(0xFF99F6E4), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(text = "Ref ${"%.2f".format(adaptRef)}", color = Color(0xFF94A3B8), fontSize = 10.sp)
                }

                val nwRelevant = isTpnsMode && tpnsPattern in listOf(2, 3, 5)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = { TremorRepository.sendCommand("ADAPT_MK,TOGGLE") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (adaptMultiKnob) Color(0xFF0D9488) else Color(0xFF1E293B),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 5.dp)
                    ) { Text(if (adaptMultiKnob) "Multi-Knob: ON" else "Multi-Knob: OFF", fontSize = 10.sp, maxLines = 1) }

                    FilledTonalButton(
                        onClick = { TremorRepository.sendCommand("ADAPT_NW,TOGGLE") },
                        enabled = enabled && nwRelevant,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (adaptNerveWeight && nwRelevant) Color(0xFF0D9488) else Color(0xFF1E293B),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 5.dp)
                    ) { Text(if (adaptNerveWeight) "Nerve Wt: ON" else "Nerve Wt: OFF", fontSize = 10.sp, maxLines = 1) }
                }

                if (adaptNerveWeight && nwRelevant) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0F172A))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("MED ${nerveWeights.getOrElse(0) { 100 }}%", color = Color(0xFFFDE68A), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        Text("RAD ${nerveWeights.getOrElse(1) { 100 }}%", color = Color(0xFFFBCFE8), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        if (tpnsPattern != 2) {
                            Text("ULN ${nerveWeights.getOrElse(2) { 100 }}%", color = Color(0xFFBBF7D0), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = { TremorRepository.sendCommand("ADAPT_FB,STRONG") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF4C0519),
                            contentColor = Color(0xFFFECDD3)
                        ),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 5.dp)
                    ) { Text("Too Strong −10%", fontSize = 10.sp, maxLines = 1) }

                    FilledTonalButton(
                        onClick = { TremorRepository.sendCommand("ADAPT_FB,WEAK") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF451A03),
                            contentColor = Color(0xFFFDE68A)
                        ),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 5.dp)
                    ) { Text("No Effect +10%", fontSize = 10.sp, maxLines = 1) }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Decay:", color = Color(0xFF94A3B8), fontSize = 10.sp)
                    listOf(15, 30, 60, 120).forEach { sec ->
                        FilledTonalButton(
                            onClick = { TremorRepository.sendCommand("ADAPT_SEC,$sec") },
                            enabled = enabled,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (adaptIntervalSec == sec) Color(0xFF0D9488) else Color(0xFF1E293B),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp)
                        ) { Text("${sec}s", fontSize = 10.sp, maxLines = 1) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackerModelCard(
    enabled: Boolean,
    trackerMode: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Tremor Tracker Model",
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF94A3B8),
                fontSize = 12.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("SPLL", "GYRO", "BMFLC").forEach { mode ->
                    FilledTonalButton(
                        onClick = { TremorRepository.sendCommand("TRACK,$mode") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (trackerMode == mode) Color(0xFF0D9488) else Color(0xFF1E293B),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text(mode, fontSize = 11.sp) }
                }
            }
        }
    }
}

@Composable
private fun OtaFirmwareCard(
    enabled: Boolean,
    otaProgress: Int?
) {
    val ctx = LocalContext.current
    val pickFirmwareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) {
                TremorRepository.startOtaUpdate(bytes)
            } else {
                TremorRepository.setMessage("Failed to read firmware .bin")
            }
        }
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "BLE OTA Firmware Update (SHA-256)",
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF94A3B8),
                fontSize = 12.sp
            )
            if (otaProgress != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Flashing firmware…", fontSize = 11.sp, color = Color(0xFF2DD4BF))
                    Text("$otaProgress%", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(
                    progress = { (otaProgress / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { TremorRepository.abortOtaUpdate() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Cancel OTA", fontSize = 11.sp) }
            } else {
                OutlinedButton(
                    onClick = { pickFirmwareLauncher.launch(arrayOf("*/*")) },
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("OTA Update Firmware (.bin, SHA-256)", fontSize = 11.sp) }
            }
        }
    }
}

@Composable
private fun RevEHardwareCard(
    enabled: Boolean,
    latest: TelemetrySample,
    targetCurrentMa: Float,
    targetHvVolts: Float,
    openLeadGuard: Boolean,
    adaptHwMode: Boolean,
    activeCurrentMa: Float,
    activeHvVolts: Float
) {
    var localCurrMa by remember(targetCurrentMa) { mutableStateOf(targetCurrentMa.coerceIn(0.5f, 10.0f)) }
    var localHvVolts by remember(targetHvVolts) { mutableStateOf(targetHvVolts.coerceIn(74f, 80f)) }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Rev D/E Hardware Drivers",
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
                val chips = buildList {
                    if (latest.dacPresent) add("MCP4728")
                    if (latest.adcPresent) add("ADS1015")
                }.joinToString(" + ")
                Text(
                    chips,
                    color = Color(0xFF38BDF8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (latest.dacPresent) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Peak Current Limit (DAC A)", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                        Text(
                            "${"%.1f".format(localCurrMa)} mA",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    Slider(
                        value = localCurrMa,
                        onValueChange = { raw ->
                            localCurrMa = ((raw * 2f).roundToInt() / 2f).coerceIn(0.5f, 10.0f)
                        },
                        onValueChangeFinished = {
                            TremorRepository.sendCommand(String.format(Locale.US, "CURR,%.1f", localCurrMa))
                        },
                        valueRange = 0.5f..10.0f,
                        steps = 18,
                        enabled = enabled,
                        colors = SliderDefaults.colors(
                            thumbColor = ColorStandby,
                            activeTrackColor = ColorStandby
                        )
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Dynamic HV Rail Trim (DAC B)", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                        Text(
                            "${localHvVolts.roundToInt()} V (live ${"%.1f".format(latest.hvBusVolts)} V)",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    Slider(
                        value = localHvVolts,
                        onValueChange = { raw ->
                            localHvVolts = raw.roundToInt().toFloat().coerceIn(74f, 80f)
                        },
                        onValueChangeFinished = {
                            TremorRepository.sendCommand("HV,${localHvVolts.roundToInt()}")
                        },
                        valueRange = 74f..80f,
                        steps = 5,
                        enabled = enabled,
                        colors = SliderDefaults.colors(
                            thumbColor = ColorPaused,
                            activeTrackColor = ColorPaused
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = { TremorRepository.sendCommand("ADAPT_HW,TOGGLE") },
                        enabled = enabled && latest.adaptOn,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (adaptHwMode) Color(0xFF0D9488) else Color(0xFF1E293B),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            if (adaptHwMode) "HW Adapt (I/HV): ON" else "HW Adapt (I/HV): OFF",
                            fontSize = 11.sp
                        )
                    }
                    if (latest.adaptOn && adaptHwMode) {
                        Text(
                            text = "Active: ${"%.1f".format(activeCurrentMa)} mA • ${activeHvVolts.roundToInt()} V",
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            if (latest.adcPresent) {
                val contactColor = if (latest.contactOk) ColorActive else ColorFault
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(contactColor)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (latest.contactOk) {
                                "Contact OK (${latest.senseTapMv} mV)"
                            } else {
                                "OPEN LEAD (${latest.senseTapMv} mV)"
                            },
                            color = contactColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    FilledTonalButton(
                        onClick = { TremorRepository.sendCommand("OPENLEAD,TOGGLE") },
                        enabled = enabled,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (openLeadGuard) Color(0xFF0D9488) else Color(0xFF1E293B),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            if (openLeadGuard) "Guard: ON" else "Guard: OFF",
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendsAndHistoryCard(
    entries: List<SessionSummaryEntry>,
    connected: Boolean,
    onRequestSummary: () -> Unit,
    onRateLatest: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Daily Trends (0–4 Scale)",
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                    Text(
                        "Cyan: Tremor Lv (0–4)  •  Green: Comfort (1–5)",
                        color = Color(0xFF64748B),
                        fontSize = 10.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = onRequestSummary,
                        enabled = connected,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) { Text("Sync", fontSize = 11.sp) }
                    FilledTonalButton(
                        onClick = onRateLatest,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) { Text("Rate 1–5", fontSize = 11.sp) }
                }
            }

            val plotEntries = entries.takeLast(14)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(GraphBg)
            ) {
                val padX = 16.dp.toPx()
                val padY = 14.dp.toPx()
                val w = (size.width - padX * 2f).coerceAtLeast(1f)
                val h = (size.height - padY * 2f).coerceAtLeast(1f)

                // Horizontal grid lines for levels 0..4
                for (lvl in 0..4) {
                    val y = padY + h * (1f - lvl / 4f)
                    drawLine(
                        color = Color(0xFF1E293B),
                        start = Offset(padX, y),
                        end = Offset(padX + w, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                if (plotEntries.isNotEmpty()) {
                    val stepX = if (plotEntries.size > 1) w / (plotEntries.size - 1) else 0f
                    val tremorPath = Path()
                    plotEntries.forEachIndexed { i, e ->
                        val x = if (plotEntries.size > 1) padX + i * stepX else padX + w / 2f
                        val y = padY + h * (1f - e.tremorLevel.coerceIn(0, 4) / 4f)
                        if (i == 0) tremorPath.moveTo(x, y) else tremorPath.lineTo(x, y)
                    }
                    if (plotEntries.size > 1) {
                        drawPath(
                            path = tremorPath,
                            color = ColorWaveform,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    plotEntries.forEachIndexed { i, e ->
                        val x = if (plotEntries.size > 1) padX + i * stepX else padX + w / 2f
                        val yT = padY + h * (1f - e.tremorLevel.coerceIn(0, 4) / 4f)
                        drawCircle(color = ColorWaveform, radius = 4.dp.toPx(), center = Offset(x, yT))

                        e.comfortRating?.let { r ->
                            val yC = padY + h * (1f - (r.coerceIn(1, 5) - 1f) / 4f)
                            drawCircle(color = ColorActive, radius = 4.dp.toPx(), center = Offset(x, yC))
                        }
                    }
                }
            }

            val recent = entries.sortedByDescending { it.timestampMs }.take(3)
            if (recent.isEmpty()) {
                Text(
                    "No session summaries saved yet. Tap Sync while connected or Rate 1–5 after a session.",
                    color = Color(0xFF64748B),
                    fontSize = 11.sp
                )
            } else {
                val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    recent.forEach { e ->
                        val mins = (e.activeSec + 59) / 60
                        val comfortStr = e.comfortRating?.let { " • Comfort $it/5" } ?: ""
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                fmt.format(Date(e.timestampMs)),
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                            Text(
                                "Lv ${e.tremorLevel}/4 • ${mins}m • avg ${"%.2f".format(e.avgPwr)}$comfortStr",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComfortRatingDialog(
    onDismiss: () -> Unit,
    onSubmit: (Int) -> Unit
) {
    var selected by remember { mutableIntStateOf(4) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardDark,
        title = {
            Text("Session Comfort Rating", color = Color.White, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "How comfortable was this stimulation session? (1 = Uncomfortable, 5 = Very Comfortable)",
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (1..5).forEach { score ->
                        FilledTonalButton(
                            onClick = { selected = score },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (selected == score) ColorActive else Color(0xFF1E293B),
                                contentColor = if (selected == score) Color.Black else Color.White
                            ),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            Text("$score", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSubmit(selected) }) {
                Text("Save Rating")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Skip", color = Color(0xFF94A3B8))
            }
        }
    )
}

@Composable
private fun StatusBannerCard(
    state: TremorUiState,
    onToggleRecord: () -> Unit
) {
    val latest = state.latest
    val connected = state.connectionState == ConnectionState.CONNECTED
    val (label, badgeColor) = when (state.bannerState) {
        DeviceBannerState.ACTIVE -> "ACTIVE" to ColorActive
        DeviceBannerState.STANDBY -> "STANDBY" to ColorStandby
        DeviceBannerState.PAUSED -> "PAUSED" to ColorPaused
        DeviceBannerState.SUSPENDED -> "SUSPENDED (HV OFF)" to ColorSuspended
        DeviceBannerState.CHARGING -> (if (latest.isChargeFull) "CHARGED FULL" else "CHARGING (HV OFF)") to ColorActive
        DeviceBannerState.FAULT -> "FAULT LATCHED" to ColorFault
        DeviceBannerState.SCANNING -> "SCANNING" to ColorStandby
        DeviceBannerState.CONNECTING -> "CONNECTING" to ColorStandby
        DeviceBannerState.OFFLINE -> "DISCONNECTED" to ColorOffline
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(badgeColor)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(label, color = badgeColor, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (connected) {
                            val modeStr = if (latest.neuromodMode) {
                                when (state.tpnsPattern) {
                                    2 -> "TPNS 2-Ch"
                                    3 -> "TPNS 3-Ch"
                                    4 -> "TPNS Phase Alt"
                                    else -> "NEURO 1-Ch MED (${state.neuroFreqHz} Hz)"
                                }
                            } else {
                                "FES Tremor"
                            }
                            val lockStr = if (latest.locked) "SPLL Locked" else "Unlocked"
                            "$modeStr • $lockStr"
                        } else {
                            "Tap Connect to link with Tremor-S3"
                        },
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                    if (connected) {
                        Spacer(Modifier.height(4.dp))
                        val battColor = when {
                            latest.isChargeFull -> ColorActive
                            latest.isCharging -> ColorPaused
                            latest.hasBatteryGauge && latest.battPct <= 20 -> ColorFault
                            latest.hasBatteryGauge && latest.battPct <= 35 -> ColorPaused
                            else -> Color(0xFFCBD5E1)
                        }
                        val battText = when {
                            latest.isChargeFull && latest.hasBatteryGauge ->
                                "Battery Full • ${latest.battPct}% (${"%.2f".format(latest.battMv / 1000f)} V)"
                            latest.isChargeFull -> "USB Power • Full"
                            latest.isCharging && latest.hasBatteryGauge ->
                                "Charging • ${latest.battPct}% (${"%.2f".format(latest.battMv / 1000f)} V)"
                            latest.isCharging -> "USB Charging"
                            latest.hasBatteryGauge ->
                                "Battery ${latest.battPct}% (${"%.2f".format(latest.battMv / 1000f)} V)"
                            else -> "On Battery"
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (latest.isUsbConnected) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                                contentDescription = "Battery",
                                tint = battColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = battText,
                                color = battColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                FilledTonalButton(
                    onClick = onToggleRecord,
                    enabled = connected || state.isRecording,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (state.isRecording) ColorFault else Color(0xFF1E293B),
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (state.isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                        contentDescription = null,
                        tint = if (state.isRecording) Color.White else ColorFault,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (state.isRecording) "Stop (${state.recordedSamples})" else "Record CSV",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (connected) {
                val timerExpired = latest.sessionRemSec <= 0
                val timerColor = when {
                    timerExpired -> ColorFault
                    latest.paused -> ColorPaused
                    latest.suspended || latest.fault || latest.isUsbConnected -> Color(0xFF94A3B8)
                    latest.sessionRemSec <= 120 -> ColorPaused
                    else -> Color(0xFFF8FAFC)
                }
                val timerLabel = when {
                    timerExpired -> "SESSION COMPLETE • RESUME TO RESET"
                    latest.paused -> "SESSION PAUSED (TIME HELD)"
                    latest.suspended -> "SESSION HELD (HV SUSPENDED)"
                    latest.fault || latest.isUsbConnected -> "SESSION TIMER STOPPED"
                    else -> "SESSION TIME REMAINING"
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0F172A))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = timerLabel,
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = latest.sessionRemainingFormatted,
                            color = timerColor,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveGraphCard(state: TremorUiState) {
    val latest = state.latest

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Live Diagnostics (20 Hz)", fontWeight = FontWeight.SemiBold, color = Color(0xFF94A3B8), fontSize = 12.sp)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(ColorWaveform, "Tremor", isCircle = true)
                    LegendDot(Color(0xFFF59E0B), "MED")
                    LegendDot(Color(0xFFEC4899), "RAD")
                    LegendDot(Color(0xFF22C55E), "ULN")
                    if (state.latest.adaptOn) {
                        LegendDot(Color(0xFF2DD4BF), "Ad%")
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            TremorPhoneWaveformCanvas(
                samples = state.history,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(GraphBg)
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricBox("Tracked Hz", "${"%.2f".format(latest.trackedHz)} Hz", Color.White)
                MetricBox("Tremor Acc", "${"%.2f".format(latest.tremorAcc)} m/s²", ColorWaveform)
                MetricBox(
                    "Active Pulse",
                    if (latest.triggering) "${latest.activePulseWidthUs} µs" else "0 µs",
                    if (latest.triggering) ColorPaused else Color(0xFF94A3B8)
                )
                MetricBox(
                    "HV Bus",
                    "${"%.1f".format(latest.hvBusVolts)} V",
                    if (latest.armed) ColorActive else ColorSuspended
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String, isCircle: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(if (isCircle) CircleShape else RoundedCornerShape(2.dp))
                .background(color)
        )
        Text(label, color = Color(0xFF94A3B8), fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetsTab(
    state: TremorUiState,
    modifier: Modifier = Modifier
) {
    val connected = state.connectionState == ConnectionState.CONNECTED
    val currentPreview = remember(state.latest, state.tpnsPattern, state.neuroFreqHz, state.fesPhaseDeg, state.medMaxUs, state.radMaxUs, state.ulnMaxUs, state.targetCurrentMa, state.targetHvVolts, state.openLeadGuard) {
        TremorRepository.captureCurrentPreset(0, "Current")
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Custom Presets (Up to 5)",
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                    Text(
                        "Current active settings (saved by \"Save Current\"):",
                        color = Color(0xFF64748B),
                        fontSize = 11.sp
                    )
                    PresetChipGroup(currentPreview)
                }
            }
        }

        items(PresetStore.SLOT_COUNT) { slotIndex ->
            val preset = state.presets.getOrNull(slotIndex)
            var nameDraft by remember(slotIndex, preset?.savedAtMs) {
                mutableStateOf(preset?.name ?: "")
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "SLOT ${slotIndex + 1}",
                            color = if (preset != null) Color(0xFF2DD4BF) else Color(0xFF64748B),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (preset != null) {
                                SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(preset.savedAtMs))
                            } else {
                                "Empty"
                            },
                            color = Color(0xFF64748B),
                            fontSize = 11.sp
                        )
                    }

                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { raw ->
                            val trimmed = raw.take(40)
                            nameDraft = trimmed
                            if (preset != null && trimmed.isNotBlank()) {
                                TremorRepository.renamePreset(slotIndex, trimmed)
                            }
                        },
                        placeholder = { Text("Name (e.g. Morning FES)", fontSize = 13.sp, color = Color(0xFF64748B)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF2DD4BF),
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )

                    if (preset != null) {
                        PresetChipGroup(preset)
                    } else {
                        Text(
                            "No settings saved in this slot yet. Tune controls on Dashboard, then tap Save Current.",
                            color = Color(0xFF64748B),
                            fontSize = 11.sp
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { TremorRepository.recallPreset(slotIndex) },
                            enabled = preset != null && connected,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF0D9488),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text("Recall", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        FilledTonalButton(
                            onClick = { TremorRepository.savePreset(slotIndex, nameDraft) },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (preset == null) ColorStandby else Color(0xFF1E293B),
                                contentColor = if (preset == null) Color.Black else Color.White
                            ),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text(if (preset == null) "Save Current" else "Overwrite", fontSize = 12.sp)
                        }

                        if (preset != null) {
                            OutlinedButton(
                                onClick = { TremorRepository.clearPreset(slotIndex) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text("Clear", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        state.lastMessage?.let { msg ->
            item {
                Text(
                    text = msg,
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetChipGroup(preset: TremorPreset) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PresetChip(preset.modeLabel(), Color(0xFF134E4A), Color(0xFF99F6E4))
        PresetChip("${preset.intensityUs} µs", Color(0xFF0C4A6E), Color(0xFFBAE6FD))
        if (preset.mode == "FES" || preset.mode == "TPNS_PHASE") {
            PresetChip("EMD ${preset.emdMs} ms")
            PresetChip("Phase ${preset.fesPhaseDeg}°")
        } else {
            PresetChip("${preset.neuroFreqHz} Hz", Color(0xFF451A03), Color(0xFFFDE68A))
        }
        PresetChip("M/R/U: ${preset.medUs}/${preset.radUs}/${preset.ulnUs}")
        PresetChip("Jitter: ${if (preset.jitterOn) "ON" else "OFF"}")
        PresetChip("Adapt: ${if (preset.adaptOn) "ON" else "OFF"}")
        if (preset.hasRevE) {
            PresetChip("${"%.1f".format(preset.targetCurrentMa)} mA", Color(0xFF0C4A6E), Color(0xFFBAE6FD))
            PresetChip("${preset.targetHvVolts} V", Color(0xFF451A03), Color(0xFFFDE68A))
            PresetChip("Guard: ${if (preset.openLeadGuard) "ON" else "OFF"}")
        }
    }
}

@Composable
private fun PresetChip(
    text: String,
    bg: Color = Color(0xFF0F172A),
    fg: Color = Color(0xFFCBD5E1)
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun MetricBox(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color(0xFF64748B), fontSize = 11.sp)
        Spacer(Modifier.height(2.dp))
        Text(value, color = valueColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
private fun TremorPhoneWaveformCanvas(
    samples: List<TelemetrySample>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f

        val peak = samples.maxOfOrNull { abs(it.tremorAcc) } ?: 2.0f
        val maxAbs = maxOf(2.0f, peak * 1.15f)

        // Zero line & ±0.40 m/s² tremor lock thresholds
        drawLine(Color(0xFF334155), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.2f)
        val threshOffset = (0.40f / maxAbs) * (h * 0.44f)
        drawLine(Color(0x4438BDF8), Offset(0f, midY - threshOffset), Offset(w, midY - threshOffset), strokeWidth = 1f)
        drawLine(Color(0x4438BDF8), Offset(0f, midY + threshOffset), Offset(w, midY + threshOffset), strokeWidth = 1f)

        if (samples.size < 2) return@Canvas

        val stepX = w / (samples.size - 1).coerceAtLeast(1)
        val path = Path()

        samples.forEachIndexed { idx, s ->
            val x = idx * stepX
            val norm = (s.tremorAcc / maxAbs).coerceIn(-1f, 1f)
            val y = midY - norm * (h * 0.44f)

            if (s.triggering && s.activePulseWidthUs > 0) {
                val maxBarUs = if (s.neuromodMode) 180f else 500f
                val barFrac = (s.activePulseWidthUs / maxBarUs).coerceIn(0.12f, 1f)
                val barH = h * barFrac
                val barColor = when (s.muxCh) {
                    2 -> ColorStimRad
                    3 -> ColorStimUln
                    else -> ColorStimMed
                }
                drawLine(
                    color = barColor,
                    start = Offset(x, h),
                    end = Offset(x, h - barH),
                    strokeWidth = maxOf(2.5f, stepX)
                )
            }

            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = ColorWaveform,
            style = Stroke(width = 3f, cap = StrokeCap.Round)
        )

        if (samples.any { it.adaptOn }) {
            val adaptPath = Path()
            var started = false
            samples.forEachIndexed { idx, s ->
                if (!s.adaptOn) {
                    started = false
                } else {
                    val x = idx * stepX
                    val pct = s.adaptPct.coerceIn(20, 100)
                    val y = h - 8f - ((pct - 10f) / 95f) * (h - 18f)
                    if (!started) {
                        adaptPath.moveTo(x, y)
                        started = true
                    } else {
                        adaptPath.lineTo(x, y)
                    }
                }
            }
            drawPath(
                path = adaptPath,
                color = Color(0xBB2DD4BF),
                style = Stroke(
                    width = 2f,
                    cap = StrokeCap.Round,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
            )
        }
    }
}

@Composable
private fun TuningCard(
    enabled: Boolean,
    latest: TelemetrySample,
    tpnsPattern: Int
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Stimulation Tuning", fontWeight = FontWeight.SemiBold, color = Color(0xFF94A3B8), fontSize = 12.sp)

            val maxPulseUs = if (latest.neuromodMode) 180 else 500
            val shownPulseUs = latest.intensityLimitUs.coerceIn(20, maxPulseUs)
            TuningRow(
                label = "Intensity (Pulse Width)",
                valueText = "$shownPulseUs µs",
                value = shownPulseUs.toFloat(),
                range = 20f..maxPulseUs.toFloat(),
                step = 10,
                enabled = enabled,
                stepDown = { stepPulseUsDown(it, maxPulseUs) },
                stepUp = { stepPulseUsUp(it, maxPulseUs) },
                onNewValue = { v -> TremorRepository.sendCommand("INT,$v") }
            )

            if (!latest.neuromodMode || tpnsPattern == 4) {
                TuningRow(
                    label = "EMD Phase Advance",
                    valueText = "${latest.emdMs} ms",
                    value = latest.emdMs.toFloat(),
                    range = 10f..120f,
                    step = 5,
                    enabled = enabled,
                    onNewValue = { v -> TremorRepository.sendCommand("EMD,$v") }
                )
            } else if (tpnsPattern in listOf(0, 2, 3, 5)) {
                val neuroHz = latest.trackedHz.toInt().coerceIn(5, 20)
                TuningRow(
                    label = "Frequency (Neuromodulation)",
                    valueText = "$neuroHz Hz",
                    value = neuroHz.toFloat(),
                    range = 5f..20f,
                    step = 1,
                    enabled = enabled,
                    onNewValue = { v -> TremorRepository.sendCommand("FREQ,$v") }
                )
            }
        }
    }
}

private fun stepPulseUsUp(cur: Int, maxUs: Int = 500): Int {
    val next = if (cur < 60) minOf(60, cur + 5) else cur + 10
    return next.coerceIn(20, maxUs)
}

private fun stepPulseUsDown(cur: Int, maxUs: Int = 500): Int {
    val next = if (cur <= 60) maxOf(20, cur - 5) else maxOf(60, cur - 10)
    return next.coerceIn(20, maxUs)
}

@Composable
private fun TuningRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Int,
    enabled: Boolean,
    stepDown: ((Int) -> Int)? = null,
    stepUp: ((Int) -> Int)? = null,
    onNewValue: (Int) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Color(0xFFCBD5E1), fontSize = 13.sp)
            Text(valueText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalIconButton(
                onClick = {
                    val cur = value.roundToInt()
                    val next = (stepDown?.invoke(cur) ?: (cur - step)).coerceAtLeast(range.start.roundToInt())
                    onNewValue(next)
                },
                enabled = enabled && value.roundToInt() > range.start.roundToInt()
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease")
            }

            Slider(
                value = value.coerceIn(range.start, range.endInclusive),
                onValueChange = {},
                onValueChangeFinished = null,
                valueRange = range,
                enabled = false,
                colors = SliderDefaults.colors(
                    disabledThumbColor = ColorStandby,
                    disabledActiveTrackColor = ColorStandby
                ),
                modifier = Modifier.weight(1f)
            )

            FilledTonalIconButton(
                onClick = {
                    val cur = value.roundToInt()
                    val next = (stepUp?.invoke(cur) ?: (cur + step)).coerceAtMost(range.endInclusive.roundToInt())
                    onNewValue(next)
                },
                enabled = enabled && value.roundToInt() < range.endInclusive.roundToInt()
            ) {
                Icon(Icons.Default.Add, contentDescription = "Increase")
            }
        }
    }
}

@Composable
private fun RecordingsTab(
    state: TremorUiState,
    modifier: Modifier = Modifier,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onShareRecording: (String) -> Unit,
    onDeleteRecording: (String) -> Unit
) {
    val connected = state.connectionState == ConnectionState.CONNECTED
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Local Diagnostic Recording", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        text = "Logs all 14 telemetry channels at 20 Hz to a timestamped CSV file. Completed sessions are also copied to Documents/TremorESP32/.",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )

                    Button(
                        onClick = { if (state.isRecording) onStopRecording() else onStartRecording() },
                        enabled = connected || state.isRecording,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.isRecording) ColorFault else ColorActive,
                            contentColor = if (state.isRecording) Color.White else Color.Black
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = if (state.isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.isRecording) {
                                "Stop & Save CSV (${state.recordedSamples} samples)"
                            } else {
                                "Start Recording Session"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (state.isRecording && state.activeRecordingName != null) {
                        Text(
                            text = "Writing: ${state.activeRecordingName}",
                            color = ColorPaused,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "Saved Sessions (${state.savedRecordings.size})",
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF94A3B8),
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (state.savedRecordings.isEmpty()) {
            item {
                Surface(
                    color = CardDark,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No saved recordings yet. Connect to Tremor-S3 and tap Start Recording.",
                        color = Color(0xFF64748B),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(state.savedRecordings, key = { it.fileName }) { rec ->
                RecordingItemCard(
                    recording = rec,
                    dateStr = dateFmt.format(Date(rec.lastModifiedMs)),
                    onShare = { onShareRecording(rec.fileName) },
                    onDelete = { onDeleteRecording(rec.fileName) }
                )
            }
        }
    }
}

@Composable
private fun RecordingItemCard(
    recording: SavedRecording,
    dateStr: String,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val sizeKb = recording.sizeBytes / 1024.0
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = recording.fileName,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$dateStr • ${"%.1f".format(sizeKb)} KB",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
            }
            Row {
                IconButton(onClick = onShare) {
                    Icon(Icons.Default.Share, contentDescription = "Share CSV", tint = ColorStandby)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete CSV", tint = Color(0xFF94A3B8))
                }
            }
        }
    }
}

@Composable
private fun GuideTab(modifier: Modifier = Modifier) {
    var guidePage by remember { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = { guidePage = 0 },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (guidePage == 0) Color(0xFF0D9488) else Color(0xFF1E293B),
                    contentColor = Color.White
                )
            ) {
                Text("Reference", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            FilledTonalButton(
                onClick = { guidePage = 1 },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (guidePage == 1) Color(0xFF0D9488) else Color(0xFF1E293B),
                    contentColor = Color.White
                )
            ) {
                Text("Why", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            FilledTonalButton(
                onClick = { guidePage = 2 },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (guidePage == 2) Color(0xFF0D9488) else Color(0xFF1E293B),
                    contentColor = Color.White
                )
            ) {
                Text("Placement", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        key(guidePage) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (guidePage == 0) {
                    item {
                        GuideSectionCard(title = "Therapy Modes", subtitle = "FES | NEURO | TPNS") {
                GuideEntryRow(
                    title = "FES — Functional Electrical Stimulation",
                    badge = "1-Ch MED",
                    badgeBg = Color(0xFF0C4A6E),
                    badgeFg = Color(0xFFBAE6FD),
                    description = "Tremor-phase-locked stimulation on the forearm extensor/antagonist muscle belly (or volar flexors). Uses your selected SPLL / GYRO / BMFLC tracker to fire in sync with your tremor cycle to counteract motion. Uses EMD Delay, Phase Offset, and optional Auto Phase (32 s); Frequency, Jitter, and Ramp do not apply."
                )
                GuideEntryRow(
                    title = "NEURO — Rhythmic Neuromodulation",
                    badge = "1-Ch MED",
                    badgeBg = Color(0xFF451A03),
                    badgeFg = Color(0xFFFDE68A),
                    description = "Neupulse-style single-channel median-nerve entrainment. Fires a steady 5–20 Hz train (default 10 Hz) on a 1 s ON / 2 s OFF duty cycle with optional Jitter and Ramp (250 ms fade-in/out). EMD Delay and Phase Offset are hidden."
                )
                GuideEntryRow(
                    title = "TPNS — Multi-Channel Array",
                    badge = "2–3 Ch Mux",
                    badgeBg = Color(0xFF134E4A),
                    badgeFg = Color(0xFF99F6E4),
                    description = "Uses the PhotoMOS mux board across wrist nerves (shown on TPNS-capable firmware). Remembers your last sub-pattern when switching back:\n• 2-Ch MED↔RAD: Alternates Median and Radial each 3 s cycle (Frequency, Jitter, Ramp).\n• 3-Ch Rotate: Cycles Median → Radial → Ulnar each 3 s cycle (enables ULN ceiling).\n• Phase Alt: Tremor-phase-gated MED (phase) / RAD (phase + 180°), gated off above 8 Hz. Uses EMD Delay, Phase Offset, and Auto Phase (32 s); Jitter & Ramp are N/A.\n• CR 3-Ch: Randomized Coordinated Reset across all 3 nerves (3 ON / 2 silent reset cycles; enables ULN, Jitter & Ramp).\n• SR Noise: Gentle continuous random-interval sub-motor pulses on MED (≤ 60 µs, ≥ 25 ms).\n• TAPS Alt: Alternates MED ↔ RAD bursts at calibrated tremor rate (40 Hz max)."
                )
            }
        }

        item {
            GuideSectionCard(title = "Stimulation & Timing Options", subtitle = "Auto-gated by mode") {
                GuideEntryRow(
                    title = "Max Pulse Width (Intensity)",
                    badge = "20–500 µs FES · 20–180 µs NEURO/TPNS",
                    badgeBg = Color(0xFF1E293B),
                    badgeFg = Color(0xFFCBD5E1),
                    description = "Global upper pulse-width limit, hard-clamped in firmware to ≤ 500 µs in FES and ≤ 180 µs in wrist NEURO/TPNS modes. Entering NEURO/TPNS starts gently at 40 µs so you can titrate upward comfortably."
                )
                GuideEntryRow(
                    title = "FES EMD Delay",
                    badge = "10–120 ms",
                    badgeBg = Color(0xFF0C4A6E),
                    badgeFg = Color(0xFFBAE6FD),
                    description = "Electromechanical delay compensation — advances trigger timing to account for muscle response lag. Active in FES and TPNS Phase Alt."
                )
                GuideEntryRow(
                    title = "Phase Offset",
                    badge = "0°–359°",
                    badgeBg = Color(0xFF0C4A6E),
                    badgeFg = Color(0xFFBAE6FD),
                    description = "Base trigger phase angle relative to the tremor cycle (default 270°), with quick presets at 0° / 90° / 180° / 270°. Active in FES and TPNS Phase Alt."
                )
                GuideEntryRow(
                    title = "Neuromodulation Frequency",
                    badge = "5–20 Hz",
                    badgeBg = Color(0xFF451A03),
                    badgeFg = Color(0xFFFDE68A),
                    description = "Pulse repetition rate during the 1 s ON burst (default 10 Hz). Active in NEURO, TPNS 2-Ch, TPNS 3-Ch, and CR 3-Ch."
                )
            }
        }

        item {
            GuideSectionCard(title = "TPNS & Adaptive Controls", subtitle = "V8.4+ / TPNS") {
                GuideEntryRow(
                    title = "Jitter",
                    badge = "±35%",
                    badgeBg = Color(0xFF451A03),
                    badgeFg = Color(0xFFFDE68A),
                    description = "Randomizes inter-pulse spacing (strict ≥ 25 ms / 40 Hz max floor) to reduce nerve habituation. Disabled (N/A) in FES, Phase Alt, SR Noise, and TAPS Alt."
                )
                GuideEntryRow(
                    title = "Adapt (Response-Aware ADAPT v2.0)",
                    badge = "20–100% (≥20 µs)",
                    badgeBg = Color(0xFF134E4A),
                    badgeFg = Color(0xFF99F6E4),
                    description = "Dual-timescale closed-loop controller (V8.6.1+): fast +5%/+10% attack on tremor flares, slow −5%/−10% decay when calm, quiet OFF-window sampling with artifact rejection & narrowband purity, auto session baseline, and ΔPwr guard (HOLD ≤ −15%, BACKOFF ≥ +15%). V8.6.2+ adds optional Multi-Knob (ADAPT_MK: extends OFF rest 2→4→6 s at ≤60%, habituation Jitter/FREQ ±1 Hz, ±15° micro-PRC in FES/Phase Alt, live TAPS Alt rate), Decay chips (15/30/60/120 s), live Off Xs badge, and Too Strong (−10%) / No Effect (+10%) feedback (ADAPT_FB). V8.6.3+ adds Nerve Weight (ADAPT_NW: per-nerve weighting MED/RAD/ULN, clamped ≤100%) and HW Adapt (ADAPT_HW: MCP4728 current-first scaling + ADS1015 74–80 V headroom). Floored at 20 µs and resets to 100% on mode switch, Resume, or manual intensity change."
                )
                GuideEntryRow(
                    title = "Per-Nerve Comfort Ceilings",
                    badge = "MED/RAD/ULN",
                    badgeBg = Color(0xFF1E293B),
                    badgeFg = Color(0xFFCBD5E1),
                    description = "Independent pulse-width ceilings (20–180 µs) per nerve channel in TPNS mode. Ulnar (ULN) is enabled in 3-Ch Rotate and CR 3-Ch."
                )
                GuideEntryRow(
                    title = "Calibrate (10s FFT) & Summary",
                    badge = "Diagnostics",
                    badgeBg = Color(0xFF0C4A6E),
                    badgeFg = Color(0xFFBAE6FD),
                    description = "Calibrate pauses output for 10 s while measuring dominant tremor frequency (4–12 Hz) via Goertzel DFT to seed the tracker and set the TAPS Alt rate. Summary saves session metrics (level 0–4, active seconds, avg/peak power) to Daily Trends."
                )
                GuideEntryRow(
                    title = "Burst Ramp & Research Patterns",
                    badge = "Prototype",
                    badgeBg = Color(0xFF0C4A6E),
                    badgeFg = Color(0xFFBAE6FD),
                    description = "Ramp adds a 250 ms fade-in/out on NEURO/TPNS bursts. CR 3-Ch runs randomized Coordinated Reset (3 ON / 2 silent reset cycles). SR Noise sends gentle random-interval sub-motor pulses (≤ 60 µs, ≥ 25 ms). TAPS Alt alternates MED ↔ RAD at calibrated tremor rate (40 Hz max)."
                )
                GuideEntryRow(
                    title = "Tracker Models & Auto Phase (PRC)",
                    badge = "SPLL/GYRO/BMFLC",
                    badgeBg = Color(0xFF451A03),
                    badgeFg = Color(0xFFFDE68A),
                    description = "SPLL tracks linear accel; GYRO fuses 6-axis rotational tremor; BMFLC runs a 17-bin multi-tone adaptive tracker. Auto Phase (32 s) sweeps 0°–315° in 45° steps in FES/Phase Alt to find the lowest-tremor phase."
                )
            }
        }

        item {
            GuideSectionCard(title = "Rev D/E Hardware Drivers", subtitle = "Auto-detected") {
                GuideEntryRow(
                    title = "Peak Current Limit (MCP4728 DAC A)",
                    badge = "0.5–10.0 mA",
                    badgeBg = Color(0xFF0C4A6E),
                    badgeFg = Color(0xFFBAE6FD),
                    description = "Sets the programmable constant-current ceiling electronically. Shown automatically when the MCP4728 quad DAC is detected on I2C."
                )
                GuideEntryRow(
                    title = "Dynamic HV Rail Trim (MCP4728 DAC B)",
                    badge = "74–80 V",
                    badgeBg = Color(0xFF451A03),
                    badgeFg = Color(0xFFFDE68A),
                    description = "Trims the high-voltage boost rail between 74 V and 80 V for improved efficiency and comfort. Live bus voltage is displayed alongside the target."
                )
                GuideEntryRow(
                    title = "Open-Lead Contact Guard (ADS1015)",
                    badge = "Auto-pause",
                    badgeBg = Color(0xFF134E4A),
                    badgeFg = Color(0xFF99F6E4),
                    description = "Monitors the SENSE_TAP ADC node during pulses. When enabled, a disconnected electrode safely pauses stimulation and raises an alert until you re-seat the pads and tap Resume."
                )
                GuideEntryRow(
                    title = "HW Adapt (MCP4728 + ADS1015)",
                    badge = "V8.6.3+",
                    badgeBg = Color(0xFF0C4A6E),
                    badgeFg = Color(0xFFBAE6FD),
                    description = "When Adapt is ON with MCP4728 detected, holds pulse width fixed while scaling peak current (DAC A, 0.5 mA–target) and trims the boost rail (DAC B) toward 74 V using ADS1015 SENSE_TAP margin (snapping back on dip or open-lead)."
                )
            }
        }

        item {
            GuideSectionCard(title = "Graph Colors, Presets & Safety", subtitle = "Quick Reference") {
                Surface(
                    color = Color(0xFF0F172A),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "Live Graph Color Legend",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GuideSwatch(Color(0xFF38BDF8), "Tremor")
                            GuideSwatch(Color(0xFFF59E0B), "MED")
                            GuideSwatch(Color(0xFFEC4899), "RAD")
                            GuideSwatch(Color(0xFF22C55E), "ULN")
                            GuideSwatch(Color(0xFF2DD4BF), "Adapt %")
                        }
                    }
                }
                GuideEntryRow(
                    title = "5-Slot Presets",
                    badge = "On-device",
                    badgeBg = Color(0xFF1E293B),
                    badgeFg = Color(0xFFCBD5E1),
                    description = "Save, rename, overwrite, clear, and recall up to 5 complete configurations. Recall sends paced multi-packet updates so mode transitions never overwrite your saved intensity ceilings."
                )
                GuideEntryRow(
                    title = "Safety & Session Controls",
                    badge = "Hardware-enforced",
                    badgeBg = Color(0xFF1E293B),
                    badgeFg = Color(0xFFCBD5E1),
                    description = "• Pause: Stops pulses while keeping the 80 V rail armed for instant resume.\n• Suspend HV: Powers down +12 V and 80 V rails while keeping BLE & IMU active.\n• 15-min Timer: Auto-pauses at 00:00 and prompts for a 1–5 comfort rating.\n• USB-C Lockout: Plugging in USB-C latches HV rails off for galvanic isolation."
                )
            }
        }
                } else if (guidePage == 1) {
                    item {
                        GuideSectionCard(title = "Quick-Pick by Goal", subtitle = "Condition & Hardware") {
                            GuideEntryRow(
                                title = "Essential Tremor (Active / Postural)",
                                badge = "V6 Rev B",
                                badgeBg = Color(0xFF0C4A6E),
                                badgeFg = Color(0xFFBAE6FD),
                                description = "FES + GYRO or BMFLC tracker + Auto Phase (PRC 32 s) for immediate mechanical counter-activation."
                            )
                            GuideEntryRow(
                                title = "Essential Tremor (Wrist Sensory)",
                                badge = "Rev E / Mux",
                                badgeBg = Color(0xFF134E4A),
                                badgeFg = Color(0xFF99F6E4),
                                description = "TPNS 2-Ch, CR 3-Ch, or TAPS Alt + Cal 10s + independent per-nerve ceilings (≤ 180 µs)."
                            )
                            GuideEntryRow(
                                title = "Parkinsonian Rest Tremor (4–6 Hz)",
                                badge = "V6 / Rev E",
                                badgeBg = Color(0xFF0C4A6E),
                                badgeFg = Color(0xFFBAE6FD),
                                description = "FES (or Phase Alt on mux) + GYRO or BMFLC tracker to capture rotational “pill-rolling” tremor cleanly."
                            )
                            GuideEntryRow(
                                title = "Tourette Syndrome / Tic Urges",
                                badge = "V6 / Rev E",
                                badgeBg = Color(0xFF451A03),
                                badgeFg = Color(0xFFFDE68A),
                                description = "NEURO (1-Ch MED) at 10–12 Hz + Ramp: ON + optional Jitter: ON (Neupulse-style sensory entrainment)."
                            )
                            GuideEntryRow(
                                title = "Low-Fatigue / Sub-Motor Stabilization",
                                badge = "V6 / Rev E",
                                badgeBg = Color(0xFF134E4A),
                                badgeFg = Color(0xFF99F6E4),
                                description = "SR Noise (≤ 60 µs) + Adapt: ON for gentle stochastic-resonance proprioceptive boost."
                            )
                            GuideEntryRow(
                                title = "Focal Hand Dystonia / Retraining",
                                badge = "V6 / Rev E",
                                badgeBg = Color(0xFF451A03),
                                badgeFg = Color(0xFFFDE68A),
                                description = "Gentle sub-motor NEURO (10–20 Hz) or CR 3-Ch + Ramp: ON."
                            )
                        }
                    }

                    item {
                        GuideSectionCard(title = "Mode Reasoning & Benefits", subtitle = "FES | NEURO | TPNS") {
                            GuideEntryRow(
                                title = "FES (Closed-Loop Counter-Phase)",
                                badge = "≤ 500 µs",
                                badgeBg = Color(0xFF0C4A6E),
                                badgeFg = Color(0xFFBAE6FD),
                                description = "Opposes involuntary forearm bursts at peak tremor phase using EMD lag compensation; gives immediate mechanical dampening and stays silent when calm. Trade-off: faster muscle fatigue; harder above 8 Hz."
                            )
                            GuideEntryRow(
                                title = "NEURO (1-Ch Median Entrainment)",
                                badge = "≤ 180 µs",
                                badgeBg = Color(0xFF451A03),
                                badgeFg = Color(0xFFFDE68A),
                                description = "Steady 5–20 Hz (1 s ON / 2 s OFF) volar-wrist sensory volleys modulate CSTC excitability with low fatigue and zero mux hardware required."
                            )
                            GuideEntryRow(
                                title = "2-Ch MED↔RAD & 3-Ch Rotate",
                                badge = "2–3 Ch Mux",
                                badgeBg = Color(0xFF134E4A),
                                badgeFg = Color(0xFF99F6E4),
                                description = "Splits duty cycle across 2 or 3 wrist nerves during 2 s silent gaps, reducing single-site skin irritation and habituation while engaging broader afferent pathways."
                            )
                            GuideEntryRow(
                                title = "Phase Alt (MED / RAD ±180°)",
                                badge = "≤ 8 Hz",
                                badgeBg = Color(0xFF0C4A6E),
                                badgeFg = Color(0xFFBAE6FD),
                                description = "Pairs phase-locked timing with alternating nerves to target flexor/extensor reciprocal inhibition; gated off above 8 Hz for clean PhotoMOS dead-time."
                            )
                            GuideEntryRow(
                                title = "CR 3-Ch (Coordinated Reset)",
                                badge = "3 ON / 2 Off",
                                badgeBg = Color(0xFF134E4A),
                                badgeFg = Color(0xFF99F6E4),
                                description = "Fisher–Yates shuffled 3-nerve sequences with 2 silent reset cycles avoid locking oscillators into a new rhythm and aim for longer carryover desynchronization."
                            )
                            GuideEntryRow(
                                title = "SR Noise (Stochastic Resonance)",
                                badge = "≤ 60 µs",
                                badgeBg = Color(0xFF1E293B),
                                badgeFg = Color(0xFFCBD5E1),
                                description = "Sub-motor Poisson-like pulses (25–200 ms, ≥ 25 ms floor) add weak sensory noise to improve proprioceptive signal-to-noise with near-zero fatigue; works on V6 Rev B & Rev E."
                            )
                            GuideEntryRow(
                                title = "TAPS Alt (Calibrated Burst Alt)",
                                badge = "Cal Hz",
                                badgeBg = Color(0xFF451A03),
                                badgeFg = Color(0xFFFDE68A),
                                description = "Alternates MED ↔ RAD bursts at your Cal 10s-measured tremor rate (3.5–6.25 Hz, 40 Hz max) to disrupt central tremor pacemakers (best with Rev D/E current limit; start 20–60 µs on fixed 24 mA V6)."
                            )
                        }
                    }

                    item {
                        GuideSectionCard(title = "Tuning & Comfort Reasoning", subtitle = "Options") {
                            GuideEntryRow(
                                title = "5 µs Steps (<60 µs) & 180 µs Wrist Cap",
                                badge = "Fine trim",
                                badgeBg = Color(0xFF1E293B),
                                badgeFg = Color(0xFFCBD5E1),
                                description = "At 24 mA, 20 → 30 µs is +50% charge; 5 µs steps below 60 µs enable smooth threshold titration while capping wrist modes at 180 µs (keeping 500 µs for forearm FES)."
                            )
                            GuideEntryRow(
                                title = "EMD Delay & Phase Offset",
                                badge = "FES / Phase Alt",
                                badgeBg = Color(0xFF0C4A6E),
                                badgeFg = Color(0xFFBAE6FD),
                                description = "Advances trigger timing (ω × τ_emd) so muscle force peaks at the intended counter-phase rather than arriving late and reinforcing tremor."
                            )
                            GuideEntryRow(
                                title = "Jitter (±35%) & Ramp (250 ms)",
                                badge = "Rhythmic",
                                badgeBg = Color(0xFF451A03),
                                badgeFg = Color(0xFFFDE68A),
                                description = "Jitter breaks periodic sensory habituation (≥ 25 ms safety floor); Ramp linearly fades 20 µs → target → 20 µs to eliminate sharp burst-onset “zap” sensations."
                            )
                            GuideEntryRow(
                                title = "Adapt (20–100%, ≥20 µs Floor)",
                                badge = "Closed-loop",
                                badgeBg = Color(0xFF134E4A),
                                badgeFg = Color(0xFF99F6E4),
                                description = "ADAPT v2.0 + Multi-Knob + Nerve Weight + HW Adapt: fast flare attack with slow quiet decay (15/30/60/120 s), OFF-window & artifact-filtered sensing, and ΔPwr rebound guard. Multi-Knob adds rest extension (2→4→6 s), habituation Jitter/FREQ ±1 Hz, ±15° micro-PRC, and live TAPS Alt rate. Nerve Weight biases TPNS drive toward the strongest-responding nerve (≤100%). On Rev E, HW Adapt scales MCP4728 peak current first while trimming 74–80 V HV headroom. Too Strong / No Effect trims comfort ±10% live. Floored at ≥ 20 µs."
                            )
                            GuideEntryRow(
                                title = "Per-Nerve Ceilings (MED / RAD / ULN)",
                                badge = "20–180 µs",
                                badgeBg = Color(0xFF1E293B),
                                badgeFg = Color(0xFFCBD5E1),
                                description = "Compensates for skin thickness and nerve-depth differences around the wrist so each nerve sits at its own comfortable threshold."
                            )
                        }
                    }

                    item {
                        GuideSectionCard(title = "Trackers, Calibration & Rev D/E", subtitle = "Advanced") {
                            GuideEntryRow(
                                title = "SPLL / GYRO / BMFLC",
                                badge = "3 Trackers",
                                badgeBg = Color(0xFF451A03),
                                badgeFg = Color(0xFFFDE68A),
                                description = "SPLL is low-overhead linear accel tracking; GYRO fuses 3-axis angular rate so rotational wrist tremor tracks cleanly without gravity noise; BMFLC (17-bin adaptive harmonic bank) delivers near-zero phase lag during frequency drift."
                            )
                            GuideEntryRow(
                                title = "Calibrate (10s FFT)",
                                badge = "Output OFF",
                                badgeBg = Color(0xFF0C4A6E),
                                badgeFg = Color(0xFFBAE6FD),
                                description = "Measures true 4–12 Hz peak and baseline power via 33-bin Goertzel DFT to personalize Adapt, tracker seeding, and TAPS Alt rate without guesswork."
                            )
                            GuideEntryRow(
                                title = "Auto Phase (PRC 32 s)",
                                badge = "8 Angles",
                                badgeBg = Color(0xFF0C4A6E),
                                badgeFg = Color(0xFFBAE6FD),
                                description = "Automatically sweeps 0°–315° in 45° steps (0.5 s settle + 3.5 s average) in FES/Phase Alt and saves the lowest-tremor phase to NVS."
                            )
                            GuideEntryRow(
                                title = "MCP4728 (0.5–10 mA, 74–80 V) & ADS1015",
                                badge = "Rev D / E",
                                badgeBg = Color(0xFF134E4A),
                                badgeFg = Color(0xFF99F6E4),
                                description = "Electronic current limiting unlocks true low-mA SR/TAPS comfort; HV trim lowers power draw; SENSE_TAP open-lead guard auto-pauses on loose electrodes before re-seating causes a shock."
                            )
                        }
                    }

                    item {
                        GuideSectionCard(title = "Prototype & Safety Reminder", subtitle = "Important") {
                            GuideEntryRow(
                                title = "Research Prototype Notice",
                                badge = "Not medical",
                                badgeBg = Color(0xFF1E293B),
                                badgeFg = Color(0xFFCBD5E1),
                                description = "Open-source research prototype, not a certified medical device. Always test on dummy load resistors first. Never attach electrodes while USB-C is connected (PIN_USB_DET latches HV off for galvanic isolation) or across the chest, neck, head, broken skin, or implanted devices."
                            )
                        }
                    }
                } else {
                    item {
                        GuideSectionCard(title = "Electrode Placement Layouts", subtitle = "4 Layouts") {
                            GuideEntryRow(
                                title = "Layout 1 — FES (Dorsal Forearm)",
                                badge = "20–500 µs",
                                badgeBg = Color(0xFF0C4A6E),
                                badgeFg = Color(0xFFBAE6FD),
                                description = "Two 30×30–40×40 mm pads along the dorsal extensor muscle belly (2–3 cm clear skin gap). Use GYRO or BMFLC + Auto Phase (32 s) to tune anti-phase counteraction."
                            )
                            GuideEntryRow(
                                title = "Layout 2 — NEURO & SR Noise (1-Ch MED)",
                                badge = "40 µs • ≤180 µs",
                                badgeBg = Color(0xFF451A03),
                                badgeFg = Color(0xFFFDE68A),
                                description = "Two 20–25 mm pads over volar wrist median nerve (1–2 cm proximal to crease, 1.5–2 cm gap). Target crisp thumb/index/middle tingle (shift toward thumb if pinky tingles). SR Noise uses ≤ 60 µs."
                            )
                            GuideEntryRow(
                                title = "Layout 3 — 2-Ch TPNS (MED + RAD + COM)",
                                badge = "Shared ELEC_B",
                                badgeBg = Color(0xFF134E4A),
                                badgeFg = Color(0xFF99F6E4),
                                description = "MED (volar center, J2), RAD (thumb/radial edge, J3), and larger 30×50 mm dorsal COM return (ELEC_B). Keep ≥ 10–15 mm gaps. Used by TPNS 2-Ch, Phase Alt (≤ 8 Hz), and TAPS Alt."
                            )
                            GuideEntryRow(
                                title = "Layout 4 — 3-Ch Clock Face (Right Wrist)",
                                badge = "3-Ch / CR",
                                badgeBg = Color(0xFF052E16),
                                badgeFg = Color(0xFFBBF7D0),
                                description = "12:00 COM (30×50 mm dorsal), 6:00 MED (J2), 9:00 RAD (J3), 3:00 ULN (J4) — 20–25 mm active pads with ≥ 10–15 mm insulating gaps."
                            )
                        }
                    }
                    item {
                        GuideSectionCard(title = "4-Snap Elastic Wristband Rules", subtitle = "80 V Safety") {
                            GuideEntryRow(
                                title = "Zero Exposed Outer Metal",
                                badge = "Critical",
                                badgeBg = Color(0xFF4C0519),
                                badgeFg = Color(0xFFFECDD3),
                                description = "Mount 3.5–3.9 mm female sockets facing skin for hydrogel pads. Shroud all outer snap faces/joints with PVC/silicone boots plus an insulating outer layer so 80 V can never cause an arm-to-arm shock."
                            )
                            GuideEntryRow(
                                title = "Wiring & Dry Pads",
                                badge = "Build Tip",
                                badgeBg = Color(0xFF1E293B),
                                badgeFg = Color(0xFFCBD5E1),
                                description = "Route 26–28 AWG silicone wire in a zig-zag S-wave between elastic layers for strain relief. For dry conductive-silicone/silver-fabric pads, lightly mist water or ECG gel to lower impedance for ADS1015 contact guard."
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideSectionCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                Text(subtitle, color = Color(0xFF2DD4BF), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            content()
        }
    }
}

@Composable
private fun GuideEntryRow(
    title: String,
    badge: String,
    badgeBg: Color,
    badgeFg: Color,
    description: String
) {
    Surface(
        color = Color(0xFF0F172A),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Surface(color = badgeBg, shape = RoundedCornerShape(999.dp)) {
                    Text(
                        badge,
                        color = badgeFg,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                description,
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun GuideSwatch(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(label, color = Color(0xFFCBD5E1), fontSize = 11.sp)
    }
}
