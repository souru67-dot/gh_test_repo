package com.souru.koyomi.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.souru.koyomi.R
import com.souru.koyomi.data.holiday.Holidays
import com.souru.koyomi.ui.theme.LocalCalendarColors
import com.souru.koyomi.util.monthGridDays
import com.souru.koyomi.util.orderedWeekDays
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

/**
 * A small month calendar that sits inline under a date row. One tap picks
 * the day (no OK button); the arrows step months. Replaces the Material
 * DatePicker dialog, which needed a dialog, a tap and a confirm per change.
 */
@Composable
fun InlineMonthCalendar(
    selected: LocalDate,
    weekStart: DayOfWeek,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    minDate: LocalDate? = null,
) {
    var month by remember { mutableStateOf(YearMonth.from(selected)) }
    LaunchedEffect(selected) { month = YearMonth.from(selected) }
    val locale = Locale.getDefault()
    val title = remember(month, locale) {
        month.format(
            DateTimeFormatter.ofPattern(
                when (locale.language) {
                    "ja", "zh" -> "yyyy年M月"
                    "ko" -> "yyyy년 M월"
                    else -> "MMMM yyyy"
                },
                locale,
            ),
        )
    }
    val calendarColors = LocalCalendarColors.current
    val today = LocalDate.now()
    val days = remember(month, weekStart) { monthGridDays(month, weekStart) }
    // Only as many rows as the month needs, so short months don't leave a blank row.
    val rows = remember(days, month) {
        days.chunked(7).filter { week -> week.any { YearMonth.from(it) == month } }
    }

    Column(modifier = modifier.padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            )
            IconButton(onClick = { month = month.minusMonths(1) }) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.prev_month),
                )
            }
            IconButton(onClick = { month = month.plusMonths(1) }) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.next_month),
                )
            }
        }
        Row {
            orderedWeekDays(weekStart).forEach { dow ->
                Text(
                    text = dow.getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    color = when (dow) {
                        DayOfWeek.SUNDAY -> calendarColors.sunday
                        DayOfWeek.SATURDAY -> calendarColors.saturday
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 4.dp),
                )
            }
        }
        rows.forEach { week ->
            Row {
                week.forEach { date ->
                    val inMonth = YearMonth.from(date) == month
                    val isSelected = date == selected
                    val enabled = minDate == null || !date.isBefore(minDate)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1.15f),
                    ) {
                        if (inMonth) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .then(
                                        when {
                                            isSelected -> Modifier.background(
                                                MaterialTheme.colorScheme.primary,
                                                CircleShape,
                                            )
                                            date == today -> Modifier.border(
                                                1.dp,
                                                MaterialTheme.colorScheme.primary,
                                                CircleShape,
                                            )
                                            else -> Modifier
                                        },
                                    )
                                    .then(
                                        if (enabled) {
                                            Modifier.clickable(
                                                onClickLabel = date.toString(),
                                            ) { onSelect(date) }
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .alpha(if (enabled) 1f else 0.35f),
                            ) {
                                Text(
                                    text = date.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        Holidays.isRedDay(date) -> calendarColors.sunday
                                        date.dayOfWeek == DayOfWeek.SATURDAY -> calendarColors.saturday
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Hour and minute wheels (minutes in 5-minute steps). The value changes as
 * soon as a wheel settles — no keyboard, no OK button. A minute that is not
 * on the 5-minute grid (an imported 10:17) is kept until the minute wheel is
 * actually moved.
 */
@Composable
fun TimeWheels(
    time: LocalTime,
    is24Hour: Boolean,
    onChange: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = Locale.getDefault()
    val hourFormatter = remember(is24Hour, locale) {
        when {
            is24Hour -> DateTimeFormatter.ofPattern("H", locale)
            locale.language == "ja" || locale.language == "zh" || locale.language == "ko" ->
                DateTimeFormatter.ofPattern("a h", locale)
            else -> DateTimeFormatter.ofPattern("h a", locale)
        }
    }
    val hours = remember { (0..23).toList() }
    val minutes = remember { (0..55 step 5).toList() }
    // Latest value, so a wheel settling after the other one moved doesn't undo it.
    val current by androidx.compose.runtime.rememberUpdatedState(time)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Wheel(
            count = hours.size,
            selectedIndex = time.hour,
            label = { LocalTime.of(hours[it], 0).format(hourFormatter) },
            onSelected = { onChange(current.withHour(hours[it])) },
            width = if (is24Hour) 72.dp else 104.dp,
        )
        Text(
            ":",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Wheel(
            count = minutes.size,
            selectedIndex = time.minute / 5,
            label = { "%02d".format(minutes[it]) },
            onSelected = { onChange(current.withMinute(minutes[it])) },
            width = 72.dp,
        )
    }
}

private const val WHEEL_VISIBLE = 5
private const val WHEEL_LOOPS = 1000

/** A looping, snapping wheel. Reports the centred index once scrolling stops. */
@Composable
private fun Wheel(
    count: Int,
    selectedIndex: Int,
    label: (Int) -> String,
    onSelected: (Int) -> Unit,
    width: Dp,
    itemHeight: Dp = 40.dp,
) {
    val middle = count * (WHEEL_LOOPS / 2)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = middle + selectedIndex)
    val fling = rememberSnapFlingBehavior(lazyListState = state, snapPosition = SnapPosition.Center)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reported = remember { mutableStateOf(selectedIndex) }
    val latestOnSelected by androidx.compose.runtime.rememberUpdatedState(onSelected)

    val centred by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - centre) }?.index
                ?: state.firstVisibleItemIndex
        }
    }

    // A tick per item passing the centre line.
    LaunchedEffect(state) {
        snapshotFlow { centred }.distinctUntilChanged().collect {
            if (state.isScrollInProgress) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    // Commit when the wheel comes to rest.
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }
            .distinctUntilChanged()
            .filter { !it }
            .collect {
                val index = centred % count
                if (index != reported.value) {
                    reported.value = index
                    latestOnSelected(index)
                }
            }
    }
    // Follow outside changes (e.g. the end time moving with the start).
    LaunchedEffect(selectedIndex) {
        if (selectedIndex != reported.value && !state.isScrollInProgress) {
            reported.value = selectedIndex
            val base = centred - centred % count
            state.scrollToItem(base + selectedIndex)
        }
    }

    Box(
        modifier = Modifier
            .width(width)
            .height(itemHeight * WHEEL_VISIBLE),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight)
                .background(
                    MaterialTheme.colorScheme.secondaryContainer,
                    RoundedCornerShape(12.dp),
                ),
        )
        LazyColumn(
            state = state,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = itemHeight * (WHEEL_VISIBLE / 2)),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(count * WHEEL_LOOPS) { i ->
                val distance = abs(i - centred)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .clickable { scope.launch { state.animateScrollToItem(i) } },
                ) {
                    Text(
                        text = label(i % count),
                        style = if (distance == 0) MaterialTheme.typography.titleLarge
                        else MaterialTheme.typography.titleMedium,
                        fontWeight = if (distance == 0) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (distance == 0) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.alpha(
                            when (distance) {
                                0 -> 1f
                                1 -> 0.6f
                                else -> 0.3f
                            },
                        ),
                    )
                }
            }
        }
    }
}
