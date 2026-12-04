package com.example.myqiblaprayer.ui.qibla

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.myqiblaprayer.domain.QiblaCalculator
import com.example.myqiblaprayer.ui.theme.AppThemePalette
import com.example.myqiblaprayer.ui.theme.LocalAppPalette
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val USER_ZOOM = 18.5f
private const val KAABA_ZOOM = 18f
private const val OVERVIEW_PADDING_PX = 120
private const val OVERVIEW_DURATION_MS = 900
private const val DESTINATION_DURATION_MS = 1100
private const val SAME_PLACE_DEGREES = 0.002
private const val GOLD_MARKER_HUE = 42f

private val KAABAH_LAT_LNG = LatLng(QiblaCalculator.KAABA_LATITUDE, QiblaCalculator.KAABA_LONGITUDE)

private val QIBLA_LINE_PATTERN = listOf(Dash(28f), Gap(16f))

@Composable
fun QiblaMapView(
    latitude: Double,
    longitude: Double,
    qiblaBearing: Double,
    distanceKm: Double,
    hasLocationPermission: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user = LatLng(latitude, longitude)
    val myLocationEnabled = hasLocationPermission && context.hasLocationPermission()
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(user, USER_ZOOM)
    }
    var mapLoaded by remember { mutableStateOf(false) }
    var satellite by remember { mutableStateOf(false) }
    var flyJob by remember { mutableStateOf<Job?>(null) }
    val mapStyle = remember(colors, satellite) {
        when {
            satellite -> null
            colors.isDark -> MapStyleOptions(darkMapStyleJson(colors))
            else -> MapStyleOptions(lightMapStyleJson(colors))
        }
    }
    val properties = remember(myLocationEnabled, mapStyle, satellite) {
        MapProperties(
            isMyLocationEnabled = myLocationEnabled,
            isIndoorEnabled = false,
            isBuildingEnabled = true,
            mapType = if (satellite) MapType.HYBRID else MapType.NORMAL,
            mapStyleOptions = mapStyle,
        )
    }
    val uiSettings = remember {
        MapUiSettings(
            indoorLevelPickerEnabled = false,
            zoomControlsEnabled = false,
            myLocationButtonEnabled = false,
            compassEnabled = true,
            mapToolbarEnabled = false,
        )
    }
    val kaabaMarker = rememberMarkerState(position = KAABAH_LAT_LNG)
    val userMarker = rememberMarkerState(position = user)
    LaunchedEffect(user) {
        userMarker.position = user
    }
    val lineColor = colors.accent

    Box(modifier = modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = properties,
            uiSettings = uiSettings,
            contentPadding = PaddingValues(top = 156.dp, bottom = 16.dp, end = 72.dp, start = 8.dp),
            contentDescription = "Map with a line pointing to the Kaabah",
            onMapLoaded = { mapLoaded = true },
        ) {
            val kaabaIcon = BitmapDescriptorFactory.defaultMarker(GOLD_MARKER_HUE)
            Polyline(
                points = listOf(user, KAABAH_LAT_LNG),
                geodesic = true,
                color = lineColor,
                width = 10f,
                pattern = QIBLA_LINE_PATTERN,
                zIndex = 1f,
            )
            Marker(
                state = kaabaMarker,
                title = "Kaabah",
                snippet = "Masjid al-Haram, Makkah",
                icon = kaabaIcon,
            )
            if (!myLocationEnabled) {
                Marker(
                    state = userMarker,
                    title = "You",
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE),
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.cardSurface.copy(alpha = 0.94f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "${formatQiblaBearing(qiblaBearing)}  ·  ${formatMapDistance(distanceKm)}",
                    color = colors.primaryInk,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Align the line with surrounding shops or walls",
                    color = colors.secondary,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            MapSatelliteToggle(
                satellite = satellite,
                colors = colors,
                onSelect = { satellite = it },
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SmallFloatingActionButton(
                onClick = {
                    flyJob?.cancel()
                    scope.launch {
                        runMapCamera {
                            delay(120)
                            cameraPositionState.animate(CameraUpdateFactory.zoomIn(), 250)
                        }
                    }
                },
                containerColor = colors.cardSurface,
                contentColor = colors.accent,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Zoom in")
            }
            SmallFloatingActionButton(
                onClick = {
                    flyJob?.cancel()
                    scope.launch {
                        runMapCamera {
                            delay(120)
                            cameraPositionState.animate(CameraUpdateFactory.zoomOut(), 250)
                        }
                    }
                },
                containerColor = colors.cardSurface,
                contentColor = colors.accent,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "Zoom out")
            }
            SmallFloatingActionButton(
                onClick = {
                    if (!mapLoaded) return@SmallFloatingActionButton
                    flyJob?.cancel()
                    flyJob = scope.launch {
                        flyToWithOverview(cameraPositionState, user, user, USER_ZOOM)
                    }
                },
                containerColor = colors.cardSurface,
                contentColor = colors.accent,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = "Center on me")
            }
            SmallFloatingActionButton(
                onClick = {
                    if (!mapLoaded) return@SmallFloatingActionButton
                    flyJob?.cancel()
                    flyJob = scope.launch {
                        flyToWithOverview(cameraPositionState, user, KAABAH_LAT_LNG, KAABA_ZOOM)
                    }
                },
                containerColor = colors.cardSurface,
                contentColor = colors.accent,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
            ) {
                Icon(Icons.Filled.Mosque, contentDescription = "Zoom to the Kaabah")
            }
        }
    }
}

