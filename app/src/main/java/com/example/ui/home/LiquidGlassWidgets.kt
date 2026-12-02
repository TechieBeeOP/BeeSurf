package com.example.ui.home

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.LocalGlassStyle
import com.example.widgets.CitySearchResult
import com.example.widgets.HomeWidgetType
import com.example.widgets.HomeWidgetsState
import com.example.widgets.QuickDockShortcut
import com.example.widgets.WeatherWidgetData
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders the user's selected optional Android 16 Liquid Glass widgets below the Speed Dial grid.
 */
@Composable
fun HomeWidgetsShelf(
    state: HomeWidgetsState,
    isEditMode: Boolean,
    onRemoveWidget: (HomeWidgetType) -> Unit,
    onMoveWidget: (HomeWidgetType, Int) -> Unit,
    onToggleClockVariant: () -> Unit,
    onSearchWeatherCities: suspend (String) -> List<CitySearchResult>,
    onSelectWeatherCity: (CitySearchResult) -> Unit,
    onRequestWeatherGps: () -> Unit,
    onRefreshWeather: () -> Unit,
    onUpdateQuickEvent: (title: String, time: String) -> Unit,
    onOpenDockUrl: (String) -> Unit,
    onUpdateDockShortcut: (index: Int, label: String, glyph: String, url: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCityPicker by remember { mutableStateOf(false) }
    var showEventEditor by remember { mutableStateOf(false) }
    var editingDockIndex by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        state.activeWidgets.forEachIndexed { index, widgetType ->
            EditableWidgetContainer(
                widgetType = widgetType,
                isEditMode = isEditMode,
                canMoveUp = index > 0,
                canMoveDown = index < state.activeWidgets.lastIndex,
                onRemove = { onRemoveWidget(widgetType) },
                onMoveUp = { onMoveWidget(widgetType, -1) },
                onMoveDown = { onMoveWidget(widgetType, 1) }
            ) {
                when (widgetType) {
                    HomeWidgetType.CLOCK_DATE -> LiquidClockDateWidget(
                        isAnalog = state.clockAnalogMode,
                        onToggleVariant = onToggleClockVariant
                    )

                    HomeWidgetType.WEATHER -> LiveWeatherGlassWidget(
                        weather = state.weather,
                        onOpenCityPicker = { showCityPicker = true },
                        onRefresh = onRefreshWeather
                    )

                    HomeWidgetType.WEEKLY_CALENDAR -> WeeklyCalendarEventWidget(
                        eventTitle = state.quickEventTitle,
                        eventTime = state.quickEventTime,
                        onEditEvent = { showEventEditor = true }
                    )

                    HomeWidgetType.BATTERY_STORAGE -> BatteryStorageCirclesWidget()

                    HomeWidgetType.MEDIA_CONTROLLER -> MiniMediaControllerWidget()

                    HomeWidgetType.QUICK_DOCK -> QuickSocialDockWidget(
                        items = state.quickDockItems,
                        isEditMode = isEditMode,
                        onOpenUrl = onOpenDockUrl,
                        onEditItem = { idx -> editingDockIndex = idx }
                    )
                }
            }
        }
    }

    if (showCityPicker) {
        WeatherCityPickerDialog(
            currentCity = state.weather.cityName,
            onSearchCities = onSearchWeatherCities,
            onSelectCity = { result ->
                showCityPicker = false
                onSelectWeatherCity(result)
            },
            onUseGps = {
                showCityPicker = false
                onRequestWeatherGps()
            },
            onDismiss = { showCityPicker = false }
        )
    }

    if (showEventEditor) {
        QuickEventEditorDialog(
            initialTitle = state.quickEventTitle,
            initialTime = state.quickEventTime,
            onDismiss = { showEventEditor = false },
            onSave = { title, time ->
                onUpdateQuickEvent(title, time)
                showEventEditor = false
            }
        )
    }

    editingDockIndex?.let { idx ->
        val item = state.quickDockItems.getOrNull(idx)
        if (item != null) {
            DockShortcutEditorDialog(
                item = item,
                onDismiss = { editingDockIndex = null },
                onSave = { label, glyph, url ->
                    onUpdateDockShortcut(idx, label, glyph, url)
                    editingDockIndex = null
                }
            )
        }
    }
}

