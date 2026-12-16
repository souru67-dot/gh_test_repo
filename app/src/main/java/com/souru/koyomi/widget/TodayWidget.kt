package com.souru.koyomi.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.souru.koyomi.KoyomiApplication
import com.souru.koyomi.R
import com.souru.koyomi.data.model.EventInstance
import com.souru.koyomi.data.task.Task
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

class TodayWidgetReceiver : KoyomiWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

/**
 * 予定とタスク — a Google-Calendar-style agenda that starts at 2x2.
 *
 * Header: today's date, weekday and month, plus a "+" that opens a new event.
 * Below, a scrolling list: today's events still ahead and today's open
 * ToDos (tap the ring to complete one), then the coming week's days that have
 * anything on them, each under a quiet date heading. Narrow sizes stack the
 * time under the title; wider ones put it in its own column.
 */
class TodayWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(SIZE_SMALL, SIZE_TALL, SIZE_WIDE),
    )

    private class Day(
        val date: LocalDate,
        val events: List<EventInstance>,
        val tasks: List<Task>,
    )

    private class Snapshot(
        val days: List<Day>,
        val look: WidgetLook,
        val premium: Boolean,
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideFreshContent(
            load = {
                Snapshot(
                    days = loadAgenda(context),
                    look = resolveWidgetLook(context, id),
                    premium = isPremiumUnlocked(context),
                )
            },
        ) { s ->
            GlanceTheme(colors = widgetColors(s.look)) {
                if (!s.premium) {
                    WidgetPremiumLock(context, s.look)
                } else {
                    Agenda(context, s.days, s.look)
                }
            }
        }
    }

    private suspend fun loadAgenda(context: Context): List<Day> {
        val app = context.applicationContext as KoyomiApplication
        val today = LocalDate.now()
        val end = today.plusDays(AGENDA_DAYS.toLong())
        val hidden = app.container.settingsRepository.hiddenCalendarIds.first()
        val eventsByDay = app.container.calendarRepository.loadEventsByDay(today, end, hidden)
        val tasksByDay = app.container.taskRepository.loadTasksByDay(today, end)
        return (0 until AGENDA_DAYS).map { offset ->
            val date = today.plusDays(offset.toLong())
            Day(
                date = date,
                events = dropFinishedToday(eventsByDay[date].orEmpty(), date)
                    .sortedWith(compareBy({ !it.allDay }, { it.begin })),
                tasks = tasksByDay[date].orEmpty().filter { !it.done },
            )
        }
    }

    @Composable
    private fun Agenda(context: Context, days: List<Day>, look: WidgetLook) {
        val size = LocalSize.current
        val wide = size.width >= 200.dp
        val today = days.first()
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(widgetBackground(look))
                .cornerRadius(24.dp)
                .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 4.dp),
        ) {
            Header(context, today.date)
            Spacer(modifier = GlanceModifier.height(6.dp))
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                // Today first — always, even when it's empty.
                if (today.events.isEmpty() && today.tasks.isEmpty()) {
                    item { EmptyToday(context) }
                } else {
                    items(today.events) { event ->
                        EventRow(context, today.date, event, wide)
                    }
                    items(today.tasks) { task ->
                        TaskRow(context, today.date, task, wide)
                    }
                }
                // Then the rest of the week, only the days with something on.
                for (day in days.drop(1)) {
                    if (day.events.isEmpty() && day.tasks.isEmpty()) continue
                    item {
                        DayHeading(context, day.date)
                    }
                    items(day.events) { event ->
                        EventRow(context, day.date, event, wide)
                    }
                    items(day.tasks) { task ->
                        TaskRow(context, day.date, task, wide)
                    }
                }
                item { Spacer(modifier = GlanceModifier.height(8.dp)) }
            }
        }
    }

    /** Big date, weekday and month on the left; "+" (new event) on the right. */
    @Composable
    private fun Header(context: Context, date: LocalDate) {
        val locale = Locale.getDefault()
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity(openDayIntent(context, date))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Column(modifier = GlanceModifier.defaultWeight().padding(start = 8.dp)) {
                Text(
                    text = date.dayOfWeek.getDisplayName(JavaTextStyle.FULL, locale),
                    style = TextStyle(
                        color = GlanceTheme.colors.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = if (locale.language == "ja" || locale.language == "zh") {
                        "${date.year}年${date.monthValue}月"
                    } else {
                        date.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale))
                    },
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 11.sp,
                    ),
                    maxLines = 1,
                )
            }
            Box(
                modifier = GlanceModifier
                    .size(30.dp)
                    .background(GlanceTheme.colors.primary)
                    .cornerRadius(15.dp)
                    .clickable(actionStartActivity(newEventIntent(context, date)))
                    .semantics { contentDescription = context.getString(R.string.widget_add_event) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+",
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
        }
    }

    @Composable
    private fun EmptyToday(context: Context) {
        Text(
            text = context.getString(R.string.widget_nothing_today),
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 12.sp,
            ),
            modifier = GlanceModifier.padding(top = 6.dp, bottom = 4.dp),
        )
    }

    /** "明日 · 17日(木)" / "19日(土)" above a later day's items. */
    @Composable
    private fun DayHeading(context: Context, date: LocalDate) {
        val locale = Locale.getDefault()
        val weekday = date.dayOfWeek.getDisplayName(JavaTextStyle.SHORT, locale)
        val day = if (locale.language == "ja" || locale.language == "zh") {
            "${date.monthValue}/${date.dayOfMonth}($weekday)"
        } else {
            "$weekday, ${date.format(DateTimeFormatter.ofPattern("MMM d", locale))}"
        }
        val label = if (date == LocalDate.now().plusDays(1)) {
            "${context.getString(R.string.tomorrow_label)} · $day"
        } else {
            day
        }
        Text(
            text = label,
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            ),
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 2.dp)
                .clickable(actionStartActivity(openDayIntent(context, date))),
        )
    }

    @Composable
    private fun EventRow(context: Context, date: LocalDate, event: EventInstance, wide: Boolean) {
        val title = event.title.ifBlank { context.getString(R.string.untitled) }
        val time = timeRange(context, event)
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
                .clickable(actionStartActivity(openDayIntent(context, date))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = GlanceModifier
                    .size(width = 3.dp, height = if (wide) 20.dp else 30.dp)
                    .background(eventColorProvider(event.color))
                    .cornerRadius(2.dp),
            ) {}
            if (wide) {
                Text(
                    text = time,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(start = 8.dp).width(76.dp),
                )
                Text(
                    text = title,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            } else {
                Column(modifier = GlanceModifier.padding(start = 8.dp)) {
                    Text(
                        text = title,
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = time,
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                        maxLines = 1,
                    )
                }
            }
        }
    }

    /** A ToDo: tap the ring to complete it right from the home screen. */
    @Composable
    private fun TaskRow(context: Context, date: LocalDate, task: Task, wide: Boolean) {
        val time = task.time?.let { com.souru.koyomi.util.deviceTimeFormatter(context).format(it) }
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = GlanceModifier
                    .size(26.dp)
                    .clickable(
                        actionRunCallback<CompleteTaskAction>(
                            actionParametersOf(CompleteTaskAction.TaskId to task.id),
                        ),
                    )
                    .semantics { contentDescription = context.getString(R.string.widget_complete_task) },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = "○",
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 15.sp,
                    ),
                )
            }
            Text(
                text = listOfNotNull(if (wide) null else time, task.title).joinToString("  "),
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp),
                maxLines = 1,
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity(openDayIntent(context, date))),
            )
            if (wide && time != null) {
                Text(
                    text = time,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(start = 6.dp),
                )
            }
        }
    }

    private fun timeRange(context: Context, event: EventInstance): String {
        if (event.allDay) return context.getString(R.string.all_day)
        val formatter = com.souru.koyomi.util.deviceTimeFormatter(context)
        val zone = ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(event.begin).atZone(zone)
        val end = Instant.ofEpochMilli(event.end).atZone(zone)
        return if (start.toLocalDate() == end.toLocalDate()) {
            "${formatter.format(start)}–${formatter.format(end)}"
        } else {
            formatter.format(start)
        }
    }

    private companion object {
        /** Today plus the following six days. */
        const val AGENDA_DAYS = 7
        val SIZE_SMALL = DpSize(110.dp, 110.dp)
        val SIZE_TALL = DpSize(110.dp, 220.dp)
        val SIZE_WIDE = DpSize(250.dp, 110.dp)
    }
}

/** The widget's ring: marks a ToDo done without opening the app. */
class CompleteTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[TaskId] ?: return
        val app = context.applicationContext as KoyomiApplication
        // setDone refreshes every widget once the change is saved.
        app.container.taskRepository.setDone(id, true)
    }

    companion object {
        val TaskId = ActionParameters.Key<Long>("koyomi_task_id")
    }
}