private suspend fun flyToWithOverview(
    cameraPositionState: CameraPositionState,
    userLatLng: LatLng,
    targetLatLng: LatLng,
    finalZoom: Float,
) {
    // The map cancels a camera animation if it is still handling the button tap.
    delay(120)
    if (!nearlySamePlace(userLatLng, KAABAH_LAT_LNG)) {
        val bounds = runCatching {
            LatLngBounds.Builder()
                .include(userLatLng)
                .include(KAABAH_LAT_LNG)
                .build()
        }.getOrNull()
        if (bounds != null) {
            runMapCamera {
                cameraPositionState.animate(
                    CameraUpdateFactory.newLatLngBounds(bounds, OVERVIEW_PADDING_PX),
                    durationMs = OVERVIEW_DURATION_MS,
                )
            }
        }
    }
    runMapCamera {
        cameraPositionState.animate(
            CameraUpdateFactory.newLatLngZoom(targetLatLng, finalZoom),
            durationMs = DESTINATION_DURATION_MS,
        )
    }
}

private fun nearlySamePlace(first: LatLng, second: LatLng): Boolean {
    val latitudeDelta = abs(first.latitude - second.latitude)
    var longitudeDelta = abs(first.longitude - second.longitude)
    if (longitudeDelta > 180.0) longitudeDelta = 360.0 - longitudeDelta
    return latitudeDelta < SAME_PLACE_DEGREES && longitudeDelta < SAME_PLACE_DEGREES
}

private suspend fun runMapCamera(block: suspend () -> Unit): Boolean {
    return try {
        block()
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }
}

@Composable
private fun MapSatelliteToggle(
    satellite: Boolean,
    colors: AppThemePalette,
    onSelect: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(colors.cardSurface.copy(alpha = 0.94f))
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MapTypeChip(
            label = "Map",
            selected = !satellite,
            colors = colors,
            onClick = { onSelect(false) },
        )
        MapTypeChip(
            label = "Satellite",
            selected = satellite,
            colors = colors,
            onClick = { onSelect(true) },
        )
    }
}

@Composable
private fun MapTypeChip(
    label: String,
    selected: Boolean,
    colors: AppThemePalette,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        color = if (selected) colors.onAccent else colors.secondary,
        fontWeight = FontWeight.SemiBold,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) colors.accent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

private fun android.content.Context.hasLocationPermission(): Boolean {
    val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
    val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
    return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
}

private fun formatQiblaBearing(degrees: Double): String {
    val normalized = ((degrees % 360.0) + 360.0) % 360.0
    val labels = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val index = ((normalized + 22.5) / 45.0).toInt() % 8
    return String.format(Locale.US, "%.1f° %s", normalized, labels[index])
}

private fun formatMapDistance(km: Double): String {
    val body = if (km >= 100) {
        String.format(Locale.US, "%,.0f km", km)
    } else if (km >= 1) {
        String.format(Locale.US, "%.1f km", km)
    } else {
        String.format(Locale.US, "%.0f m", km * 1000)
    }
    return "~$body to Makkah"
}

private fun darkMapStyleJson(palette: AppThemePalette): String {
    val raw = if (palette == AppThemePalette.MIDNIGHT_SAPPHIRE) SAPPHIRE_MAP_STYLE else EMERALD_MAP_STYLE
    return raw.trim()
}

private fun lightMapStyleJson(palette: AppThemePalette): String {
    val raw = if (palette == AppThemePalette.ROSE_PEARL) ROSE_MAP_STYLE else SAGE_MAP_STYLE
    return raw.trim()
}

private const val EMERALD_MAP_STYLE = """
[
  {"elementType":"geometry","stylers":[{"color":"#1b2a22"}]},
  {"elementType":"labels.text.fill","stylers":[{"color":"#f6f1e6"}]},
  {"elementType":"labels.text.stroke","stylers":[{"color":"#08110d"}]},
  {"featureType":"administrative","elementType":"geometry","stylers":[{"color":"#3d5248"}]},
  {"featureType":"poi","elementType":"geometry","stylers":[{"color":"#24362c"}]},
  {"featureType":"poi","elementType":"labels.text.fill","stylers":[{"color":"#e0c17a"}]},
  {"featureType":"poi.park","elementType":"geometry","stylers":[{"color":"#16382c"}]},
  {"featureType":"road","elementType":"geometry","stylers":[{"color":"#2c3f35"}]},
  {"featureType":"road","elementType":"geometry.stroke","stylers":[{"color":"#17241d"}]},
  {"featureType":"road","elementType":"labels.text.fill","stylers":[{"color":"#d5e4db"}]},
  {"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#3e5648"}]},
  {"featureType":"transit","elementType":"geometry","stylers":[{"color":"#1c2e26"}]},
  {"featureType":"transit.station","elementType":"labels.text.fill","stylers":[{"color":"#e0c17a"}]},
  {"featureType":"water","elementType":"geometry","stylers":[{"color":"#0c1c24"}]},
  {"featureType":"water","elementType":"labels.text.fill","stylers":[{"color":"#9eb0a4"}]}
]
"""

