package com.example.myqiblaprayer.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.myqiblaprayer.BuildConfig
import com.example.myqiblaprayer.data.LocationDataSource
import com.example.myqiblaprayer.domain.CalculationMethod
import com.example.myqiblaprayer.widget.WidgetUpdater
import com.example.myqiblaprayer.ui.AppUpdateUi
import com.example.myqiblaprayer.ui.isBatteryOptimizationIgnored
import com.example.myqiblaprayer.ui.requestIgnoreBatteryOptimizations
import com.example.myqiblaprayer.ui.theme.AppThemePalette
import com.example.myqiblaprayer.ui.theme.LocalAppPalette

@Composable
fun MethodSheet(
    overrideMethodId: Int,
    authorityLabel: String,
    azanEnabled: Boolean,
    theme: AppThemePalette,
    updateState: AppUpdateUi,
    onSelect: (Int) -> Unit,
    onAzanChange: (Boolean) -> Unit,
    onThemeChange: (AppThemePalette) -> Unit,
    onTestAzan: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onConfirmUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onAllowInstalls: () -> Unit,
) {
    val colors = LocalAppPalette.current
    var expanded by remember { mutableStateOf(false) }
    val selected = if (overrideMethodId < 0) {
        "Automatic (from location)"
    } else {
        CalculationMethod.fromId(overrideMethodId)?.displayName ?: "Automatic (from location)"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
    ) {
        Text("Religious council", color = colors.primaryInk, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Prayer times follow the local Islamic authority for your country. Pick a method here if you want to override that.",
            color = colors.secondary,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(18.dp))
        Text("Calculation method", color = colors.secondary, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selected,
                        color = colors.primaryInk,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Start,
                    )
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = colors.accent)
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Automatic (from location)") },
                    onClick = {
                        expanded = false
                        onSelect(CalculationMethod.AUTOMATIC)
                    },
                )
                CalculationMethod.pickerOrder.forEach { method ->
                    DropdownMenuItem(
                        text = { Text(method.displayName) },
                        onClick = {
                            expanded = false
                            onSelect(method.id)
                        },
                    )
                }
            }
        }
        if (authorityLabel.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Text("Active now", color = colors.secondary, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            Text(authorityLabel, color = colors.accent, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(22.dp))
        HorizontalDivider(color = colors.accent.copy(alpha = 0.35f))
        Spacer(Modifier.height(18.dp))
        Text("Color theme", color = colors.primaryInk, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Applies to the app, system bars, and the home screen widget.",
            color = colors.secondary,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppThemePalette.entries.forEach { palette ->
                ThemeCard(
                    palette = palette,
                    selected = palette == theme,
                    onClick = { onThemeChange(palette) },
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        HorizontalDivider(color = colors.accent.copy(alpha = 0.35f))
        Spacer(Modifier.height(18.dp))
        Text("Azan", color = colors.primaryInk, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Azan alerts", color = colors.primaryInk, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Follows phone Sound, Vibrate, or Mute mode at each prayer time.",
                    color = colors.secondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Switch(
                checked = azanEnabled,
                onCheckedChange = onAzanChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.onAccent,
                    checkedTrackColor = colors.accent,
                    uncheckedThumbColor = colors.secondary,
                    uncheckedTrackColor = colors.activePill,
                    uncheckedBorderColor = colors.secondary,
                ),
            )
        }
        TextButton(
            onClick = onTestAzan,
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
        ) {
            Text("Test Azan", color = colors.accent, style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(16.dp))
        BackgroundReliabilityCard()
        AppUpdatesSection(
            updateState = updateState,
            onCheckForUpdates = onCheckForUpdates,
            onConfirmUpdate = onConfirmUpdate,
            onDismissUpdate = onDismissUpdate,
            onAllowInstalls = onAllowInstalls,
        )
    }
}

@Composable
private fun BackgroundReliabilityCard() {
    val colors = LocalAppPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var unrestricted by remember { mutableStateOf(isBatteryOptimizationIgnored(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                unrestricted = isBatteryOptimizationIgnored(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("Background reliability", color = colors.primaryInk, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        if (unrestricted) {
            Text(
                text = "Unrestricted (Active)",
                color = colors.aligned,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.aligned.copy(alpha = 0.16f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Azan alerts and widget updates won't be put to sleep.",
                color = colors.secondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Button(
                onClick = { requestIgnoreBatteryOptimizations(context) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
            ) {
                Text("Allow Unrestricted Battery")
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Prevents Samsung/Android from delaying Azan alerts.",
                color = colors.secondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Spacer(Modifier.height(16.dp))
        BackgroundLocationRow()
    }
}

@Composable
private fun BackgroundLocationRow() {
    val colors = LocalAppPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val locations = remember(context) { LocationDataSource(context) }
    var allowed by remember { mutableStateOf(locations.hasBackgroundLocation()) }
    val backgroundLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        allowed = locations.hasBackgroundLocation()
        if (allowed) WidgetUpdater.ensureTravelWatch(context)
    }
    val foregroundLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
        allowed = locations.hasBackgroundLocation()
        if (allowed) WidgetUpdater.ensureTravelWatch(context)
    }
    DisposableEffect(lifecycleOwner, locations) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                allowed = locations.hasBackgroundLocation()
                if (allowed) WidgetUpdater.ensureTravelWatch(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    if (allowed) {
        Text(
            text = "Allow all the time",
            color = colors.aligned,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(colors.aligned.copy(alpha = 0.16f))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Widget and Azan alarms update on their own when you travel, including from Singapore to Malaysia.",
            color = colors.secondary,
            style = MaterialTheme.typography.bodyMedium,
        )
    } else {
        Button(
            onClick = {
                if (!locations.hasPermission()) {
                    foregroundLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                    )
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent,
            ),
        ) {
            Text("Allow all the time")
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Lets the widget and Azan alarms switch prayer times when you cross a border, without opening the app.",
            color = colors.secondary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun AppUpdatesSection(
    updateState: AppUpdateUi,
    onCheckForUpdates: () -> Unit,
    onConfirmUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onAllowInstalls: () -> Unit,
) {
    val colors = LocalAppPalette.current
    val offer = updateState as? AppUpdateUi.Available
    if (offer != null) {
        AlertDialog(
            onDismissRequest = onDismissUpdate,
            containerColor = colors.cardSurface,
            titleContentColor = colors.primaryInk,
            textContentColor = colors.secondary,
            title = { Text("Update available") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = "Version ${offer.version}",
                        color = colors.primaryInk,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (offer.notes.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = offer.notes,
                            color = colors.secondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onConfirmUpdate) {
                    Text("Update now", color = colors.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissUpdate) {
                    Text("Cancel", color = colors.secondary)
                }
            },
        )
    }
    Spacer(Modifier.height(22.dp))
    HorizontalDivider(color = colors.accent.copy(alpha = 0.35f))
    Spacer(Modifier.height(18.dp))
    Text("App updates", color = colors.primaryInk, style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(8.dp))
    Text(
        text = "Version ${BuildConfig.VERSION_NAME}",
        color = colors.secondary,
        style = MaterialTheme.typography.bodyMedium,
    )
    Spacer(Modifier.height(14.dp))
    val busy = updateState is AppUpdateUi.Checking || updateState is AppUpdateUi.Downloading
    Button(
        onClick = onCheckForUpdates,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accent,
            contentColor = colors.onAccent,
            disabledContainerColor = colors.accent.copy(alpha = 0.55f),
            disabledContentColor = colors.onAccent,
        ),
    ) {
        if (updateState is AppUpdateUi.Checking) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.onAccent,
                )
                Text("Checking...")
            }
        } else {
            Text("Check for updates")
        }
    }
    when (val status = updateState) {
        AppUpdateUi.UpToDate -> {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "You're on the latest version (${BuildConfig.VERSION_NAME})",
                color = colors.primaryInk,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        is AppUpdateUi.Failed -> {
            Spacer(Modifier.height(12.dp))
            Text(
                text = status.message,
                color = colors.primaryInk,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        is AppUpdateUi.Downloading -> {
            val percent = (status.progress * 100).toInt().coerceIn(0, 100)
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Downloading update... $percent%",
                color = colors.primaryInk,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { status.progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = colors.accent,
                trackColor = colors.activePill,
            )
        }
        AppUpdateUi.AwaitingPermission -> {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Allow installs from this app in Settings, then return here to finish.",
                color = colors.primaryInk,
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(
                onClick = onAllowInstalls,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
            ) {
                Text("Allow installs", color = colors.accent, style = MaterialTheme.typography.labelLarge)
            }
        }
        AppUpdateUi.Idle,
        AppUpdateUi.Checking,
        is AppUpdateUi.Available,
        -> Unit
    }
}

@Composable
private fun ThemeCard(
    palette: AppThemePalette,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.cardSurface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) palette.accent else palette.secondary.copy(alpha = 0.35f),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(palette.background, palette.activePill, palette.accent, palette.primaryInk).forEach { swatch ->
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(1.dp, palette.secondary.copy(alpha = 0.45f), CircleShape),
                )
            }
        }
        Text(
            text = palette.displayName,
            color = palette.primaryInk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Text(
            text = if (palette.isDark) "Dark" else "Light",
            color = palette.accent,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(palette.activePill)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = "Selected",
                tint = palette.accent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