@Composable
private fun EditableWidgetContainer(
    widgetType: HomeWidgetType,
    isEditMode: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onRemove: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_widget_${widgetType.id}")
    ) {
        content()
        if (isEditMode) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canMoveUp) {
                    SmallEditBadgeButton(
                        icon = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Move widget up",
                        bgColor = Color(0xFF1E293B).copy(alpha = 0.86f),
                        onClick = onMoveUp,
                        testTag = "widget_move_up_${widgetType.id}"
                    )
                }
                if (canMoveDown) {
                    SmallEditBadgeButton(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Move widget down",
                        bgColor = Color(0xFF1E293B).copy(alpha = 0.86f),
                        onClick = onMoveDown,
                        testTag = "widget_move_down_${widgetType.id}"
                    )
                }
                SmallEditBadgeButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Remove ${widgetType.title}",
                    bgColor = Color(0xFFDC2626).copy(alpha = 0.90f),
                    onClick = onRemove,
                    testTag = "widget_remove_${widgetType.id}"
                )
            }
        }
    }
}

@Composable
private fun SmallEditBadgeButton(
    icon: ImageVector,
    contentDescription: String,
    bgColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, GlassWhite.copy(alpha = 0.45f), CircleShape)
            .testTag(testTag)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = GlassWhite,
            modifier = Modifier.size(16.dp)
        )
    }
}

