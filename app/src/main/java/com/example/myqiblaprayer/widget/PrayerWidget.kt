package com.example.myqiblaprayer.widget

import android.content.Context
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.LocalState
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.wrapContentHeight
import androidx.glance.material3.ColorProviders
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.datastore.preferences.core.Preferences
import com.example.myqiblaprayer.MainActivity
import com.example.myqiblaprayer.R
import com.example.myqiblaprayer.data.PrayerRepository
import com.example.myqiblaprayer.domain.PrayerSchedule
import com.example.myqiblaprayer.domain.WidgetModel
import com.example.myqiblaprayer.domain.WidgetPrayer
import com.example.myqiblaprayer.ui.theme.AppThemePalette
import com.example.myqiblaprayer.ui.theme.toColorScheme
import java.time.ZonedDateTime

class PrayerWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(180.dp, 70.dp),
            DpSize(250.dp, 130.dp),
        ),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = PrayerRepository(context)
        val fallbackPalette = repository.readTheme()
        val fallbackModel = loadModel(context)
        provideContent {
            val prefs = LocalState.current as? Preferences
            val storedTheme = prefs?.get(WidgetGlanceState.themeKey)
            val storedModel = WidgetGlanceState.decode(prefs?.get(WidgetGlanceState.modelKey))
            val stamp = prefs?.get(WidgetGlanceState.stampKey) ?: 0L
            val palette = if (storedTheme != null) AppThemePalette.fromStored(storedTheme) else fallbackPalette
            val model = storedModel ?: fallbackModel
            key(stamp, palette.name, model.nextEpochMillis, model.nextName) {
                GlanceTheme(colors = ColorProviders(palette.toColorScheme())) {
                    PrayerWidgetContent(model, palette)
                }
            }
        }
    }

    companion object {
        suspend fun loadModel(context: Context): WidgetModel {
            val state = PrayerRepository(context).readState()
            val zone = PrayerSchedule.zoneOf(
                state.timezone.ifBlank { state.months.firstOrNull()?.timezone.orEmpty() },
            )
            val months = state.months.filter { it.methodId == state.methodId }
            return PrayerSchedule.widgetModel(
                city = state.city,
                authority = state.authorityLabel,
                months = months,
                now = ZonedDateTime.now(zone),
            )
        }
    }
}

class PrayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PrayerWidget()
}

@Composable
private fun PrayerWidgetContent(model: WidgetModel, palette: AppThemePalette) {
    val roomy = LocalSize.current.height >= 120.dp
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(palette.background))
            .cornerRadius(20.dp)
            .padding(start = 8.dp, top = 6.dp, end = 8.dp, bottom = 6.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth().wrapContentHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = GlanceModifier.defaultWeight().wrapContentHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = model.locationLabel,
                    style = TextStyle(
                        color = ColorProvider(palette.primaryInk),
                        fontSize = if (roomy) 15.sp else 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = model.authorityLabel,
                    style = TextStyle(
                        color = ColorProvider(palette.accent),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            }
            Column(
                modifier = GlanceModifier.wrapContentHeight(),
                horizontalAlignment = Alignment.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = model.nextName,
                    style = TextStyle(
                        color = ColorProvider(palette.accent),
                        fontSize = if (roomy) 15.sp else 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                    ),
                    maxLines = 1,
                )
                CountdownLine(model, palette)
            }
        }
        Spacer(modifier = GlanceModifier.height(4.dp))
        Row(
            modifier = GlanceModifier.fillMaxWidth().wrapContentHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            model.prayers.forEach { prayer ->
                val column = GlanceModifier
                    .defaultWeight()
                    .wrapContentHeight()
                    .semantics { contentDescription = prayer.name }
                key(prayer.name) {
                    PrayerCell(
                        prayer = prayer,
                        nextPrayerName = model.nextName,
                        palette = palette,
                        modifier = column,
                    )
                }
            }
        }
    }
}

@Composable
private fun CountdownLine(model: WidgetModel, palette: AppThemePalette) {
    val reached = PrayerSchedule.hasReached(System.currentTimeMillis(), model.nextEpochMillis)
    val prefix = buildString {
        if (model.nextTime.isNotBlank()) append(model.nextTime)
        if (model.nextIsTomorrow) {
            if (isNotEmpty()) append(" · ")
            append("Tomorrow")
        }
        if (reached) {
            if (isNotEmpty()) append(" · ")
            append("now")
        }
    }
    val ticking = model.nextEpochMillis > 0L && !reached
    if (prefix.isBlank() && !ticking) return
    Row(
        modifier = GlanceModifier.wrapContentHeight(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.End,
    ) {
        if (prefix.isNotBlank()) {
            Text(
                text = prefix,
                style = TextStyle(
                    color = ColorProvider(palette.primaryInk),
                    fontSize = 11.sp,
                    textAlign = TextAlign.End,
                ),
                maxLines = 1,
            )
        }
        if (ticking) {
            if (prefix.isNotBlank()) {
                Text(
                    text = " · ",
                    style = TextStyle(
                        color = ColorProvider(palette.primaryInk),
                        fontSize = 11.sp,
                    ),
                    maxLines = 1,
                )
            }
            LiveCountdown(
                epochMillis = model.nextEpochMillis,
                color = palette.accent,
            )
        }
    }
}

@Composable
private fun LiveCountdown(epochMillis: Long, color: Color) {
    val context = LocalContext.current
    val targetElapsedRealtimeMs = SystemClock.elapsedRealtime() + (epochMillis - System.currentTimeMillis())
    val remoteViews = RemoteViews(context.packageName, R.layout.widget_chronometer).apply {
        setChronometerCountDown(R.id.widget_chronometer, true)
        setChronometer(R.id.widget_chronometer, targetElapsedRealtimeMs, null, true)
        setTextColor(R.id.widget_chronometer, color.toArgb())
    }
    AndroidRemoteViews(
        remoteViews = remoteViews,
        modifier = GlanceModifier.wrapContentHeight(),
    )
}

@Composable
private fun PrayerCell(
    prayer: WidgetPrayer,
    nextPrayerName: String,
    palette: AppThemePalette,
    modifier: GlanceModifier,
) {
    val isActive = prayer.name == nextPrayerName
    val pill = if (isActive) {
        modifier
            .cornerRadius(6.dp)
            .background(ColorProvider(palette.activePill))
    } else {
        modifier
            .cornerRadius(0.dp)
            .background(ColorProvider(Color.Transparent))
    }.padding(start = 4.dp, top = 3.dp, end = 4.dp, bottom = 3.dp)
    Column(
        modifier = pill,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = prayer.name,
            style = TextStyle(
                color = ColorProvider(if (isActive) palette.accent else palette.secondary),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
        Text(
            text = prayer.time,
            style = TextStyle(
                color = ColorProvider(if (isActive) palette.accent else palette.primaryInk),
                fontSize = 12.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
    }
}
