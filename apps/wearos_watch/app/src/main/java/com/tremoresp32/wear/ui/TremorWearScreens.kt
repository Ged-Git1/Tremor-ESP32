package com.tremoresp32.wear.ui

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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CompactChip
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import com.tremoresp32.wear.ble.ConnectionState
import com.tremoresp32.wear.ble.DeviceBannerState
import com.tremoresp32.wear.ble.TelemetrySample
import com.tremoresp32.wear.ble.TremorRepository
import com.tremoresp32.wear.ble.TremorUiState
import com.tremoresp32.wear.data.PresetStore
import kotlin.math.abs

private val ColorActive = Color(0xFF22C55E)
private val ColorStandby = Color(0xFF38BDF8)
private val ColorPaused = Color(0xFFF59E0B)
private val ColorSuspended = Color(0xFFFB923C)
private val ColorFault = Color(0xFFEF4444)
private val ColorOffline = Color(0xFF64748B)
private val ColorCardBg = Color(0xFF1E293B)
private val ColorStimMed = Color(0x8CF59E0B)
private val ColorStimRad = Color(0x94EC4899)
private val ColorStimUln = Color(0x8C22C55E)
private val ColorWaveform = Color(0xFF38BDF8)

@Composable
fun TremorWearApp(
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit
) {
    val state by TremorRepository.uiState.collectAsState()
    val pagerState = rememberPagerState(pageCount = { 8 })

    MaterialTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> ControlScreen(
                        state = state,
                        onConnectClick = onConnectClick,
                        onDisconnectClick = onDisconnectClick
                    )
                    1 -> GraphScreen(state = state)
                    2 -> TuningScreen(state = state)
                    3 -> AdaptiveScreen(state = state)
                    4 -> PresetsScreen(state = state)
                    5 -> GuideScreen()
                    6 -> GuideBenefitsScreen()
                    7 -> GuidePlacementScreen()
                }
            }

            // Minimal bottom page indicator dots (Controls | Graph | Tuning | Adaptive | Presets | Guide | Why | Placement)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(8) { idx ->
                    val selected = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .size(if (selected) 6.dp else 4.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color(0xFF475569))
                    )
                }
            }
        }
    }
}