private const val SAPPHIRE_MAP_STYLE = """
[
  {"elementType":"geometry","stylers":[{"color":"#141c2e"}]},
  {"elementType":"labels.text.fill","stylers":[{"color":"#f1f5f9"}]},
  {"elementType":"labels.text.stroke","stylers":[{"color":"#0a0f1d"}]},
  {"featureType":"administrative","elementType":"geometry","stylers":[{"color":"#3a4d72"}]},
  {"featureType":"poi","elementType":"geometry","stylers":[{"color":"#1c2740"}]},
  {"featureType":"poi","elementType":"labels.text.fill","stylers":[{"color":"#7dd3fc"}]},
  {"featureType":"poi.park","elementType":"geometry","stylers":[{"color":"#16304a"}]},
  {"featureType":"road","elementType":"geometry","stylers":[{"color":"#243352"}]},
  {"featureType":"road","elementType":"geometry.stroke","stylers":[{"color":"#12192b"}]},
  {"featureType":"road","elementType":"labels.text.fill","stylers":[{"color":"#d5e2f2"}]},
  {"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#345078"}]},
  {"featureType":"transit","elementType":"geometry","stylers":[{"color":"#18243c"}]},
  {"featureType":"transit.station","elementType":"labels.text.fill","stylers":[{"color":"#7dd3fc"}]},
  {"featureType":"water","elementType":"geometry","stylers":[{"color":"#0b1c2c"}]},
  {"featureType":"water","elementType":"labels.text.fill","stylers":[{"color":"#94a3b8"}]}
]
"""

private const val ROSE_MAP_STYLE = """
[
  {"elementType":"geometry","stylers":[{"color":"#fbf7f8"}]},
  {"elementType":"labels.text.fill","stylers":[{"color":"#23151b"}]},
  {"elementType":"labels.text.stroke","stylers":[{"color":"#fff7f9"}]},
  {"featureType":"administrative","elementType":"geometry","stylers":[{"color":"#ead5de"}]},
  {"featureType":"poi","elementType":"geometry","stylers":[{"color":"#f6eef1"}]},
  {"featureType":"poi","elementType":"labels.text.fill","stylers":[{"color":"#c23b6b"}]},
  {"featureType":"poi.park","elementType":"geometry","stylers":[{"color":"#e7f3ec"}]},
  {"featureType":"road","elementType":"geometry","stylers":[{"color":"#ffffff"}]},
  {"featureType":"road","elementType":"geometry.stroke","stylers":[{"color":"#eadfe3"}]},
  {"featureType":"road","elementType":"labels.text.fill","stylers":[{"color":"#3d2a32"}]},
  {"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#fde7ef"}]},
  {"featureType":"transit","elementType":"geometry","stylers":[{"color":"#f3e6eb"}]},
  {"featureType":"transit.station","elementType":"labels.text.fill","stylers":[{"color":"#c23b6b"}]},
  {"featureType":"water","elementType":"geometry","stylers":[{"color":"#d5e7f0"}]},
  {"featureType":"water","elementType":"labels.text.fill","stylers":[{"color":"#6e4e5b"}]}
]
"""

private const val SAGE_MAP_STYLE = """
[
  {"elementType":"geometry","stylers":[{"color":"#f6f8f7"}]},
  {"elementType":"labels.text.fill","stylers":[{"color":"#101d17"}]},
  {"elementType":"labels.text.stroke","stylers":[{"color":"#ffffff"}]},
  {"featureType":"administrative","elementType":"geometry","stylers":[{"color":"#d5e0da"}]},
  {"featureType":"poi","elementType":"geometry","stylers":[{"color":"#eef3f0"}]},
  {"featureType":"poi","elementType":"labels.text.fill","stylers":[{"color":"#1b6b4a"}]},
  {"featureType":"poi.park","elementType":"geometry","stylers":[{"color":"#d7efe3"}]},
  {"featureType":"road","elementType":"geometry","stylers":[{"color":"#ffffff"}]},
  {"featureType":"road","elementType":"geometry.stroke","stylers":[{"color":"#d5e0da"}]},
  {"featureType":"road","elementType":"labels.text.fill","stylers":[{"color":"#24352c"}]},
  {"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#e1f2ea"}]},
  {"featureType":"transit","elementType":"geometry","stylers":[{"color":"#e7eeea"}]},
  {"featureType":"transit.station","elementType":"labels.text.fill","stylers":[{"color":"#1b6b4a"}]},
  {"featureType":"water","elementType":"geometry","stylers":[{"color":"#d4e6ee"}]},
  {"featureType":"water","elementType":"labels.text.fill","stylers":[{"color":"#52665c"}]}
]
"""
