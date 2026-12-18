package com.example.myqiblaprayer.ui.events

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.myqiblaprayer.domain.IslamicCalendarDate
import com.example.myqiblaprayer.domain.IslamicEvents2027
import com.example.myqiblaprayer.ui.theme.LocalAppPalette
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private enum class EventsSection(val label: String, val icon: ImageVector) {
    Events("Events", Icons.Rounded.Event),
    Months("Hijri Months", Icons.Rounded.CalendarMonth),
}

private val gregorianDate: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
private val weekday: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)

@Composable
fun EventsScreen(modifier: Modifier = Modifier) {
    var sectionName by rememberSaveable { mutableStateOf(EventsSection.Events.name) }
    val section = EventsSection.entries.firstOrNull { it.name == sectionName } ?: EventsSection.Events
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = LocalDate.now()
            if (now != today) today = now
            delay(60_000)
        }
    }
    val entries = when (section) {
        EventsSection.Events -> IslamicEvents2027.majorEvents
        EventsSection.Months -> IslamicEvents2027.hijriMonthStarts
    }
    val next = entries.firstOrNull { !it.date.isBefore(today) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "switcher") {
            EventsSectionSwitcher(
                section = section,
                onSectionChange = { sectionName = it.name },
            )
        }
        item(key = "caption") {
            Text(
                text = "Official MUIS Takwim 2027 · 1448H–1449H",
                color = LocalAppPalette.current.secondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        item(key = "hero") {
            if (next != null) {
                NextEventHero(
                    entry = next,
                    today = today,
                    eyebrow = if (section == EventsSection.Months) "Next Hijri month" else "Next event",
                )
            } else {
                FinishedNote(
                    message = if (section == EventsSection.Months) {
                        "Every Hijri month in the 2027 takwim has begun."
                    } else {
                        "Every major event in the 2027 takwim has passed."
                    },
                )
            }
        }
        items(entries, key = { "${it.date}-${it.hijri}" }) { entry ->
            EventRow(
                entry = entry,
                today = today,
                isNext = entry == next,
            )
        }
    }
}

@Composable
private fun EventsSectionSwitcher(
    section: EventsSection,
    onSectionChange: (EventsSection) -> Unit,
) {
    val colors = LocalAppPalette.current
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, colors.accent.copy(alpha = 0.28f), shape)
            .background(colors.cardSurface)
            .selectableGroup()
            .padding(4.dp),
    ) {
        EventsSection.entries.forEach { item ->
            val selected = item == section
            val background by animateColorAsState(
                targetValue = if (selected) colors.activePill else Color.Transparent,
                animationSpec = tween(durationMillis = 180),
                label = "eventsSectionFill",
            )
            val content by animateColorAsState(
                targetValue = if (selected) colors.accent else colors.secondary,
                animationSpec = tween(durationMillis = 180),
                label = "eventsSectionInk",
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(background)
                    .selectable(
                        selected = selected,
                        onClick = { onSectionChange(item) },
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun NextEventHero(
    entry: IslamicCalendarDate,
    today: LocalDate,
    eyebrow: String,
) {
    val colors = LocalAppPalette.current
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardSurface)
            .border(1.dp, colors.accent.copy(alpha = 0.45f), shape)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = eyebrow,
                color = colors.secondary,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            CountdownBadge(label = countdownLabel(today, entry.date))
        }
        Text(
            text = entry.name,
            color = colors.accent,
            style = MaterialTheme.typography.headlineMedium,
        )
        if (entry.hijri != entry.name) {
            Text(
                text = entry.hijri,
                color = colors.primaryInk,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Text(
            text = "${entry.date.format(weekday)} · ${entry.date.format(gregorianDate)}",
            color = colors.secondary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun CountdownBadge(label: String) {
    val colors = LocalAppPalette.current
    Text(
        text = label,
        color = colors.onAccent,
        fontWeight = FontWeight.SemiBold,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(colors.accent)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun FinishedNote(message: String) {
    val colors = LocalAppPalette.current
    Text(
        text = message,
        color = colors.secondary,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.cardSurface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    )
}

@Composable
private fun EventRow(
    entry: IslamicCalendarDate,
    today: LocalDate,
    isNext: Boolean,
) {
    val colors = LocalAppPalette.current
    val isPast = entry.date.isBefore(today)
    val shape = RoundedCornerShape(20.dp)
    val background = when {
        isNext -> colors.activePill
        else -> colors.cardSurface
    }
    val border = when {
        isNext -> colors.accent.copy(alpha = 0.55f)
        isPast -> colors.secondary.copy(alpha = 0.12f)
        else -> colors.accent.copy(alpha = 0.28f)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isPast) 0.48f else 1f)
            .clip(shape)
            .background(background)
            .border(1.dp, border, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = entry.name,
            color = if (isNext) colors.accent else colors.primaryInk,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.titleMedium,
        )
        if (entry.hijri != entry.name) {
            Text(
                text = entry.hijri,
                color = colors.secondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(
            text = entry.date.format(weekday),
            color = if (isPast) colors.secondary else colors.primaryInk,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = entry.date.format(gregorianDate),
            color = colors.secondary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

private fun countdownLabel(today: LocalDate, date: LocalDate): String {
    val days = ChronoUnit.DAYS.between(today, date)
    return when {
        days <= 0L -> "Today"
        days == 1L -> "In 1 day"
        else -> "In $days days"
    }
}