@Composable
private fun ControlScreen(
    state: TremorUiState,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit
) {
    val listState = rememberScalingLazyListState()
    val connected = state.connectionState == ConnectionState.CONNECTED
    val latest = state.latest

    Scaffold(
        timeText = { TimeText() },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = 26.dp, bottom = 22.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Live Status Pill + Telemetry Summary
            item {
                StatusHeaderCard(state)
            }

            if (!connected) {
                item {
                    val busy = state.connectionState == ConnectionState.SCANNING ||
                        state.connectionState == ConnectionState.CONNECTING
                    Chip(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onConnectClick,
                        enabled = !busy,
                        colors = ChipDefaults.primaryChipColors(
                            backgroundColor = ColorStandby,
                            contentColor = Color.Black
                        ),
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Bluetooth,
                                contentDescription = "Connect",
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = {
                            Text(
                                text = when (state.connectionState) {
                                    ConnectionState.SCANNING -> "Scanning..."
                                    ConnectionState.CONNECTING -> "Connecting..."
                                    else -> "Connect Tremor-S3"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            } else {
                // 2. Primary Action: Pause / Resume
                item {
                    val canResume = latest.paused || latest.suspended
                    Chip(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (canResume) {
                                TremorRepository.sendCommand("RESUME")
                            } else {
                                TremorRepository.sendCommand("PAUSE")
                            }
                        },
                        enabled = !latest.fault,
                        colors = ChipDefaults.primaryChipColors(
                            backgroundColor = if (canResume) ColorActive else ColorPaused,
                            contentColor = Color.Black
                        ),
                        icon = {
                            Icon(
                                imageVector = if (canResume) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = if (canResume) "Resume" else "Pause",
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        label = {
                            Text(
                                text = when {
                                    latest.suspended -> "Resume (Re-arm HV)"
                                    latest.paused -> "Resume"
                                    else -> "Pause"
                                },
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        },
                        secondaryLabel = {
                            Text(
                                text = when {
                                    latest.suspended -> "Soft-start 80V rail"
                                    latest.paused -> "HV armed • instant"
                                    else -> "Soft pause • HV armed"
                                },
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    )
                }

                // 3. Full HV Suspend (Power down +12V & 80V rails)
                item {
                    Chip(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { TremorRepository.sendCommand("SUSPEND") },
                        enabled = !latest.suspended && !latest.fault,
                        colors = ChipDefaults.secondaryChipColors(
                            backgroundColor = if (latest.suspended) Color(0xFF334155) else Color(0xFF7C2D12),
                            contentColor = Color.White
                        ),
                        icon = {
                            Icon(
                                imageVector = Icons.Default.PowerSettingsNew,
                                contentDescription = "Suspend HV",
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (latest.suspended) "HV Suspended" else "Suspend (HV Off)",
                                maxLines = 1
                            )
                        },
                        secondaryLabel = {
                            Text(
                                text = if (latest.suspended) "80V & 12V rails OFF" else "Powers down 80V rail",
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    )
                }

                // 4. Mode Cycle (FES -> NEURO -> TPNS -> FES on TPNS firmware; FES <-> NEURO otherwise)
                item {
                    val modeLabel = when {
                        !latest.neuromodMode -> "Mode: FES"
                        state.isTpnsMode -> "Mode: TPNS"
                        else -> "Mode: NEURO"
                    }
                    val modeSub = if (!state.isTpnsCapable) {
                        if (latest.neuromodMode) "Now: 1-Ch MED • Tap → FES" else "Now: FES Tremor • Tap → NEURO"
                    } else when {
                        !latest.neuromodMode -> "FES Tremor • Tap → NEURO"
                        state.isNeuroMode -> "1-Ch MED • Tap → TPNS"
                        state.tpnsPattern == 3 -> "TPNS 3-Ch • Tap → FES"
                        state.tpnsPattern == 4 -> "Phase Alt • Tap → FES"
                        else -> "TPNS 2-Ch • Tap → FES"
                    }
                    Chip(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { TremorRepository.cycleTopMode() },
                        colors = ChipDefaults.secondaryChipColors(
                            backgroundColor = ColorCardBg,
                            contentColor = Color.White
                        ),
                        icon = {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = "Switch Mode",
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(text = modeLabel, maxLines = 1) },
                        secondaryLabel = { Text(text = modeSub, fontSize = 10.sp, maxLines = 1) }
                    )
                }

                // 5. Explicit Disconnect (stops background foreground service)
                item {
                    Chip(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onDisconnectClick,
                        colors = ChipDefaults.secondaryChipColors(
                            backgroundColor = Color(0xFF1F2937),
                            contentColor = Color(0xFFCBD5E1)
                        ),
                        icon = {
                            Icon(
                                imageVector = Icons.Default.BluetoothDisabled,
                                contentDescription = "Disconnect",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(text = "Disconnect", maxLines = 1)
                        }
                    )
                }
            }

            // Optional status message toast line
            state.lastMessage?.let { msg ->
                item {
                    Text(
                        text = msg,
                        color = Color(0xFF94A3B8),
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusHeaderCard(state: TremorUiState) {
    val latest = state.latest
    val (label, badgeColor) = when (state.bannerState) {
        DeviceBannerState.ACTIVE -> "ACTIVE" to ColorActive
        DeviceBannerState.STANDBY -> "STANDBY" to ColorStandby
        DeviceBannerState.PAUSED -> "PAUSED" to ColorPaused
        DeviceBannerState.SUSPENDED -> "SUSPENDED" to ColorSuspended
        DeviceBannerState.CHARGING -> (if (latest.isChargeFull) "FULL" else "CHARGING") to ColorActive
        DeviceBannerState.FAULT -> "FAULT!" to ColorFault
        DeviceBannerState.SCANNING -> "SCANNING" to ColorStandby
        DeviceBannerState.CONNECTING -> "LINKING" to ColorStandby
        DeviceBannerState.OFFLINE -> "OFFLINE" to ColorOffline
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ColorCardBg)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(badgeColor)
            )
            Text(
                text = label,
                color = badgeColor,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            if (state.connectionState == ConnectionState.CONNECTED) {
                Text(
                    text = if (latest.neuromodMode) "• NEURO" else "• FES",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (state.connectionState == ConnectionState.CONNECTED) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "${"%.1f".format(latest.hvBusVolts)}V  •  ${"%.1f".format(latest.trackedHz)}Hz  •  ${latest.intensityLimitUs}µs",
                color = Color(0xFFCBD5E1),
                fontSize = 11.sp,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(3.dp))
            val battColor = when {
                latest.isChargeFull -> ColorActive
                latest.isCharging -> ColorPaused
                latest.hasBatteryGauge && latest.battPct <= 20 -> ColorFault
                latest.hasBatteryGauge && latest.battPct <= 35 -> ColorPaused
                else -> Color(0xFF94A3B8)
            }
            val battText = when {
                latest.isChargeFull && latest.hasBatteryGauge ->
                    "Full • ${latest.battPct}% (${"%.2f".format(latest.battMv / 1000f)}V)"
                latest.isChargeFull -> "USB Full"
                latest.isCharging && latest.hasBatteryGauge ->
                    "Charging • ${latest.battPct}% (${"%.2f".format(latest.battMv / 1000f)}V)"
                latest.isCharging -> "USB Charging"
                latest.hasBatteryGauge ->
                    "${latest.battPct}% (${"%.2f".format(latest.battMv / 1000f)}V)"
                else -> "On Battery"
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (latest.isUsbConnected) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                    contentDescription = "Battery",
                    tint = battColor,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = battText,
                    color = battColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
            val timerColor = when {
                latest.paused -> ColorPaused
                latest.suspended || latest.fault || latest.isUsbConnected -> Color(0xFF94A3B8)
                latest.sessionRemSec <= 120 -> ColorPaused
                else -> Color(0xFFCBD5E1)
            }
            val timerText = when {
                latest.paused -> "Paused • ${latest.sessionRemainingFormatted}"
                latest.suspended || latest.fault || latest.isUsbConnected -> "Limit ${latest.sessionRemainingFormatted}"
                else -> "Session ${latest.sessionRemainingFormatted}"
            }
            Text(
                text = timerText,
                color = timerColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GraphScreen(state: TremorUiState) {
    val latest = state.latest
    val history = state.history

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 18.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top diagnostic header
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (latest.neuromodMode) "NEURO 10Hz" else "FES MONITOR",
                    color = Color(0xFF94A3B8),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${"%.2f".format(latest.trackedHz)} Hz",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (latest.locked) "LOCK" else "FREE",
                        color = if (latest.locked) ColorActive else Color(0xFF64748B),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${"%.0f".format(latest.hvBusVolts)}V",
                        color = if (latest.armed) ColorStandby else ColorSuspended,
                        fontSize = 12.sp
                    )
                }
            }

            // Live scrolling waveform (tremorAcc + mux-color-coded stimulation bars)
            TremorWaveformCanvas(
                samples = history,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 6.dp, bottom = 3.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0F172A))
            )

            // Compact mux color legend
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 3.dp)
            ) {
                WearLegendDot(Color(0xFFF59E0B), "MED")
                WearLegendDot(Color(0xFFEC4899), "RAD")
                WearLegendDot(Color(0xFF22C55E), "ULN")
            }

            // Bottom live metrics
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                MiniStat(label = "ACC", value = "${"%.2f".format(latest.tremorAcc)}")
                MiniStat(
                    label = "PULSE",
                    value = if (latest.triggering) "${latest.activePulseWidthUs}µs" else "0µs",
                    valueColor = if (latest.triggering) ColorPaused else Color(0xFF94A3B8)
                )
                MiniStat(
                    label = "STATE",
                    value = state.bannerState.name.take(5),
                    valueColor = when (state.bannerState) {
                        DeviceBannerState.ACTIVE -> ColorActive
                        DeviceBannerState.CHARGING -> ColorActive
                        DeviceBannerState.PAUSED -> ColorPaused
                        DeviceBannerState.SUSPENDED -> ColorSuspended
                        DeviceBannerState.FAULT -> ColorFault
                        else -> ColorStandby
                    }
                )
            }
        }
    }
}

@Composable
private fun TremorWaveformCanvas(
    samples: List<TelemetrySample>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f

        // Dynamic auto-range (minimum ±2.0 m/s² to match MAX_TREMOR_ACCEL)
        val peak = samples.maxOfOrNull { abs(it.tremorAcc) } ?: 2.0f
        val maxAbs = maxOf(2.0f, peak * 1.15f)

        // Zero axis & ±0.40 m/s² tremor threshold guides
        drawLine(
            color = Color(0xFF334155),
            start = Offset(0f, midY),
            end = Offset(w, midY),
            strokeWidth = 1f
        )
        val threshOffset = (0.40f / maxAbs) * (h * 0.44f)
        drawLine(
            color = Color(0x4438BDF8),
            start = Offset(0f, midY - threshOffset),
            end = Offset(w, midY - threshOffset),
            strokeWidth = 1f
        )
        drawLine(
            color = Color(0x4438BDF8),
            start = Offset(0f, midY + threshOffset),
            end = Offset(w, midY + threshOffset),
            strokeWidth = 1f
        )

        if (samples.size < 2) return@Canvas

        val stepX = w / (samples.size - 1).coerceAtLeast(1)
        val path = Path()

        samples.forEachIndexed { idx, s ->
            val x = idx * stepX
            val norm = (s.tremorAcc / maxAbs).coerceIn(-1f, 1f)
            val y = midY - norm * (h * 0.44f)

            // Stimulation overlay bar (color-coded by active mux channel)
            if (s.triggering && s.activePulseWidthUs > 0) {
                val maxBarUs = if (s.neuromodMode) 180f else 500f
                val barFrac = (s.activePulseWidthUs / maxBarUs).coerceIn(0.15f, 1f)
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
                    strokeWidth = maxOf(2f, stepX)
                )
            }

            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = ColorWaveform,
            style = Stroke(width = 2.4f, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun MiniStat(
    label: String,
    value: String,
    valueColor: Color = Color.White
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, color = Color(0xFF64748B), fontSize = 9.sp)
        Text(text = value, color = valueColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TuningScreen(state: TremorUiState) {
    val listState = rememberScalingLazyListState()
    val connected = state.connectionState == ConnectionState.CONNECTED
    val latest = state.latest

    Scaffold(
        timeText = { TimeText() },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = 26.dp, bottom = 22.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Text(
                    text = "Tuning",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Intensity (20..500 us FES, 20..180 us NEURO/TPNS; 5 us steps below 60 us)
            item {
                val maxPulseUs = if (latest.neuromodMode) 180 else 500
                val shownPulseUs = latest.intensityLimitUs.coerceIn(20, maxPulseUs)
                StepperRow(
                    title = "Intensity",
                    valueText = "$shownPulseUs µs",
                    enabled = connected,
                    canDec = shownPulseUs > 20,
                    canInc = shownPulseUs < maxPulseUs,
                    onDec = {
                        val next = stepPulseUsDown(shownPulseUs, maxPulseUs)
                        TremorRepository.sendCommand("INT,$next")
                    },
                    onInc = {
                        val next = stepPulseUsUp(shownPulseUs, maxPulseUs)
                        TremorRepository.sendCommand("INT,$next")
                    }
                )
            }

            // FES / Phase Alt: EMD Delay (10..120 ms, step 5 ms)
            // NEURO / TPNS 2-Ch / TPNS 3-Ch: Frequency (5..20 Hz, step 1 Hz)
            if (state.isPhaseMode) {
                item {
                    StepperRow(
                        title = "EMD Delay",
                        valueText = "${latest.emdMs} ms",
                        enabled = connected,
                        canDec = latest.emdMs > 10,
                        canInc = latest.emdMs < 120,
                        onDec = {
                            val next = (latest.emdMs - 5).coerceAtLeast(10)
                            TremorRepository.sendCommand("EMD,$next")
                        },
                        onInc = {
                            val next = (latest.emdMs + 5).coerceAtMost(120)
                            TremorRepository.sendCommand("EMD,$next")
                        }
                    )
                }
            } else if (state.tpnsPattern in listOf(0, 2, 3, 5)) {
                val neuroHz = state.neuroFreqHz.coerceIn(5, 20)
                item {
                    StepperRow(
                        title = "Frequency",
                        valueText = "$neuroHz Hz",
                        enabled = connected,
                        canDec = neuroHz > 5,
                        canInc = neuroHz < 20,
                        onDec = {
                            val next = (neuroHz - 1).coerceAtLeast(5)
                            TremorRepository.sendCommand("FREQ,$next")
                        },
                        onInc = {
                            val next = (neuroHz + 1).coerceAtMost(20)
                            TremorRepository.sendCommand("FREQ,$next")
                        }
                    )
                }
            }

            // Therapy quick actions (V8.4+ / TPNS firmware)
            if (state.isTpnsCapable) {
                if (state.isTpnsMode) {
                    item {
                        val (patLabel, nextCmd) = when (state.tpnsPattern) {
                            3 -> "TPNS 3-Ch" to "MODE,TPNS_PHASE"
                            4 -> "Phase Alt" to "MODE,TPNS_CR"
                            5 -> "CR 3-Ch" to "MODE,TPNS_SR"
                            6 -> "SR Noise" to "MODE,TPNS_TAPS"
                            7 -> "TAPS Alt" to "MODE,TPNS2"
                            else -> "TPNS 2-Ch" to "MODE,TPNS3"
                        }
                        Chip(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { TremorRepository.sendCommand(nextCmd) },
                            enabled = connected,
                            colors = ChipDefaults.secondaryChipColors(
                                backgroundColor = Color(0xFF0D9488),
                                contentColor = Color.White
                            ),
                            label = { Text("Pattern: $patLabel", maxLines = 1) },
                            secondaryLabel = { Text("Tap to cycle", fontSize = 10.sp) }
                        )
                    }
                }
                if (state.isJitterRelevant) {
                    item {
                        Chip(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { TremorRepository.sendCommand("JITTER,TOGGLE") },
                            enabled = connected,
                            colors = ChipDefaults.secondaryChipColors(
                                backgroundColor = if (latest.jitterOn) Color(0xFF0D9488) else ColorCardBg,
                                contentColor = Color.White
                            ),
                            label = { Text(if (latest.jitterOn) "Jitter: ON" else "Jitter: OFF", maxLines = 1) }
                        )
                    }
                }
                item {
                    Chip(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { TremorRepository.sendCommand("CAL") },
                        enabled = connected,
                        colors = ChipDefaults.secondaryChipColors(
                            backgroundColor = ColorCardBg,
                            contentColor = Color.White
                        ),
                        label = { Text("Calibrate 10s", maxLines = 1) },
                        secondaryLabel = { Text("Ch ${latest.muxChannelName} • Pwr ${"%.2f".format(latest.bandPwr)}", fontSize = 10.sp) }
                    )
                }
            }

            // Refresh JSON snapshot & show firmware version
            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { TremorRepository.sendCommand("GET") },
                    enabled = connected,
                    colors = ChipDefaults.secondaryChipColors(
                        backgroundColor = ColorCardBg,
                        contentColor = Color.White
                    ),
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Sync",
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Sync Status", maxLines = 1) },
                    secondaryLabel = if (state.firmwareVersion.isNotEmpty()) {
                        { Text("FW ${state.firmwareVersion}", fontSize = 10.sp) }
                    } else {
                        null
                    }
                )
            }
        }
    }
}

@Composable
private fun WearLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color)
        )
        Text(text = label, color = Color(0xFF94A3B8), fontSize = 8.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PresetsScreen(state: TremorUiState) {
    val listState = rememberScalingLazyListState()
    val connected = state.connectionState == ConnectionState.CONNECTED

    Scaffold(
        timeText = { TimeText() },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = 26.dp, bottom = 24.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Text(
                    text = "PRESETS (${state.presets.count { it != null }}/5)",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            items(PresetStore.SLOT_COUNT) { slotIndex ->
                val preset = state.presets.getOrNull(slotIndex)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ColorCardBg)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Chip(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { TremorRepository.recallPreset(slotIndex) },
                        enabled = preset != null && connected,
                        colors = ChipDefaults.primaryChipColors(
                            backgroundColor = if (preset != null) Color(0xFF0D9488) else Color(0xFF334155),
                            contentColor = Color.White
                        ),
                        label = {
                            Text(
                                text = if (preset != null) {
                                    "S${slotIndex + 1} • ${preset.modeLabel()} ${preset.intensityUs}µs"
                                } else {
                                    "Slot ${slotIndex + 1} • Empty"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        secondaryLabel = if (preset != null) {
                            {
                                Text(
                                    text = preset.shortSummary(),
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            null
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                    ) {
                        CompactChip(
                            onClick = { TremorRepository.savePreset(slotIndex) },
                            colors = ChipDefaults.secondaryChipColors(
                                backgroundColor = Color(0xFF0F172A),
                                contentColor = ColorStandby
                            ),
                            label = {
                                Text(
                                    text = if (preset == null) "Save" else "Overwrite",
                                    fontSize = 10.sp
                                )
                            }
                        )
                        if (preset != null) {
                            CompactChip(
                                onClick = { TremorRepository.clearPreset(slotIndex) },
                                colors = ChipDefaults.secondaryChipColors(
                                    backgroundColor = Color(0xFF0F172A),
                                    contentColor = Color(0xFF94A3B8)
                                ),
                                label = { Text("Clear", fontSize = 10.sp) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepperRow(
    title: String,
    valueText: String,
    enabled: Boolean,
    canDec: Boolean,
    canInc: Boolean,
    onDec: () -> Unit,
    onInc: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ColorCardBg)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = title, color = Color(0xFF94A3B8), fontSize = 10.sp)
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Button(
                onClick = onDec,
                enabled = enabled && canDec,
                modifier = Modifier.size(34.dp),
                colors = ButtonDefaults.secondaryButtonColors()
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = "Decrease $title",
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = valueText,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(68.dp),
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onInc,
                enabled = enabled && canInc,
                modifier = Modifier.size(34.dp),
                colors = ButtonDefaults.secondaryButtonColors()
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Increase $title",
                    modifier = Modifier.size(16.dp)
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
private fun AdaptiveScreen(state: TremorUiState) {
    val listState = rememberScalingLazyListState()
    val connected = state.connectionState == ConnectionState.CONNECTED
    val latest = state.latest

    Scaffold(
        timeText = { TimeText() },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = 26.dp, bottom = 22.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Text(
                    text = "Adaptive",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (!state.isTpnsCapable) {
                item {
                    GuideWearCard(
                        title = "Not Available",
                        body = "Connect V8.4+ / TPNS firmware to enable ADAPT v2.0, Multi-Knob, Nerve Wt, and HW Adapt."
                    )
                }
            } else {
                item {
                    val adaptStName = TelemetrySample.adaptStateLabel(state.adaptSt)
                    val adaptBg = if (!latest.adaptOn) ColorCardBg else when (state.adaptSt) {
                        1 -> Color(0xFFB45309)
                        2 -> Color(0xFF0369A1)
                        3 -> Color(0xFF15803D)
                        4 -> Color(0xFFBE123C)
                        5 -> Color(0xFF0D9488)
                        else -> Color(0xFF334155)
                    }
                    Chip(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { TremorRepository.sendCommand("ADAPT,TOGGLE") },
                        enabled = connected,
                        colors = ChipDefaults.secondaryChipColors(
                            backgroundColor = adaptBg,
                            contentColor = Color.White
                        ),
                        label = {
                            Text(
                                if (latest.adaptOn) "Adapt: ${state.adaptPct}% $adaptStName" else "Adapt: OFF",
                                maxLines = 1
                            )
                        },
                        secondaryLabel = if (latest.adaptOn) {
                            { Text("Ref ${"%.2f".format(state.adaptRef)} • Pwr ${"%.2f".format(latest.bandPwr)}", fontSize = 10.sp) }
                        } else {
                            { Text("Tap to enable ADAPT v2.0", fontSize = 10.sp) }
                        }
                    )
                }
                if (latest.adaptOn) {
                    item {
                        Chip(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { TremorRepository.sendCommand("ADAPT_MK,TOGGLE") },
                            enabled = connected,
                            colors = ChipDefaults.secondaryChipColors(
                                backgroundColor = if (state.adaptMultiKnob) Color(0xFF0D9488) else ColorCardBg,
                                contentColor = Color.White
                            ),
                            label = { Text(if (state.adaptMultiKnob) "Multi-Knob: ON" else "Multi-Knob: OFF", maxLines = 1) },
                            secondaryLabel = { Text("Off ${state.adaptOffSec}s • Decay ${state.adaptIntervalSec}s", fontSize = 10.sp) }
                        )
                    }
                    if (state.isTpnsMode && state.tpnsPattern in listOf(2, 3, 5)) {
                        item {
                            val w = state.nerveWeights
                            Chip(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { TremorRepository.sendCommand("ADAPT_NW,TOGGLE") },
                                enabled = connected,
                                colors = ChipDefaults.secondaryChipColors(
                                    backgroundColor = if (state.adaptNerveWeight) Color(0xFF0D9488) else ColorCardBg,
                                    contentColor = Color.White
                                ),
                                label = { Text(if (state.adaptNerveWeight) "Nerve Wt: ON" else "Nerve Wt: OFF", maxLines = 1) },
                                secondaryLabel = {
                                    Text("M${w.getOrElse(0) { 100 }} R${w.getOrElse(1) { 100 }} U${w.getOrElse(2) { 100 }}", fontSize = 10.sp)
                                }
                            )
                        }
                    }
                    if (latest.dacPresent) {
                        item {
                            Chip(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { TremorRepository.sendCommand("ADAPT_HW,TOGGLE") },
                                enabled = connected,
                                colors = ChipDefaults.secondaryChipColors(
                                    backgroundColor = if (state.adaptHwMode) Color(0xFF0D9488) else ColorCardBg,
                                    contentColor = Color.White
                                ),
                                label = { Text(if (state.adaptHwMode) "HW Adapt: ON" else "HW Adapt: OFF", maxLines = 1) },
                                secondaryLabel = {
                                    Text("${"%.1f".format(state.activeCurrentMa)}mA • ${state.activeHvVolts.toInt()}V", fontSize = 10.sp)
                                }
                            )
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Button(
                                onClick = { TremorRepository.sendCommand("ADAPT_FB,STRONG") },
                                enabled = connected,
                                modifier = Modifier.weight(1f).height(36.dp),
                                colors = ButtonDefaults.secondaryButtonColors(
                                    backgroundColor = Color(0xFF4C0519),
                                    contentColor = Color(0xFFFECDD3)
                                )
                            ) { Text("Strong", fontSize = 10.sp, maxLines = 1) }
                            Button(
                                onClick = { TremorRepository.sendCommand("ADAPT_FB,WEAK") },
                                enabled = connected,
                                modifier = Modifier.weight(1f).height(36.dp),
                                colors = ButtonDefaults.secondaryButtonColors(
                                    backgroundColor = Color(0xFF451A03),
                                    contentColor = Color(0xFFFDE68A)
                                )
                            ) { Text("Weak", fontSize = 10.sp, maxLines = 1) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideScreen() {
    val listState = rememberScalingLazyListState()

    Scaffold(
        timeText = { TimeText() },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = 26.dp, bottom = 22.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Text(
                    text = "Mode Guide",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            item {
                GuideWearCard(
                    title = "Therapy Modes",
                    body = "• FES: Phase-locked MED (EMD + Phase).\n• NEURO: 1-Ch MED 5–20 Hz, 1s ON / 2s OFF.\n• TPNS: 2–3 Ch mux (remembers last pattern)."
                )
            }
            item {
                GuideWearCard(
                    title = "TPNS Patterns",
                    body = "• 2-Ch: MED ↔ RAD (Freq + Jitter).\n• 3-Ch: MED → RAD → ULN.\n• Phase Alt: MED/RAD ±180°, ≤8 Hz.\n• CR 3-Ch: Shuffled 3 ON / 2 off.\n• SR: Random ≤60 µs, ≥25 ms.\n• TAPS: MED↔RAD @ cal Hz."
                )
            }
            item {
                GuideWearCard(
                    title = "Key Options",
                    body = "• Max PW: 500 µs FES / 180 µs NEURO+TPNS.\n• EMD & Auto Phase (PRC): FES / Phase Alt.\n• Freq (5–20 Hz): NEURO / 2-Ch / 3-Ch / CR.\n• Ramp (250 ms) & Tracker (SPLL/GYRO/BMFLC).\n• Jitter (±35%): N/A in phase/SR/TAPS.\n• Adapt v2.0: 20–100% live %/state (OFF-win, ΔPwr guard, ≥20 µs floor).\n• Multi-Knob: Off 2–6s, Jitter/Freq, µPRC, TAPS Hz.\n• Nerve Wt: Per-nerve MED/RAD/ULN bias.\n• HW Adapt: DAC I-first + 74–80V headroom.\n• Feedback: Too Strong / No Effect (±10%).\n• Cal 10s: FFT hold (output OFF)."
                )
            }
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ColorCardBg)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Graph Colors", color = Color(0xFF2DD4BF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WearSwatch(Color(0xFF38BDF8), "IMU")
                            WearSwatch(Color(0xFFF59E0B), "MED")
                            WearSwatch(Color(0xFFEC4899), "RAD")
                            WearSwatch(Color(0xFF22C55E), "ULN")
                        }
                    }
                }
            }
            item {
                GuideWearCard(
                    title = "Safety",
                    body = "• Pause: Stops pulses, 80V armed.\n• Suspend HV: 12V & 80V rails OFF.\n• 15m Timer: Auto-pauses at 00:00.\n• USB Lockout: Latches HV off."
                )
            }
        }
    }
}

@Composable
private fun GuideBenefitsScreen() {
    val listState = rememberScalingLazyListState()

    Scaffold(
        timeText = { TimeText() },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = 26.dp, bottom = 22.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Text(
                    text = "Modes & Benefits",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            item {
                GuideWearCard(
                    title = "Quick-Pick",
                    body = "• ET active: FES + GYRO/BMFLC + PRC.\n• ET wrist: 2-Ch / CR / TAPS.\n• PD rest: FES / Phase Alt + GYRO.\n• Tics: NEURO 10–12 Hz + Ramp.\n• Sub-motor: SR Noise (≤60 µs)."
                )
            }
            item {
                GuideWearCard(
                    title = "Why FES / NEURO / Mux",
                    body = "• FES: Counters tremor peaks (≤500 µs, silent when calm).\n• NEURO: Entrains wrist sensory loop (≤180 µs, low fatigue).\n• 2/3-Ch: Spreads duty cycle to cut habituation."
                )
            }
            item {
                GuideWearCard(
                    title = "Why CR / SR / TAPS",
                    body = "• Phase Alt: Reciprocal inhibition (≤8 Hz).\n• CR 3-Ch: Shuffled 3 ON / 2 off for desync carryover.\n• SR (≤60 µs): Gentle proprioceptive boost.\n• TAPS: Matches calibrated tremor Hz."
                )
            }
            item {
                GuideWearCard(
                    title = "Options & Trackers",
                    body = "• 5 µs steps <60 µs: Smooth titration.\n• Ramp: Removes onset zap.\n• Jitter: Fights habituation.\n• Adapt v2.0: Fast flare attack, ΔPwr guard, ≥20 µs floor.\n• Multi-Knob: Extends Off 2–6s, anti-habit., µPRC, TAPS Hz.\n• Nerve Wt / HW Adapt: Best-nerve bias & Rev E I-first/HV trim.\n• Feedback: ±10% comfort trim.\n• GYRO: Tracks wrist rotation.\n• BMFLC: Cuts phase lag.\n• PRC 32s: Auto-tunes phase."
                )
            }
            item {
                GuideWearCard(
                    title = "Rev E & Safety",
                    body = "• MCP4728: 0.5–10 mA / 74–80 V.\n• ADS1015: Auto-pauses loose leads.\n• Research prototype only — not a medical device; never wear on USB-C."
                )
            }
        }
    }
}

@Composable
private fun GuidePlacementScreen() {
    val listState = rememberScalingLazyListState()

    Scaffold(
        timeText = { TimeText() },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = 26.dp, bottom = 22.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Text(
                    text = "Placement Guide",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            item {
                GuideWearCard(
                    title = "FES (Forearm)",
                    body = "2× 30–40 mm pads along dorsal extensors (2–3 cm gap). Use GYRO/BMFLC + PRC."
                )
            }
            item {
                GuideWearCard(
                    title = "NEURO & SR (1-Ch)",
                    body = "2× 20–25 mm pads on volar wrist midline (1–2 cm above crease, 1.5–2 cm gap). SR ≤60 µs."
                )
            }
            item {
                GuideWearCard(
                    title = "2-Ch / 3-Ch Clock Face",
                    body = "• 12:00 COM (30×50 mm dorsal)\n• 6:00 MED (J2) • 9:00 RAD (J3)\n• 3:00 ULN (J4, 3-Ch/CR only)\nKeep ≥10–15 mm gaps."
                )
            }
            item {
                GuideWearCard(
                    title = "4-Snap 80V Safety",
                    body = "Female 3.5 mm snaps inside. Shroud all outer snaps (zero exposed metal). Zig-zag wire in elastic."
                )
            }
        }
    }
}

@Composable
private fun GuideWearCard(title: String, body: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ColorCardBg)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color(0xFF2DD4BF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(body, color = Color(0xFFE2E8F0), fontSize = 10.sp, lineHeight = 13.sp)
        }
    }
}

@Composable
private fun WearSwatch(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(3.dp))
        Text(label, color = Color(0xFFE2E8F0), fontSize = 9.sp)
    }
}
