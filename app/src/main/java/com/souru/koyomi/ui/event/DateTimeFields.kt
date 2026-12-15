package com.souru.koyomi.ui.event

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.souru.koyomi.R
import com.souru.koyomi.ui.common.InlineMonthCalendar
import com.souru.koyomi.ui.common.TimeWheels
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Which inline picker is open. Only one at a time, so the form stays short. */
enum class DtField { START_DATE, START_TIME, END_DATE, END_TIME, TASK_DATE, TASK_TIME, UNTIL }

/** Tappable value ("12月15日(火)", "10:00"); highlighted while its picker is open. */
@Composable
internal fun ValueChip(text: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .padding(start = 6.dp)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
internal fun rememberDateLabelFormatter(): (LocalDate) -> String {
    val locale = Locale.getDefault()
    val (short, long) = when (locale.language) {
        "ja", "zh" -> "M月d日(EEE)" to "yyyy年M月d日(EEE)"
        "ko" -> "M월 d일 (EEE)" to "yyyy년 M월 d일 (EEE)"
        else -> "EEE, MMM d" to "EEE, MMM d, yyyy"
    }
    val thisYear = remember(locale) { DateTimeFormatter.ofPattern(short, locale) }
    val otherYear = remember(locale) { DateTimeFormatter.ofPattern(long, locale) }
    return { date -> date.format(if (date.year == LocalDate.now().year) thisYear else otherYear) }
}

/** Expands/collapses an inline picker under its row. */
@Composable
internal fun InlinePanel(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Column(modifier = Modifier.padding(bottom = 8.dp)) { content() }
    }
}

/** 今日 / 明日 / 1週間後 shortcuts above the calendar. */
@Composable
internal fun QuickDateChips(base: LocalDate, onPick: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        AssistChip(onClick = { onPick(today) }, label = { Text(stringResource(R.string.back_to_today)) })
        AssistChip(onClick = { onPick(today.plusDays(1)) }, label = { Text(stringResource(R.string.tomorrow_label)) })
        AssistChip(onClick = { onPick(base.plusWeeks(1)) }, label = { Text(stringResource(R.string.quick_plus_week)) })
    }
}

/**
 * 開始 / 終了 row: label, date chip, time chip. Tapping a chip opens its
 * picker right below the row; picking a date closes it again, the time wheels
 * stay until another chip (or the same one) is tapped.
 */
@Composable
internal fun DateTimeRow(
    label: String,
    value: LocalDateTime,
    showTime: Boolean,
    dateField: DtField,
    timeField: DtField?,
    open: DtField?,
    onOpen: (DtField?) -> Unit,
    weekStart: DayOfWeek,
    onChange: (LocalDateTime) -> Unit,
    note: String? = null,
    minDate: LocalDate? = null,
    timeExtras: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val dateLabel = rememberDateLabelFormatter()
    val timeFormatter = com.souru.koyomi.util.rememberDeviceTimeFormatter()
    val toggle = { field: DtField -> onOpen(if (open == field) null else field) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            if (note != null) {
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ValueChip(dateLabel(value.toLocalDate()), open == dateField) { toggle(dateField) }
        if (showTime && timeField != null) {
            ValueChip(value.toLocalTime().format(timeFormatter), open == timeField) { toggle(timeField) }
        }
    }

    InlinePanel(visible = open == dateField) {
        QuickDateChips(base = value.toLocalDate()) { date ->
            onChange(LocalDateTime.of(date, value.toLocalTime()))
            onOpen(null)
        }
        InlineMonthCalendar(
            selected = value.toLocalDate(),
            weekStart = weekStart,
            minDate = minDate,
            onSelect = { date ->
                onChange(LocalDateTime.of(date, value.toLocalTime()))
                onOpen(null)
            },
        )
    }
    if (timeField != null) {
        InlinePanel(visible = showTime && open == timeField) {
            TimeWheels(
                time = value.toLocalTime(),
                is24Hour = DateFormat.is24HourFormat(context),
                onChange = { t -> onChange(LocalDateTime.of(value.toLocalDate(), t)) },
            )
            timeExtras()
        }
    }
}

/** 30分 / 1時間 / ... shortcuts under the end-time wheels. */
@Composable
internal fun DurationChips(start: LocalDateTime, onPick: (LocalDateTime) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        listOf(15L, 30L, 60L, 90L, 120L).forEach { minutes ->
            AssistChip(
                onClick = { onPick(start.plusMinutes(minutes)) },
                label = { Text(durationLabel(Duration.ofMinutes(minutes))) },
            )
        }
    }
}

/** "1時間30分" / "1 h 30 min"; days for multi-day spans. */
@Composable
internal fun durationLabel(d: Duration): String {
    val days = d.toDays()
    val hours = d.toHours() % 24
    val minutes = d.toMinutes() % 60
    val parts = buildList {
        if (days > 0) add(stringResource(R.string.duration_days, days.toInt()))
        if (hours > 0) add(stringResource(R.string.duration_hours, hours.toInt()))
        if (minutes > 0 || (days == 0L && hours == 0L)) add(stringResource(R.string.duration_minutes, minutes.toInt()))
    }
    return parts.joinToString(stringResource(R.string.duration_separator))
}

/** Inline time wheels for a task's optional time of day. */
@Composable
internal fun TaskTimeWheel(time: LocalTime, onChange: (LocalTime) -> Unit) {
    val context = LocalContext.current
    TimeWheels(
        time = time,
        is24Hour = DateFormat.is24HourFormat(context),
        onChange = onChange,
    )
}
