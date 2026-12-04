package com.example.myqiblaprayer.ui.prayer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myqiblaprayer.domain.PrayerRowModel
import com.example.myqiblaprayer.domain.WeekDay
import com.example.myqiblaprayer.ui.PrayerUiState
import com.example.myqiblaprayer.ui.theme.LocalAppPalette

@Composable
fun WeekScheduleScreen(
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
            .padding(horizontal = 20.dp),
    ) {
        when {
            state.week.isNotEmpty() -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    state.banner?.let { message ->
                        item(key = "banner") {
                            WeekBanner(message = message, onRetry = onRetry)
                        }
                    }
                    item(key = "heading") {
                        LocationHeading(
                            city = state.city,
                            authorityLabel = state.authorityLabel,
                        )
                    }
                    items(items = state.week, key = { it.date }) { day ->
                        WeekDayCard(day)
                    }
                }
            }
            state.loading -> WeekLoading()
            !state.permissionGranted -> {
                Spacer(Modifier.height(8.dp))
                PermissionCard(
                    permanentDeny = permanentDeny,
                    onAllowLocation = onAllowLocation,
                    onOpenSettings = onOpenSettings,
                )
            }
            else -> WeekError(
                message = state.error ?: "The 7-day schedule couldn't be loaded.",
                onRetry = onRetry,
            )
        }
    }
}

@Composable
private fun WeekDayCard(day: WeekDay) {
    val colors = LocalAppPalette.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (day.isToday) colors.activePill else colors.cardSurface)
            .border(
                width = 1.dp,
                color = if (day.isToday) colors.accent.copy(alpha = 0.55f) else colors.secondary.copy(alpha = 0.2f),
                shape = shape,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = day.title,
                color = if (day.isToday) colors.accent else colors.primaryInk,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (day.hijri.isNotBlank()) {
                Text(
                    text = day.hijri,
                    color = colors.secondary,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        PrayerGrid(day.prayers)
    }
}

@Composable
private fun PrayerGrid(prayers: List<PrayerRowModel>) {
    val colors = LocalAppPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        prayers.chunked(3).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth()) {
                row.forEach { prayer ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = prayer.slot.title,
                            color = colors.secondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                        Text(
                            text = prayer.timeLabel,
                            color = colors.primaryInk,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekBanner(message: String, onRetry: () -> Unit) {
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
private fun WeekLoading() {
    val colors = LocalAppPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = colors.accent, modifier = Modifier.size(36.dp))
        Spacer(Modifier.height(16.dp))
        Text("Finding the week ahead…", color = colors.secondary)
    }
}

@Composable
private fun WeekError(message: String, onRetry: () -> Unit) {
    val colors = LocalAppPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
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
