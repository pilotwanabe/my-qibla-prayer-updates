package com.example.myqiblaprayer.ui.prayer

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myqiblaprayer.ui.PrayerUiState
import com.example.myqiblaprayer.ui.theme.LocalAppPalette

@Composable
fun PrayerTimesScreen(
    state: PrayerUiState,
    permanentDeny: Boolean,
    onAllowLocation: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.banner?.let { message ->
            Banner(message = message, onRetry = onRetry)
        }
        when {
            state.rows.isNotEmpty() -> PrayerContent(state)
            state.loading -> LoadingState()
            !state.permissionGranted -> PermissionCard(
                permanentDeny = permanentDeny,
                onAllowLocation = onAllowLocation,
                onOpenSettings = onOpenSettings,
            )
            else -> ErrorState(
                message = state.error ?: "Prayer times couldn't be loaded.",
                onRetry = onRetry,
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
fun LocationHeading(
    city: String,
    authorityLabel: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppPalette.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = city.ifBlank { "Current location" },
            style = MaterialTheme.typography.headlineMedium,
            color = colors.primaryInk,
        )
        if (authorityLabel.isNotBlank()) {
            Text(
                text = authorityLabel,
                color = colors.accent,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.activePill)
                    .border(1.dp, colors.accent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun PrayerContent(state: PrayerUiState) {
    val colors = LocalAppPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LocationHeading(city = state.city, authorityLabel = state.authorityLabel)
        if (state.gregorian.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(text = state.gregorian, color = colors.primaryInk, style = MaterialTheme.typography.bodyLarge)
        }
        if (state.hijri.isNotBlank()) {
            Text(text = state.hijri, color = colors.secondary, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (state.nextTitle.isNotBlank()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(colors.cardSurface)
                .border(1.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Text(
                text = if (state.nextIsTomorrow) "Next prayer · tomorrow" else "Next prayer",
                color = colors.secondary,
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = state.nextTitle,
                color = colors.accent,
                style = MaterialTheme.typography.headlineLarge,
            )
            Text(text = state.nextSubtitle, color = colors.secondary)
            Spacer(Modifier.height(8.dp))
            Text(
                text = state.countdownLabel,
                color = colors.primaryInk,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                fontSize = 28.sp,
            )
            Text(
                text = state.nextTimeLabel,
                color = colors.secondary,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.rows.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (row.highlighted) colors.activePill else colors.cardSurface)
                    .border(
                        width = 1.dp,
                        color = if (row.highlighted) colors.accent else Color.Transparent,
                        shape = RoundedCornerShape(16.dp),
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = row.slot.title,
                        color = if (row.highlighted) colors.accent else colors.primaryInk,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                    )
                    Text(text = row.slot.subtitle, color = colors.secondary, fontSize = 12.sp)
                }
                Text(
                    text = row.timeLabel,
                    color = if (row.highlighted) colors.accent else colors.primaryInk,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    fontSize = 20.sp,
                )
            }
        }
    }
}

@Composable
private fun Banner(message: String, onRetry: () -> Unit) {
    val colors = LocalAppPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.warningSurface)
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            color = colors.warningInk,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = onRetry) {
            Text("Refresh", color = colors.accent)
        }
    }
}

@Composable
private fun LoadingState() {
    val colors = LocalAppPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = colors.accent, modifier = Modifier.size(36.dp))
        Spacer(Modifier.height(16.dp))
        Text("Finding prayer times…", color = colors.secondary)
    }
}

@Composable
fun PermissionCard(
    permanentDeny: Boolean,
    onAllowLocation: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.cardSurface)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Location lets the app follow your local council",
            color = colors.primaryInk,
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = "Prayer times and the Qibla compass use your position to choose the local Islamic religious council and the direction to the Kaaba. Coordinates stay on this device, and the month’s schedule is saved for offline use.",
            color = colors.secondary,
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(
            onClick = if (permanentDeny) onOpenSettings else onAllowLocation,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (permanentDeny) "Open settings" else "Allow location")
        }
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit) {
    val colors = LocalAppPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.cardSurface)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = message, color = colors.primaryInk, textAlign = TextAlign.Center)
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent,
            ),
        ) {
            Text("Refresh")
        }
    }
}