// ============================================================================
// 1. LIQUID CLOCK & DATE WIDGET
// ============================================================================
@Composable
private fun LiquidClockDateWidget(
    isAnalog: Boolean,
    onToggleVariant: () -> Unit
) {
    val style = LocalGlassStyle.current
    val primaryText = if (style.isDark) GlassWhite else Color(0xFF0F172A)
    val secondaryText = if (style.isDark) GlassWhite.copy(alpha = 0.74f) else Color(0xFF475569)
    val pillFill = if (style.isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF0F172A).copy(alpha = 0.08f)

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val date = remember(nowMillis) { Date(nowMillis) }
    val timeText = remember(nowMillis / 1000L) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
    }
    val dayOfWeek = remember(nowMillis / 60_000L) {
        SimpleDateFormat("EEEE", Locale.getDefault()).format(date)
    }
    val dateLabel = remember(nowMillis / 60_000L) {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(date)
    }

    LiquidGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggleVariant),
        shape = RoundedCornerShape(28.dp),
        tone = GlassTone.FROSTED_LIGHT
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(pillFill)
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "$dayOfWeek, $dateLabel",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        ),
                        color = primaryText
                    )
                }

                Text(
                    text = timeText,
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-1.5).sp
                    ),
                    color = primaryText
                )

                Text(
                    text = if (isAnalog) "Tap for Digital Focus" else "Tap for Analog Dial",
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryText
                )
            }

            if (isAnalog) {
                AnalogClockSquircle(
                    nowMillis = nowMillis,
                    accent = style.accentColor,
                    primaryText = primaryText,
                    fill = pillFill
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(pillFill)
                        .border(1.dp, primaryText.copy(alpha = 0.15f), RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    SolarLineDuotoneIcon(
                        kind = SolarIconKind.HISTORY,
                        tint = primaryText.copy(alpha = 0.88f),
                        contentDescription = "Switch to analog clock",
                        size = 28.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalogClockSquircle(
    nowMillis: Long,
    accent: Color,
    primaryText: Color,
    fill: Color
) {
    val calendar = remember(nowMillis / 1000L) {
        Calendar.getInstance().apply { timeInMillis = nowMillis }
    }
    val hour = calendar.get(Calendar.HOUR)
    val minute = calendar.get(Calendar.MINUTE)
    val second = calendar.get(Calendar.SECOND)

    Box(
        modifier = Modifier
            .size(84.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(fill)
            .border(1.dp, primaryText.copy(alpha = 0.18f), RoundedCornerShape(26.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(68.dp)) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f - 4.dp.toPx()

            // Subtle 12-hour tick markers
            for (i in 0 until 12) {
                val angle = (i * 30.0 - 90.0) * PI / 180.0
                val inner = if (i % 3 == 0) r * 0.78f else r * 0.86f
                drawLine(
                    color = primaryText.copy(alpha = if (i % 3 == 0) 0.65f else 0.30f),
                    start = Offset(c.x + (cos(angle) * inner).toFloat(), c.y + (sin(angle) * inner).toFloat()),
                    end = Offset(c.x + (cos(angle) * r).toFloat(), c.y + (sin(angle) * r).toFloat()),
                    strokeWidth = if (i % 3 == 0) 1.8.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Hour hand
            val hourAngle = (((hour + minute / 60.0) * 30.0) - 90.0) * PI / 180.0
            drawLine(
                color = primaryText,
                start = c,
                end = Offset(c.x + (cos(hourAngle) * r * 0.50f).toFloat(), c.y + (sin(hourAngle) * r * 0.50f).toFloat()),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Minute hand
            val minAngle = ((minute * 6.0) - 90.0) * PI / 180.0
            drawLine(
                color = primaryText.copy(alpha = 0.90f),
                start = c,
                end = Offset(c.x + (cos(minAngle) * r * 0.72f).toFloat(), c.y + (sin(minAngle) * r * 0.72f).toFloat()),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Second hand
            val secAngle = ((second * 6.0) - 90.0) * PI / 180.0
            drawLine(
                color = Color(0xFFEF4444),
                start = c,
                end = Offset(c.x + (cos(secAngle) * r * 0.78f).toFloat(), c.y + (sin(secAngle) * r * 0.78f).toFloat()),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round
            )

            drawCircle(color = accent, radius = 3.dp.toPx(), center = c)
        }
    }
}

// ============================================================================
// 2. LIVE WEATHER GLASS CARD
// ============================================================================
@Composable
private fun LiveWeatherGlassWidget(
    weather: WeatherWidgetData,
    onOpenCityPicker: () -> Unit,
    onRefresh: () -> Unit
) {
    val style = LocalGlassStyle.current
    val primaryText = if (style.isDark) GlassWhite else Color(0xFF0F172A)
    val secondaryText = if (style.isDark) GlassWhite.copy(alpha = 0.76f) else Color(0xFF475569)
    val pillFill = if (style.isDark) Color.White.copy(alpha = 0.11f) else Color(0xFF0F172A).copy(alpha = 0.06f)

    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        tone = GlassTone.FROSTED_LIGHT
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(pillFill)
                            .testTag("weather_city_picker_button")
                            .clickable(role = Role.Button, onClick = onOpenCityPicker)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Change weather city",
                            tint = primaryText,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = weather.cityName,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = weather.currentTempC?.let { "${it}°" } ?: "--°",
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 42.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = primaryText
                        )
                        Column(modifier = Modifier.padding(bottom = 6.dp)) {
                            Text(
                                text = weather.errorMessage ?: weather.conditionLabel,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            weather.feelsLikeC?.let { feels ->
                                Text(
                                    text = "Feels like ${feels}°",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = secondaryText
                                )
                            }
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (weather.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(34.dp),
                            strokeWidth = 2.5.dp,
                            color = style.accentColor
                        )
                    } else {
                        WeatherGlyphCanvas(
                            weatherCode = weather.weatherCode,
                            isDay = weather.isDay,
                            size = 54.dp
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("weather_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh weather",
                            tint = secondaryText,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            if (weather.dailyForecast.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    weather.dailyForecast.forEach { day ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(pillFill)
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = day.dayLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = primaryText,
                                maxLines = 1
                            )
                            WeatherGlyphCanvas(
                                weatherCode = day.weatherCode,
                                isDay = true,
                                size = 24.dp
                            )
                            Text(
                                text = "${day.maxTempC}° / ${day.minTempC}°",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = secondaryText,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherGlyphCanvas(
    weatherCode: Int,
    isDay: Boolean,
    size: Dp
) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w / 2f, h / 2f)
        val r = this.size.minDimension * 0.34f

        when {
            weatherCode == 0 && !isDay -> {
                // Crisp crescent moon
                drawCircle(color = Color(0xFFCBD5E1), radius = r, center = c)
                drawCircle(
                    color = Color(0xFF1E293B),
                    radius = r * 0.82f,
                    center = Offset(c.x + r * 0.42f, c.y - r * 0.24f)
                )
            }

            weatherCode in 51..99 -> {
                // Cloud + rain droplets
                drawCircle(color = Color(0xFFE2E8F0), radius = r * 0.72f, center = Offset(c.x - r * 0.35f, c.y - r * 0.1f))
                drawCircle(color = Color(0xFFF1F5F9), radius = r * 0.85f, center = Offset(c.x + r * 0.18f, c.y - r * 0.2f))
                val dropY = c.y + r * 0.72f
                listOf(-0.45f, 0f, 0.45f).forEach { dx ->
                    drawLine(
                        color = Color(0xFF38BDF8),
                        start = Offset(c.x + r * dx, dropY - r * 0.24f),
                        end = Offset(c.x + r * dx - r * 0.12f, dropY + r * 0.25f),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            weatherCode in 1..48 -> {
                // Warm sun peeking behind matte cloud
                drawCircle(color = Color(0xFFF59E0B), radius = r * 0.72f, center = Offset(c.x + r * 0.30f, c.y - r * 0.30f))
                drawCircle(color = Color(0xFFE2E8F0), radius = r * 0.68f, center = Offset(c.x - r * 0.30f, c.y + r * 0.18f))
                drawCircle(color = Color(0xFFF8FAFC), radius = r * 0.78f, center = Offset(c.x + r * 0.16f, c.y + r * 0.20f))
            }

            else -> {
                // Warm radiant sun matching Second Image's orange sun orb
                drawCircle(color = Color(0xFFFBBF24).copy(alpha = 0.28f), radius = r * 1.32f, center = c)
                drawCircle(color = Color(0xFFF59E0B), radius = r, center = c)
            }
        }
    }
}

// ============================================================================
// 3. WEEKLY CALENDAR & QUICK EVENT PILL
// ============================================================================
@Composable
private fun WeeklyCalendarEventWidget(
    eventTitle: String,
    eventTime: String,
    onEditEvent: () -> Unit
) {
    val style = LocalGlassStyle.current
    val primaryText = if (style.isDark) GlassWhite else Color(0xFF0F172A)
    val secondaryText = if (style.isDark) GlassWhite.copy(alpha = 0.72f) else Color(0xFF475569)
    val pillFill = if (style.isDark) Color.White.copy(alpha = 0.11f) else Color(0xFF0F172A).copy(alpha = 0.06f)

    val weekDays = remember {
        val today = Calendar.getInstance()
        val todayDayOfYear = today.get(Calendar.DAY_OF_YEAR)
        val cal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        }
        val dayNameFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val monthShortFmt = SimpleDateFormat("MMM", Locale.getDefault())
        (0 until 6).map { offset ->
            val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, offset) }
            Triple(
                dayNameFmt.format(c.time),
                c.get(Calendar.DAY_OF_MONTH).toString(),
                c.get(Calendar.DAY_OF_YEAR) == todayDayOfYear
            )
        } to Pair(today.get(Calendar.DAY_OF_MONTH).toString(), monthShortFmt.format(today.time).uppercase())
    }

    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        tone = GlassTone.FROSTED_LIGHT
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Horizontal Mon - Sat week strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                weekDays.first.forEach { (dayLabel, dayNumber, isToday) ->
                    val bg = if (isToday) {
                        style.accentColor.copy(alpha = if (style.isDark) 0.34f else 0.24f)
                    } else {
                        pillFill
                    }
                    val border = if (isToday) style.accentColor.copy(alpha = 0.85f) else Color.Transparent
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(bg)
                            .border(1.dp, border, RoundedCornerShape(16.dp))
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = dayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isToday) primaryText else secondaryText
                        )
                        Text(
                            text = dayNumber,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = primaryText
                        )
                    }
                }
            }

            // Upcoming quick event / note pill below week strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(pillFill)
                    .testTag("calendar_quick_event_pill")
                    .clickable(role = Role.Button, onClick = onEditEvent)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(style.accentColor.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = weekDays.second.first,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                            color = primaryText,
                            lineHeight = 14.sp
                        )
                        Text(
                            text = weekDays.second.second,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = secondaryText,
                            lineHeight = 10.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = eventTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = eventTime,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit quick event",
                    tint = secondaryText,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

// ============================================================================
// 4. DEVICE BATTERY & STORAGE CIRCLES
// ============================================================================
@Composable
private fun BatteryStorageCirclesWidget() {
    val context = LocalContext.current
    val style = LocalGlassStyle.current
    val primaryText = if (style.isDark) GlassWhite else Color(0xFF0F172A)
    val secondaryText = if (style.isDark) GlassWhite.copy(alpha = 0.72f) else Color(0xFF475569)

    var batteryPct by remember { mutableStateOf(readBatteryPercent(context)) }
    var storageFreePct by remember { mutableStateOf(readAvailableStoragePercent()) }

    LaunchedEffect(Unit) {
        while (true) {
            batteryPct = readBatteryPercent(context)
            storageFreePct = readAvailableStoragePercent()
            delay(15_000L)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularMetricGlassCard(
            label = "Battery",
            percent = batteryPct,
            ringColor = Color(0xFF34D399),
            primaryText = primaryText,
            secondaryText = secondaryText,
            icon = SolarIconKind.SHIELD,
            modifier = Modifier.weight(1f)
        )
        CircularMetricGlassCard(
            label = "Storage Free",
            percent = storageFreePct,
            ringColor = Color(0xFF60A5FA),
            primaryText = primaryText,
            secondaryText = secondaryText,
            icon = SolarIconKind.FOLDER,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CircularMetricGlassCard(
    label: String,
    percent: Int,
    ringColor: Color,
    primaryText: Color,
    secondaryText: Color,
    icon: SolarIconKind,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(
        modifier = modifier.height(126.dp),
        shape = RoundedCornerShape(28.dp),
        tone = GlassTone.FROSTED_LIGHT
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SolarLineDuotoneIcon(
                    kind = icon,
                    tint = ringColor,
                    contentDescription = label,
                    size = 20.dp
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = secondaryText,
                    maxLines = 1
                )
                Text(
                    text = "${percent}%",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = primaryText
                )
            }

            Box(
                modifier = Modifier.size(56.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 5.5.dp.toPx()
                    val inset = strokeWidth / 2f
                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                    drawArc(
                        color = primaryText.copy(alpha = 0.14f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = (percent.coerceIn(0, 100) / 100f) * 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
                Text(
                    text = "$percent",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = primaryText
                )
            }
        }
    }
}

private fun readBatteryPercent(context: Context): Int {
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val prop = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    if (prop in 0..100) return prop
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    return if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 50
}

private fun readAvailableStoragePercent(): Int {
    return runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.totalBytes.coerceAtLeast(1L)
        val available = stat.availableBytes.coerceAtLeast(0L)
        ((available.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
    }.getOrDefault(50)
}

// ============================================================================
// 5. MINI MEDIA CONTROLLER PILL
// ============================================================================
@Composable
private fun MiniMediaControllerWidget() {
    val context = LocalContext.current
    val style = LocalGlassStyle.current
    val primaryText = if (style.isDark) GlassWhite else Color(0xFF0F172A)
    val secondaryText = if (style.isDark) GlassWhite.copy(alpha = 0.72f) else Color(0xFF475569)
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    var isPlaying by remember { mutableStateOf(audioManager?.isMusicActive == true) }

    LaunchedEffect(audioManager) {
        while (true) {
            isPlaying = audioManager?.isMusicActive == true
            delay(2_000L)
        }
    }

    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        tone = GlassTone.FROSTED_LIGHT
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(style.accentColor.copy(alpha = 0.24f)),
                contentAlignment = Alignment.Center
            ) {
                SolarLineDuotoneIcon(
                    kind = SolarIconKind.VIDEO,
                    tint = primaryText,
                    contentDescription = "System media playback",
                    size = 22.dp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isPlaying) "Now Playing" else "Media Controller",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isPlaying) "System audio active" else "Tap play to resume system media",
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = {
                    dispatchMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                    isPlaying = !isPlaying
                },
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (style.isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF0F172A).copy(alpha = 0.10f))
                    .testTag("media_widget_play_pause")
            ) {
                if (isPlaying) {
                    SolarLineDuotoneIcon(
                        kind = SolarIconKind.PAUSE,
                        tint = primaryText,
                        contentDescription = "Pause media",
                        size = 20.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play media",
                        tint = primaryText
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(
                onClick = { dispatchMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_NEXT) },
                modifier = Modifier
                    .size(44.dp)
                    .testTag("media_widget_next")
            ) {
                SolarLineDuotoneIcon(
                    kind = SolarIconKind.FORWARD,
                    tint = primaryText,
                    contentDescription = "Next track",
                    size = 20.dp
                )
            }
        }
    }
}

private fun dispatchMediaKey(audioManager: AudioManager?, keyCode: Int) {
    if (audioManager == null) return
    val down = KeyEvent(KeyEvent.ACTION_DOWN, keyCode)
    val up = KeyEvent(KeyEvent.ACTION_UP, keyCode)
    audioManager.dispatchMediaKeyEvent(down)
    audioManager.dispatchMediaKeyEvent(up)
}

// ============================================================================
// 6. QUICK SOCIAL / CUSTOM APP DOCK PILL
// ============================================================================
@Composable
private fun QuickSocialDockWidget(
    items: List<QuickDockShortcut>,
    isEditMode: Boolean,
    onOpenUrl: (String) -> Unit,
    onEditItem: (Int) -> Unit
) {
    val style = LocalGlassStyle.current
    val primaryText = if (style.isDark) GlassWhite else Color(0xFF0F172A)
    val circleFill = if (style.isDark) Color.White.copy(alpha = 0.13f) else Color(0xFF0F172A).copy(alpha = 0.08f)

    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(34.dp),
        tone = GlassTone.FROSTED_LIGHT
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.take(5).forEachIndexed { index, shortcut ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .testTag("quick_dock_item_${shortcut.id}")
                        .clickable(role = Role.Button) {
                            if (isEditMode) onEditItem(index) else onOpenUrl(shortcut.url)
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(circleFill)
                            .border(
                                1.dp,
                                if (isEditMode) style.accentColor else primaryText.copy(alpha = 0.20f),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = shortcut.badgeGlyph,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            ),
                            color = primaryText
                        )
                    }
                    Text(
                        text = shortcut.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = primaryText.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

// ============================================================================
// FROSTED WIDGET PICKER GALLERY SHEET
// ============================================================================
@Composable
fun WidgetPickerBottomSheet(
    activeWidgets: List<HomeWidgetType>,
    onAddWidget: (HomeWidgetType) -> Unit,
    onRemoveWidget: (HomeWidgetType) -> Unit,
    onDismiss: () -> Unit
) {
    val style = LocalGlassStyle.current
    val primaryText = if (style.isDark) GlassWhite else Color(0xFF0F172A)
    val secondaryText = if (style.isDark) GlassWhite.copy(alpha = 0.72f) else Color(0xFF475569)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter
        ) {
            LiquidGlassSurface(
                modifier = Modifier
                    .widthIn(max = 540.dp)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .clickable(enabled = false) {},
                shape = RoundedCornerShape(30.dp),
                tone = GlassTone.OBSIDIAN_PANEL
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.WIDGETS,
                                tint = style.accentColor,
                                contentDescription = null,
                                size = 22.dp
                            )
                            Column {
                                Text(
                                    text = "Liquid Glass Widgets",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = primaryText
                                )
                                Text(
                                    text = "Optional cards placed below Speed Dial",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = secondaryText
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("widget_picker_close")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close widget picker",
                                tint = primaryText
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(HomeWidgetType.entries, key = { it.id }) { widget ->
                            val isAdded = widget in activeWidgets
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(
                                        if (style.isDark) Color.White.copy(alpha = 0.08f)
                                        else Color(0xFF0F172A).copy(alpha = 0.05f)
                                    )
                                    .border(
                                        1.dp,
                                        if (isAdded) style.accentColor.copy(alpha = 0.55f)
                                        else primaryText.copy(alpha = 0.12f),
                                        RoundedCornerShape(20.dp)
                                    )
                                    .testTag("widget_picker_item_${widget.id}")
                                    .clickable(role = Role.Button) {
                                        if (isAdded) onRemoveWidget(widget) else onAddWidget(widget)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(style.accentColor.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (widget) {
                                        HomeWidgetType.WEEKLY_CALENDAR -> Icon(
                                            imageVector = Icons.Rounded.DateRange,
                                            contentDescription = null,
                                            tint = style.accentColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        else -> {
                                            val solarKind = when (widget) {
                                                HomeWidgetType.CLOCK_DATE -> SolarIconKind.HISTORY
                                                HomeWidgetType.WEATHER -> SolarIconKind.SUN_THEME
                                                HomeWidgetType.BATTERY_STORAGE -> SolarIconKind.SHIELD
                                                HomeWidgetType.MEDIA_CONTROLLER -> SolarIconKind.VIDEO
                                                HomeWidgetType.QUICK_DOCK -> SolarIconKind.WIDGETS
                                                HomeWidgetType.WEEKLY_CALENDAR -> SolarIconKind.WIDGETS
                                            }
                                            SolarLineDuotoneIcon(
                                                kind = solarKind,
                                                tint = style.accentColor,
                                                contentDescription = null,
                                                size = 22.dp
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = widget.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = primaryText
                                    )
                                    Text(
                                        text = widget.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = secondaryText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isAdded) style.accentColor.copy(alpha = 0.25f)
                                            else primaryText.copy(alpha = 0.12f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isAdded) Icons.Rounded.Check else Icons.Rounded.Add,
                                        contentDescription = if (isAdded) "Added" else "Add widget",
                                        tint = if (isAdded) style.accentColor else primaryText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// WEATHER CITY PICKER & EDITORS
// ============================================================================
@Composable
private fun WeatherCityPickerDialog(
    currentCity: String,
    onSearchCities: suspend (String) -> List<CitySearchResult>,
    onSelectCity: (CitySearchResult) -> Unit,
    onUseGps: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<CitySearchResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weather Location") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Current: $currentCity",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(
                    onClick = onUseGps,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("weather_use_gps_button")
                ) {
                    Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Use Current GPS Location")
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { next ->
                        query = next
                        scope.launch {
                            searching = true
                            results = onSearchCities(next)
                            searching = false
                        }
                    },
                    label = { Text("Search city (e.g. Tokyo, London, Cairo)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("weather_city_search_input")
                )
                if (searching) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        results.take(5).forEach { city ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectCity(city) }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = city.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun QuickEventEditorDialog(
    initialTitle: String,
    initialTime: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var time by remember { mutableStateOf(initialTime) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick Event / Note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Event or Note Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = time,
                    onValueChange = { time = it },
                    label = { Text("Time / Subtitle") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title, time) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun DockShortcutEditorDialog(
    item: QuickDockShortcut,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var label by remember { mutableStateOf(item.label) }
    var glyph by remember { mutableStateOf(item.badgeGlyph) }
    var url by remember { mutableStateOf(item.url) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize Dock Shortcut") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = glyph,
                    onValueChange = { glyph = it.take(2) },
                    label = { Text("Icon Text (1-2 chars)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(label, glyph, url) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
