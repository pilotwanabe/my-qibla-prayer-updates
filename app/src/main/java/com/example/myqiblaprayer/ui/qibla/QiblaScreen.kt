package com.example.myqiblaprayer.ui.qibla

import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myqiblaprayer.ui.prayer.PermissionCard
import com.example.myqiblaprayer.ui.theme.LocalAppPalette
import java.util.Locale
import kotlin.math.roundToInt

private enum class QiblaViewMode(val label: String, val icon: ImageVector) {
    Compass("Compass", Icons.Filled.Explore),
    Map("Map", Icons.Filled.Map),
}

@Composable
fun QiblaScreen(
    viewModel: QiblaViewModel,
    permissionGranted: Boolean,
    loading: Boolean,
    permanentDeny: Boolean,
    onAllowLocation: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = LocalAppPalette.current
    var modeName by rememberSaveable { mutableStateOf(QiblaViewMode.Compass.name) }
    val mode = QiblaViewMode.entries.firstOrNull { it.name == modeName } ?: QiblaViewMode.Compass
    DisposableEffect(viewModel) {
        viewModel.start()
        onDispose { viewModel.stop() }
    }
    val haptic = LocalHapticFeedback.current
    var lastHaptic by remember { mutableLongStateOf(0L) }
    LaunchedEffect(state.aligned, mode) {
        if (mode != QiblaViewMode.Compass || !state.aligned) return@LaunchedEffect
        val now = SystemClock.elapsedRealtime()
        if (now - lastHaptic > 2_500) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            lastHaptic = now
        }
    }

    val latitude = state.latitude
    val longitude = state.longitude
    val showMap = mode == QiblaViewMode.Map && state.hasLocation && latitude != null && longitude != null

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 4.dp, bottom = 8.dp),
    ) {
        QiblaModeSwitcher(
            mode = mode,
            onModeChange = { modeName = it.name },
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(8.dp))
        if (showMap) {
            QiblaMapView(
                latitude = latitude,
                longitude = longitude,
                qiblaBearing = state.qiblaBearing,
                distanceKm = state.distanceKm,
                hasLocationPermission = permissionGranted,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (mode == QiblaViewMode.Compass && state.hasSensor) {
                    CompassStatusPill(
                        accuracy = state.accuracy,
                        magneticMicrotesla = state.magneticMicrotesla,
                        hasMagneticReading = state.hasMagneticReading,
                    )
                    val interfered = state.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                        state.accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW ||
                        (state.hasMagneticReading && state.magneticMicrotesla > 70f)
                    if (interfered) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Magnetic interference detected — wave phone in a figure-8 or switch to Map tab",
                            color = colors.warningInk,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.warningSurface)
                                .padding(14.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
                if (mode == QiblaViewMode.Compass && !state.hasSensor) {
                    Text(
                        text = "This device has no compass sensor. The bearing below is still the direction to the Kaaba.",
                        color = colors.secondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                }
                when {
                    state.hasLocation && mode == QiblaViewMode.Compass -> {
                        CompassDial(
                            heading = state.trueHeading.toFloat(),
                            qiblaBearing = state.qiblaBearing.toFloat(),
                            aligned = state.aligned,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "${state.trueHeading.roundToInt().mod(360)}°",
                            color = if (state.aligned) colors.aligned else colors.primaryInk,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 40.sp,
                        )
                        Text(
                            text = state.turnHint,
                            color = if (state.aligned) colors.aligned else colors.accent,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Qibla ${formatBearing(state.qiblaBearing)}",
                            color = colors.primaryInk,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = "${formatDistance(state.distanceKm)} to Makkah",
                            color = colors.secondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Hold the phone flat, or upright, and turn until the Kaaba sits under the marker.",
                            color = colors.secondary,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    loading -> {
                        Spacer(Modifier.height(48.dp))
                        Text("Finding your location…", color = colors.secondary)
                    }
                    !permissionGranted -> {
                        Spacer(Modifier.height(12.dp))
                        PermissionCard(
                            permanentDeny = permanentDeny,
                            onAllowLocation = onAllowLocation,
                            onOpenSettings = onOpenSettings,
                        )
                    }
                    else -> {
                        Spacer(Modifier.height(24.dp))
                        Text(
                            text = "The Qibla bearing needs a location. Allow location, or open the app once while online so a saved position is available.",
                            color = colors.secondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QiblaModeSwitcher(
    mode: QiblaViewMode,
    onModeChange: (QiblaViewMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppPalette.current
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, colors.accent.copy(alpha = 0.28f), shape)
            .background(colors.cardSurface)
            .selectableGroup()
            .padding(4.dp),
    ) {
        QiblaViewMode.entries.forEach { item ->
            val selected = item == mode
            val background by animateColorAsState(
                targetValue = if (selected) colors.activePill else Color.Transparent,
                animationSpec = tween(durationMillis = 180),
                label = "qiblaModeFill",
            )
            val content by animateColorAsState(
                targetValue = if (selected) colors.accent else colors.secondary,
                animationSpec = tween(durationMillis = 180),
                label = "qiblaModeInk",
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(background)
                    .selectable(
                        selected = selected,
                        onClick = { onModeChange(item) },
                        role = Role.Tab,
                    )
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = item.label,
                    color = content,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}

@Composable
private fun CompassStatusPill(
    accuracy: Int,
    magneticMicrotesla: Float,
    hasMagneticReading: Boolean,
) {
    val colors = LocalAppPalette.current
    val label = when (accuracy) {
        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "High"
        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "Medium"
        SensorManager.SENSOR_STATUS_ACCURACY_LOW -> "Low"
        SensorManager.SENSOR_STATUS_UNRELIABLE -> "Unreliable"
        else -> "Checking"
    }
    val interfered = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
        accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW ||
        (hasMagneticReading && magneticMicrotesla > 70f)
    val ink = if (interfered) colors.warningInk else colors.aligned
    val fill = if (interfered) colors.warningSurface else colors.aligned.copy(alpha = 0.16f)
    val reading = if (hasMagneticReading) {
        "${magneticMicrotesla.roundToInt()} µT"
    } else {
        "— µT"
    }
    Text(
        text = "Calibration: $label  ·  $reading",
        color = ink,
        fontWeight = FontWeight.SemiBold,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(fill)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

private fun formatBearing(degrees: Double): String {
    return String.format(Locale.US, "%.1f°", degrees)
}

private fun formatDistance(km: Double): String {
    return if (km >= 100) {
        String.format(Locale.US, "%,.0f km", km)
    } else {
        String.format(Locale.US, "%.1f km", km)
    }
}
