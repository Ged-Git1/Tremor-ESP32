package com.tremoresp32.phone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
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
private val ColorStimBar = Color(0x88F59E0B)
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
                        icon = { Icon(Icons.Default.Folder, contentDescription = "Recordings") },
                        label = {
                            Text(
                                if (state.isRecording) "Recording •" else "Recordings (${state.savedRecordings.size})"
                            )
                        }
                    )
                }
            }
        ) { innerPadding ->
            if (selectedTab == 0) {
                DashboardTab(
                    state = state,
                    modifier = Modifier.padding(innerPadding),
                    onStartRecording = onStartRecording,
                    onStopRecording = onStopRecording
                )
            } else {
                RecordingsTab(
                    state = state,
                    modifier = Modifier.padding(innerPadding),
                    onStartRecording = onStartRecording,
                    onStopRecording = onStopRecording,
                    onShareRecording = onShareRecording,
                    onDeleteRecording = onDeleteRecording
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

                    OutlinedButton(
                        onClick = { TremorRepository.sendCommand("MODE,TOGGLE") },
                        enabled = connected,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (latest.neuromodMode) {
                                val hz = latest.trackedHz.toInt().coerceIn(5, 20)
                                "Mode: NEURO $hz Hz  →  Switch to FES"
                            } else {
                                "Mode: FES Tremor  →  Switch to NEURO"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // 4. Intensity & EMD Tuning
        item {
            TuningCard(
                enabled = connected,
                latest = latest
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
                            val modeStr = if (latest.neuromodMode) "NEURO 10 Hz" else "FES Tremor"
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
                Text("Cyan: Tremor m/s²  •  Amber: Stim µs", color = Color(0xFF64748B), fontSize = 11.sp)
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
                val barFrac = (s.activePulseWidthUs / 500f).coerceIn(0.12f, 1f)
                val barH = h * barFrac
                drawLine(
                    color = ColorStimBar,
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
    }
}

@Composable
private fun TuningCard(
    enabled: Boolean,
    latest: TelemetrySample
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

            TuningRow(
                label = "Intensity (Pulse Width)",
                valueText = "${latest.intensityLimitUs} µs",
                value = latest.intensityLimitUs.toFloat(),
                range = 20f..500f,
                step = 10,
                enabled = enabled,
                onNewValue = { v -> TremorRepository.sendCommand("INT,$v") }
            )

            if (!latest.neuromodMode) {
                TuningRow(
                    label = "EMD Phase Advance",
                    valueText = "${latest.emdMs} ms",
                    value = latest.emdMs.toFloat(),
                    range = 10f..120f,
                    step = 5,
                    enabled = enabled,
                    onNewValue = { v -> TremorRepository.sendCommand("EMD,$v") }
                )
            } else {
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

@Composable
private fun TuningRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Int,
    enabled: Boolean,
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
                    val next = (value.roundToInt() - step).coerceAtLeast(range.start.roundToInt())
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
                    val next = (value.roundToInt() + step).coerceAtMost(range.endInclusive.roundToInt())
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
