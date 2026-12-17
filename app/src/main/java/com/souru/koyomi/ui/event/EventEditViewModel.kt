package com.souru.koyomi.ui.event

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.souru.koyomi.KoyomiApplication
import com.souru.koyomi.data.CalendarRepository
import com.souru.koyomi.data.SettingsRepository
import com.souru.koyomi.data.model.CalendarInfo
import com.souru.koyomi.data.model.EventColor
import com.souru.koyomi.data.model.EventDraft
import com.souru.koyomi.util.RepeatFreq
import com.souru.koyomi.util.RepeatRule
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How a save applies to a recurring event. */
enum class SaveScope { ALL, THIS_ONLY }

/** What the editor is editing: a calendar event or a local task. */
enum class EditorMode { EVENT, TASK }

data class EditorUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val mode: EditorMode = EditorMode.EVENT,
    /** Existing items cannot switch between event and task. */
    val modeLocked: Boolean = false,
    /** Task mode: time of day, or null for a date-only task. */
    val taskTime: LocalTime? = null,
    /** The event being edited already repeats (drives the save-scope dialog). */
    val isRecurring: Boolean = false,
    val title: String = "",
    val allDay: Boolean = false,
    val start: LocalDateTime = LocalDateTime.now(),
    val end: LocalDateTime = LocalDateTime.now().plusHours(1),
    val calendars: List<CalendarInfo> = emptyList(),
    val calendarId: Long? = null,
    val location: String = "",
    val description: String = "",
    val reminderMinutes: Int? = null,
    val repeat: RepeatRule = RepeatRule(),
    /** Selectable palette for the current calendar's account. */
    val eventColors: List<EventColor> = emptyList(),
    /** null = calendar default color. */
    val eventColor: EventColor? = null,
    val saving: Boolean = false,
    val saved: Boolean = false,
)

/** Google's standard event palette, used when an account has no synced Colors. */
private val FALLBACK_EVENT_COLORS = listOf(
    0xFF7986CB, 0xFF33B679, 0xFF8E24AA, 0xFFE67C73, 0xFFF6BF26, 0xFFF4511E,
    0xFF039BE5, 0xFF616161, 0xFF3F51B5, 0xFF0B8043, 0xFFD50000,
).map { EventColor(key = null, color = it.toInt()) }

class EventEditViewModel(
    private val repository: CalendarRepository,
    private val settingsRepository: SettingsRepository,
    private val taskRepository: com.souru.koyomi.data.task.TaskRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val eventId: Long = savedStateHandle["eventId"] ?: -1L
    private val beginMs: Long = savedStateHandle["beginMs"] ?: -1L
    private val endMs: Long = savedStateHandle["endMs"] ?: -1L
    private val dateEpochDay: Long = savedStateHandle["dateEpochDay"] ?: -1L
    private val taskId: Long = savedStateHandle["taskId"] ?: -1L

    /** Preserved when re-saving an existing task. */
    private var taskDone: Boolean = false

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    /** First day of the week for the inline date pickers. */
    val weekStart: StateFlow<DayOfWeek> = settingsRepository.weekStart
        .stateIn(viewModelScope, SharingStarted.Eagerly, DayOfWeek.SUNDAY)

    /** BEGIN of the instance being edited; identifies the exception occurrence. */
    private var originalInstanceBegin: Long = -1L

    /**
     * Recurring events: the editor shows the TAPPED occurrence, but the row's
     * DTSTART is the series' first occurrence. A save to the whole series
     * applies the user's change as a shift relative to the occurrence, so
     * editing the 10th meeting no longer moves the series start to it (which
     * erased every earlier occurrence).
     */
    private var seriesStart: LocalDateTime? = null
    private var occurrenceStart: LocalDateTime? = null

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val zone = ZoneId.systemDefault()
        // The editor only offers calendars the user can actually write to;
        // read-only ones (holiday subscriptions etc.) stay out of the picker.
        val allCalendars = repository.loadCalendars()
        val writableCalendars = allCalendars.filter { it.isWritable }

        // Existing local task.
        if (taskId >= 0) {
            val task = taskRepository.getTask(taskId)
            if (task != null) {
                taskDone = task.done
                _uiState.value = EditorUiState(
                    loading = false,
                    isNew = false,
                    mode = EditorMode.TASK,
                    modeLocked = true,
                    title = task.title,
                    start = task.dueDate.atStartOfDay(),
                    end = task.dueDate.atStartOfDay().plusHours(1),
                    taskTime = task.time,
                    reminderMinutes = task.reminderMinutes,
                    eventColors = FALLBACK_EVENT_COLORS,
                    eventColor = task.color?.let { EventColor(key = null, color = it) },
                )
                return
            }
        }

        if (eventId >= 0) {
            val details = repository.loadEventDetails(eventId)
            if (details != null) {
                val start: LocalDateTime
                val end: LocalDateTime
                if (details.allDay) {
                    // Prefer the tapped instance (UTC midnights) so a recurring
                    // all-day event opens on the occurrence, with its real span
                    // (recurring rows carry DURATION, not DTEND).
                    val b = if (beginMs >= 0) beginMs else details.dtStart
                    val startDay = Instant.ofEpochMilli(b).atZone(ZoneOffset.UTC).toLocalDate()
                    val endExclusive = (if (endMs > b) endMs else details.dtEnd)
                        ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                        ?: startDay.plusDays(1)
                    start = startDay.atStartOfDay()
                    end = maxOf(startDay, endExclusive.minusDays(1)).atStartOfDay()
                } else {
                    // Prefer the tapped instance's times (correct for recurring events).
                    val b = if (beginMs >= 0) beginMs else details.dtStart
                    val e = if (endMs >= 0) endMs else (details.dtEnd ?: (b + 3_600_000L))
                    start = Instant.ofEpochMilli(b).atZone(zone).toLocalDateTime()
                    end = Instant.ofEpochMilli(e).atZone(zone).toLocalDateTime()
                }
                originalInstanceBegin = if (beginMs >= 0) beginMs else details.dtStart
                if (!details.rrule.isNullOrBlank()) {
                    occurrenceStart = start
                    seriesStart = if (details.allDay) {
                        Instant.ofEpochMilli(details.dtStart).atZone(ZoneOffset.UTC)
                            .toLocalDate().atStartOfDay()
                    } else {
                        Instant.ofEpochMilli(details.dtStart).atZone(zone).toLocalDateTime()
                    }
                }

                val palette = loadPalette(
                    allCalendars.find { it.id == details.calendarId },
                )
                val currentColor = when {
                    !details.eventColorKey.isNullOrBlank() ->
                        palette.find { it.key == details.eventColorKey }
                            ?: EventColor(details.eventColorKey, details.eventColor)
                    details.eventColor != 0 ->
                        EventColor(null, details.eventColor)
                    else -> null
                }

                _uiState.value = EditorUiState(
                    loading = false,
                    isNew = false,
                    modeLocked = true,
                    isRecurring = !details.rrule.isNullOrBlank(),
                    title = details.title,
                    allDay = details.allDay,
                    start = start,
                    end = end,
                    calendars = writableCalendars,
                    calendarId = details.calendarId,
                    location = details.location.orEmpty(),
                    description = details.description.orEmpty(),
                    reminderMinutes = details.reminderMinutes,
                    repeat = RepeatRule.parse(details.rrule),
                    eventColors = palette,
                    eventColor = currentColor,
                )
                return
            }
        }

        // New event.
        val date = if (dateEpochDay >= 0) LocalDate.ofEpochDay(dateEpochDay) else LocalDate.now()
        val startTime = if (date == LocalDate.now()) {
            // Next full hour — but never wrap past midnight onto 0:00 today.
            val now = LocalTime.now()
            if (now.hour >= 23) LocalTime.of(23, 0) else now.plusHours(1).withMinute(0)
        } else {
            LocalTime.of(9, 0)
        }
        val start = LocalDateTime.of(date, startTime)
        // Preselect: the calendar chosen in settings, else the one the user
        // last saved to, else the first writable one.
        val preferredId = settingsRepository.defaultCalendarId.first()
        val lastUsedId = settingsRepository.lastUsedCalendarId.first()
        val defaultCalendar = writableCalendars.find { it.id == preferredId }
            ?: writableCalendars.find { it.id == lastUsedId }
            ?: writableCalendars.firstOrNull()
        _uiState.value = EditorUiState(
            loading = false,
            isNew = true,
            start = start,
            end = start.plusHours(1),
            calendars = writableCalendars,
            calendarId = defaultCalendar?.id,
            eventColors = loadPalette(defaultCalendar),
        )
    }

    /** Synced palette for the calendar's account, or Google's standard 11 colors. */
    private suspend fun loadPalette(calendar: CalendarInfo?): List<EventColor> {
        val synced = calendar?.let { repository.loadEventColors(it.accountName) }.orEmpty()
        return synced.ifEmpty { FALLBACK_EVENT_COLORS }
    }

    /** Switch between event and task (new items only). */
    fun setMode(mode: EditorMode) {
        if (_uiState.value.modeLocked) return
        _uiState.update { state ->
            state.copy(
                mode = mode,
                // Tasks use the standalone palette; events use the calendar's.
                eventColors = FALLBACK_EVENT_COLORS,
                eventColor = null,
            )
        }
        if (mode == EditorMode.EVENT) {
            // Switching back from a task: restore the calendar's own palette.
            viewModelScope.launch {
                val state = _uiState.value
                val palette = loadPalette(state.calendars.find { it.id == state.calendarId })
                _uiState.update { it.copy(eventColors = palette) }
            }
        }
    }

    fun setTaskTime(time: LocalTime?) = _uiState.update { it.copy(taskTime = time) }

    fun setTitle(value: String) = _uiState.update { it.copy(title = value) }
    fun setLocation(value: String) = _uiState.update { it.copy(location = value) }
    fun setDescription(value: String) = _uiState.update { it.copy(description = value) }
    fun setAllDay(value: Boolean) = _uiState.update { it.copy(allDay = value) }
    fun setReminder(minutes: Int?) = _uiState.update { it.copy(reminderMinutes = minutes) }
    fun setEventColor(color: EventColor?) = _uiState.update { it.copy(eventColor = color) }

    fun setCalendar(id: Long) {
        val calendar = _uiState.value.calendars.find { it.id == id } ?: return
        if (!calendar.isWritable) return
        _uiState.update { it.copy(calendarId = id) }
        // The palette (and the validity of a picked color key) is per-account.
        viewModelScope.launch {
            val calendar = _uiState.value.calendars.find { it.id == id }
            val palette = loadPalette(calendar)
            _uiState.update { state ->
                state.copy(
                    eventColors = palette,
                    eventColor = state.eventColor?.let { current ->
                        palette.find { it.color == current.color } // best-effort remap
                    },
                )
            }
        }
    }

    fun setRepeatFreq(freq: RepeatFreq) = _uiState.update { state ->
        val byDays = if (freq == RepeatFreq.WEEKLY && state.repeat.byDays.isEmpty()) {
            setOf(state.start.dayOfWeek)
        } else {
            state.repeat.byDays
        }
        state.copy(
            repeat = state.repeat.copy(freq = freq, byDays = byDays, raw = null),
        )
    }

    fun toggleRepeatDay(day: DayOfWeek) = _uiState.update { state ->
        val current = state.repeat.byDays
        val next = if (day in current) current - day else current + day
        // Keep at least one day selected for a weekly rule.
        state.copy(
            repeat = state.repeat.copy(
                byDays = if (next.isEmpty()) setOf(state.start.dayOfWeek) else next,
            ),
        )
    }

    fun setRepeatUntil(date: LocalDate?) = _uiState.update { state ->
        state.copy(repeat = state.repeat.copy(until = date))
    }

    /** Moving the start keeps the event duration; the end follows. */
    fun setStart(value: LocalDateTime) = _uiState.update { state ->
        val duration = Duration.between(state.start, state.end)
        state.copy(start = value, end = value.plus(duration))
    }

    fun setEnd(value: LocalDateTime) = _uiState.update { state ->
        if (value.isBefore(state.start)) {
            state.copy(end = state.start.plusHours(1))
        } else {
            state.copy(end = value)
        }
    }

    fun save(scope: SaveScope = SaveScope.ALL) {
        val state = _uiState.value
        if (state.saving) return
        if (state.mode == EditorMode.TASK) {
            saveTask(state)
            return
        }
        val calendarId = state.calendarId ?: return
        _uiState.update { it.copy(saving = true) }

        val zone = ZoneId.systemDefault()
        val thisOnly = scope == SaveScope.THIS_ONLY && state.isRecurring && eventId >= 0
        // Whole-series save: shift the series start by however far the user
        // moved this occurrence, keeping the edited length.
        val (start, end) = run {
            val series = seriesStart
            val occurrence = occurrenceStart
            // (If the user dropped the repeat, the single event stays where
            // they see it rather than jumping back to the series start.)
            val stillRepeats = state.repeat.toRRule() != null
            if (!thisOnly && stillRepeats && series != null && occurrence != null) {
                val shifted = series.plus(Duration.between(occurrence, state.start))
                shifted to shifted.plus(Duration.between(state.start, state.end))
            } else {
                state.start to state.end
            }
        }
        val draft = EventDraft(
            id = if (eventId >= 0) eventId else null,
            calendarId = calendarId,
            title = state.title.trim(),
            allDay = state.allDay,
            startMillis = if (state.allDay) {
                start.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
            } else {
                start.atZone(zone).toInstant().toEpochMilli()
            },
            endMillis = if (state.allDay) {
                maxOf(start.toLocalDate(), end.toLocalDate())
                    .atStartOfDay(zone).toInstant().toEpochMilli()
            } else {
                end.atZone(zone).toInstant().toEpochMilli()
            },
            location = state.location.trim(),
            description = state.description.trim(),
            rrule = if (thisOnly) null else state.repeat.toRRule(),
            reminderMinutes = state.reminderMinutes,
            eventColor = state.eventColor,
        )
        viewModelScope.launch {
            val ok = when {
                draft.id == null -> repository.createEvent(draft) != null
                thisOnly -> repository.updateEventInstance(eventId, originalInstanceBegin, draft)
                else -> repository.updateEvent(draft)
            }
            if (ok) settingsRepository.setLastUsedCalendarId(calendarId)
            _uiState.update { it.copy(saving = false, saved = ok) }
        }
    }

    private fun saveTask(state: EditorUiState) {
        if (state.title.isBlank()) return
        _uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            val id = taskRepository.saveTask(
                com.souru.koyomi.data.task.Task(
                    id = if (taskId >= 0) taskId else 0L,
                    title = state.title,
                    dueDate = state.start.toLocalDate(),
                    timeMinutes = state.taskTime?.let { it.hour * 60 + it.minute },
                    color = state.eventColor?.color,
                    reminderMinutes = state.reminderMinutes,
                    done = taskDone,
                ),
            )
            _uiState.update { it.copy(saving = false, saved = id >= 0) }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as KoyomiApplication
                EventEditViewModel(
                    repository = app.container.calendarRepository,
                    settingsRepository = app.container.settingsRepository,
                    taskRepository = app.container.taskRepository,
                    savedStateHandle = createSavedStateHandle(),
                )
            }
        }
    }
}
