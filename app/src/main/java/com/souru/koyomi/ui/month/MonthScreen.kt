package com.souru.koyomi.ui.month

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.CalendarViewMonth
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.souru.koyomi.R
import com.souru.koyomi.ui.common.offerUndo
import com.souru.koyomi.data.model.EventDetails
import com.souru.koyomi.data.model.EventInstance
import com.souru.koyomi.ui.common.KoyomiDatePickerDialog
import com.souru.koyomi.util.MonthPages
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.launch

private val SheetPeekHeight = 280.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthScreen(
    onCreateEvent: (LocalDate) -> Unit,
    onEditEvent: (eventId: Long, beginMs: Long, endMs: Long) -> Unit,
    onEditTask: (taskId: Long) -> Unit,
    onOpenTimeline: (mode: String, date: LocalDate) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenYear: () -> Unit,
    onOpenPremium: () -> Unit,
    deepLinkEpochDay: Long?,
    onDeepLinkConsumed: () -> Unit,
) {
    val viewModel: MonthViewModel = viewModel(factory = MonthViewModel.Factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val weekStart by viewModel.weekStart.collectAsStateWithLifecycle()
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val visibleMonth by viewModel.visibleMonth.collectAsStateWithLifecycle()
    val verticalScroll by viewModel.verticalScroll.collectAsStateWithLifecycle()
    val multiDayBars by viewModel.multiDayBars.collectAsStateWithLifecycle()
    val showWeekNumbers by viewModel.showWeekNumbers.collectAsStateWithLifecycle()
    val showRokuyo by viewModel.showRokuyo.collectAsStateWithLifecycle()
    val showSolarTerms by viewModel.showSolarTerms.collectAsStateWithLifecycle()
    val showLuckyDays by viewModel.showLuckyDays.collectAsStateWithLifecycle()
    val weatherByDay by viewModel.weatherByDay.collectAsStateWithLifecycle()
    val isPremium by viewModel.isPremium.collectAsStateWithLifecycle()
    // Premium-only shortcuts fall through to the paywall when locked.
    fun premiumOr(action: () -> Unit) {
        if (isPremium) action() else onOpenPremium()
    }
    val showLunarDate by viewModel.showLunarDate.collectAsStateWithLifecycle()
    val showMoonAge by viewModel.showMoonAge.collectAsStateWithLifecycle()
    val useJapaneseEra by viewModel.useJapaneseEra.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val reduceMotion = com.souru.koyomi.ui.common.rememberReduceMotion()
    val jumpFade = remember { androidx.compose.animation.core.Animatable(1f) }
    val jumpShift = remember { androidx.compose.animation.core.Animatable(0f) }
    val jumpDistancePx = with(androidx.compose.ui.platform.LocalDensity.current) { 32.dp.toPx() }
    val context = LocalContext.current

    var detailInstance by remember { mutableStateOf<EventInstance?>(null) }
    var detail by remember { mutableStateOf<EventDetails?>(null) }
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }
    var pendingDrop by remember { mutableStateOf<PendingDrop?>(null) }
    var pendingDuplicate by remember { mutableStateOf<EventInstance?>(null) }
    var showMonthJump by remember { mutableStateOf(false) }
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }

    val eventCreateFailedMsg = stringResource(R.string.event_create_failed)
    LaunchedEffect(Unit) {
        viewModel.copyFailed.collect { snackbarHostState.showSnackbar(eventCreateFailedMsg) }
    }
    val view = androidx.compose.ui.platform.LocalView.current
    val dropMovedTemplate = stringResource(R.string.drop_moved)
    val untitledLabel = stringResource(R.string.untitled)
    val undoLabel = stringResource(R.string.undo)
    val copyInsteadLabel = stringResource(R.string.drop_copy_instead)
    val taskDeletedTemplate = stringResource(R.string.task_deleted)
    LaunchedEffect(Unit) {
        val effectScope = this
        viewModel.deletedTasks.collect { task ->
            effectScope.launch {
                if (snackbarHostState.offerUndo(taskDeletedTemplate.format(task.title), undoLabel)) {
                    viewModel.restoreTask(task)
                }
            }
        }
    }
    val dropDateFormatter = remember {
        java.time.format.DateTimeFormatter.ofPattern(
            if (java.util.Locale.getDefault().language == "ja") "M月d日(EEE)" else "EEE, MMM d",
            java.util.Locale.getDefault(),
        )
    }
    LaunchedEffect(Unit) {
        val effectScope = this
        viewModel.dropOutcomes.collect { outcome ->
            when (outcome) {
                is MonthViewModel.DropOutcome.NeedsChoice ->
                    pendingDrop = PendingDrop(outcome.event, outcome.days)
                is MonthViewModel.DropOutcome.Moved -> {
                    // The event lands where the finger let go: confirm with a
                    // tick, and make the slip easy to take back.
                    view.performHapticFeedback(
                        if (android.os.Build.VERSION.SDK_INT >= 30) {
                            android.view.HapticFeedbackConstants.CONFIRM
                        } else {
                            android.view.HapticFeedbackConstants.VIRTUAL_KEY
                        },
                    )
                    val title = outcome.event.title.ifBlank { untitledLabel }
                    val date = outcome.event.startDate.plusDays(outcome.days).format(dropDateFormatter)
                    // A newer drop replaces the previous notice instead of queueing behind it.
                    snackbarHostState.currentSnackbarData?.dismiss()
                    effectScope.launch {
                        val visuals = DropMovedVisuals(
                            message = dropMovedTemplate.format(title, date),
                            actionLabel = undoLabel,
                            copyLabel = copyInsteadLabel,
                        )
                        val result = snackbarHostState.showSnackbar(visuals)
                        if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                            if (visuals.choseCopy) {
                                viewModel.turnMoveIntoCopy(outcome.event, outcome.days)
                            } else {
                                viewModel.undoMove(outcome.event, outcome.days)
                            }
                        }
                    }
                }
            }
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermission()
        // Pull in changes made on Google Calendar since the app was last open.
        viewModel.syncNow()
        viewModel.refreshWeather()
        onPauseOrDispose { }
    }

    val pagerState = rememberPagerState(
        initialPage = MonthPages.pageOf(YearMonth.now()),
        pageCount = { MonthPages.COUNT },
    )
    // Drag & drop across any number of months: one shared drag state, tracked
    // by the pager/list container (see eventDragHost); each composed month
    // grid registers a window-space resolver, and a drop is answered by
    // whichever month the finger is actually over.
    val dragState = remember { EventDragState() }
    val dropResolvers = remember {
        androidx.compose.runtime.mutableStateMapOf<YearMonth, (androidx.compose.ui.geometry.Offset) -> LocalDate?>()
    }
    val onDragDrop: (EventInstance, LocalDate, androidx.compose.ui.geometry.Offset) -> Unit =
        { event, source, at ->
            val target = dropResolvers.values.firstNotNullOfOrNull { it(at) }
            val days = target?.let { java.time.temporal.ChronoUnit.DAYS.between(source, it) } ?: 0L
            val lands = days != 0L && isPremium
            // The floating chip finishes the gesture: it settles where it was
            // dropped, or flies back home when the drop did nothing.
            val here = at - dragState.grabOffset
            dragState.landing = EventDragState.Landing(
                event = event,
                fromTopLeft = here,
                toTopLeft = if (lands) here else dragState.originTopLeft,
                returnHome = !lands,
                widthPx = dragState.chipWidthPx,
            )
            if (days != 0L) premiumOr { viewModel.dropEvent(event, days) }
        }
    var monthsCoords by remember {
        mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null)
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = MonthPages.pageOf(YearMonth.now()),
    )
    val edgePx = with(androidx.compose.ui.platform.LocalDensity.current) { 40.dp.toPx() }
    // Holding a drag at the left/right edge flips months (paged mode) after a
    // short dwell — quicker on each consecutive flip; at the top/bottom edge
    // the list scrolls (continuous mode). No distance limit either way.
    LaunchedEffect(dragState.event != null, verticalScroll) {
        if (dragState.event == null) return@LaunchedEffect
        var dwell = 0
        var streak = 0
        while (dragState.event != null) {
            val coords = monthsCoords?.takeIf { it.isAttached }
            if (coords != null) {
                val origin = coords.positionInWindow()
                val pos = dragState.position
                if (verticalScroll) {
                    val top = pos.y - origin.y
                    val bottom = origin.y + coords.size.height - pos.y
                    val speed = when {
                        top < edgePx -> -(edgePx - top.coerceAtLeast(0f))
                        bottom < edgePx -> edgePx - bottom.coerceAtLeast(0f)
                        else -> 0f
                    }
                    if (speed != 0f) listState.scrollBy(speed * 0.6f)
                    kotlinx.coroutines.delay(16)
                    continue
                }
                val target = when {
                    pos.x - origin.x < edgePx && pagerState.currentPage > 0 ->
                        pagerState.currentPage - 1
                    origin.x + coords.size.width - pos.x < edgePx &&
                        pagerState.currentPage < MonthPages.COUNT - 1 ->
                        pagerState.currentPage + 1
                    else -> null
                }
                if (target == null) {
                    dwell = 0
                    streak = 0
                } else if (++dwell >= (if (streak == 0) 5 else 3)) {
                    pagerState.animateScrollToPage(target)
                    dwell = 0
                    streak++
                }
            }
            kotlinx.coroutines.delay(100)
        }
    }
    LaunchedEffect(pagerState, verticalScroll) {
        if (!verticalScroll) {
            snapshotFlow { pagerState.currentPage }.collect { page ->
                viewModel.setVisibleMonth(MonthPages.monthAt(page))
            }
        }
    }
    LaunchedEffect(listState, verticalScroll) {
        if (verticalScroll) {
            snapshotFlow { listState.firstVisibleItemIndex }.collect { index ->
                viewModel.setVisibleMonth(MonthPages.monthAt(index))
            }
        }
    }

    suspend fun scrollToMonth(month: YearMonth) {
        val page = MonthPages.pageOf(month)
        val current = if (verticalScroll) listState.firstVisibleItemIndex else pagerState.currentPage
        if (abs(current - page) <= 3) {
            if (verticalScroll) listState.animateScrollToItem(page) else pagerState.animateScrollToPage(page)
        } else {
            // A far jump doesn't scroll past dozens of months; the view fades
            // out, swaps, and comes back in from the direction of travel.
            val forward = page > current
            if (!reduceMotion) {
                jumpFade.animateTo(0f, androidx.compose.animation.core.tween(durationMillis = 90))
            }
            if (verticalScroll) listState.scrollToItem(page) else pagerState.scrollToPage(page)
            if (!reduceMotion) {
                jumpShift.snapTo(if (forward) jumpDistancePx else -jumpDistancePx)
                kotlinx.coroutines.coroutineScope {
                    launch { jumpShift.animateTo(0f, com.souru.koyomi.ui.common.Motion.spring()) }
                    launch { jumpFade.animateTo(1f, com.souru.koyomi.ui.common.Motion.spring()) }
                }
            }
        }
    }

    // Widget taps arrive as an epoch-day extra: select the day and show its month.
    LaunchedEffect(deepLinkEpochDay) {
        val epochDay = deepLinkEpochDay ?: return@LaunchedEffect
        val date = LocalDate.ofEpochDay(epochDay)
        viewModel.select(date)
        scrollToMonth(YearMonth.from(date))
        onDeepLinkConsumed()
    }

    fun closeDetail() {
        detailInstance = null
        detail = null
    }

    BottomSheetScaffold(
        scaffoldState = rememberBottomSheetScaffoldState(),
        snackbarHost = {
            androidx.compose.material3.SnackbarHost(snackbarHostState) { data ->
                val visuals = data.visuals
                if (visuals is DropMovedVisuals) {
                    // Two answers to a drop: make it a copy instead, or take it back.
                    androidx.compose.material3.Snackbar(
                        actionOnNewLine = true,
                        action = {
                            Row {
                                TextButton(
                                    onClick = {
                                        visuals.choseCopy = true
                                        data.performAction()
                                    },
                                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                                        contentColor = androidx.compose.material3.SnackbarDefaults.actionColor,
                                    ),
                                ) { Text(visuals.copyLabel) }
                                TextButton(
                                    onClick = { data.performAction() },
                                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                                        contentColor = androidx.compose.material3.SnackbarDefaults.actionColor,
                                    ),
                                ) { Text(visuals.actionLabel) }
                            }
                        },
                    ) { Text(visuals.message) }
                } else {
                    androidx.compose.material3.Snackbar(data)
                }
            }
        },
        sheetPeekHeight = SheetPeekHeight,
        sheetDragHandle = {
            // Slim brand handle instead of the stock Material pill.
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .background(
                        MaterialTheme.colorScheme.outlineVariant,
                        CircleShape,
                    ),
            )
        },
        topBar = {
            MonthTopBar(
                month = visibleMonth,
                useJapaneseEra = useJapaneseEra,
                onTodayClick = {
                    viewModel.select(LocalDate.now())
                    scope.launch { scrollToMonth(YearMonth.now()) }
                },
                onOpenTimeline = { mode -> onOpenTimeline(mode, selectedDate) },
                onOpenSettings = onOpenSettings,
                onOpenSearch = onOpenSearch,
                onOpenTasks = onOpenTasks,
                onOpenYear = onOpenYear,
                onMonthClick = { showMonthJump = true },
            )
        },
        sheetContent = {
            DaySheetContent(
                date = selectedDate,
                rokuyo = if (showRokuyo) {
                    com.souru.koyomi.data.rokuyo.Kyureki.rokuyoFor(selectedDate)
                } else {
                    null
                },
                solarTerm = if (showSolarTerms) {
                    com.souru.koyomi.data.rokuyo.Kyureki.solarTermFor(selectedDate)
                } else {
                    null
                },
                luckyDays = if (showLuckyDays) {
                    com.souru.koyomi.data.rokuyo.Kyureki.luckyDaysFor(selectedDate)
                } else {
                    emptyList()
                },
                weather = weatherByDay[selectedDate]?.let { "${it.emoji} ${it.tempLabel}" },
                lunarDate = if (showLunarDate) {
                    com.souru.koyomi.data.rokuyo.Kyureki.lunarDateLabel(selectedDate)
                } else {
                    null
                },
                moonAge = if (showMoonAge) {
                    com.souru.koyomi.data.rokuyo.Kyureki.moonAgeFor(selectedDate)?.let { age ->
                        val phase = when (com.souru.koyomi.data.rokuyo.Kyureki.moonPhaseName(age)) {
                            "新月" -> R.string.moon_new
                            "上弦" -> R.string.moon_first_quarter
                            "満月" -> R.string.moon_full
                            "下弦" -> R.string.moon_last_quarter
                            else -> null
                        }
                        val rounded = String.format(Locale.getDefault(), "%.1f", age)
                        val label = stringResource(R.string.moon_age_label, rounded)
                        if (phase != null) "$label · ${stringResource(phase)}" else label
                    }
                } else {
                    null
                },
                events = state.eventsByDay[selectedDate].orEmpty(),
                tasks = state.tasksByDay[selectedDate].orEmpty(),
                calendars = state.calendars,
                detailInstance = detailInstance,
                detail = detail,
                onEventClick = { event ->
                    detailInstance = event
                    detail = null
                    scope.launch { detail = viewModel.loadDetails(event.eventId) }
                },
                onCloseDetail = ::closeDetail,
                onAdd = { onCreateEvent(selectedDate) },
                onEdit = { event ->
                    closeDetail()
                    onEditEvent(event.eventId, event.begin, event.end)
                },
                onDuplicate = { event -> pendingDuplicate = event },
                onDeleteRequest = { event ->
                    // `detail` belongs to the event shown in the sheet, so its
                    // RRULE tells us whether this is a recurring series. If it
                    // hasn't loaded yet, load it first — guessing "not
                    // recurring" would offer a plain delete that wipes the
                    // whole series.
                    scope.launch {
                        val loaded = detail?.takeIf { it.id == event.eventId }
                            ?: viewModel.loadDetails(event.eventId)
                        pendingDelete = PendingDelete(
                            event = event,
                            isRecurring = !loaded?.rrule.isNullOrBlank(),
                        )
                    }
                },
                onAddTask = { title -> viewModel.addTask(title, selectedDate) },
                onToggleTask = { task -> viewModel.setTaskDone(task.id, !task.done) },
                onDeleteTask = { task -> viewModel.deleteTask(task) },
                onEditTask = { task ->
                    closeDetail()
                    onEditTask(task.id)
                },
                modifier = Modifier
                    .fillMaxHeight(0.88f)
                    .navigationBarsPadding(),
            )
        },
    ) { innerPadding ->
        Column(
            // innerPadding already reserves the sheet peek height at the bottom.
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (!state.hasPermission) {
                PermissionBanner(
                    text = stringResource(R.string.permission_banner),
                    actionLabel = stringResource(R.string.open_settings),
                    onAction = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        )
                        context.startActivity(intent)
                    },
                )
            } else if (state.loaded && state.calendars.isEmpty()) {
                // Permission granted but the device has no calendar account.
                // Gated on `loaded` so it never flashes before the first load.
                PermissionBanner(
                    text = stringResource(R.string.no_calendars_found),
                    actionLabel = stringResource(R.string.open_settings),
                    onAction = {
                        context.startActivity(Intent(Settings.ACTION_SYNC_SETTINGS))
                    },
                )
            }
            WeekdayHeader(
                weekStart = weekStart,
                showWeekNumbers = showWeekNumbers,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = jumpFade.value
                        if (verticalScroll) translationY = jumpShift.value else translationX = jumpShift.value
                    },
            ) {
            if (verticalScroll) {
                VerticalMonthList(
                    listState = listState,
                    weekStart = weekStart,
                    state = state,
                    tasksByDay = state.tasksByDay,
                    selectedDate = selectedDate,
                    multiDayBars = multiDayBars,
                    showWeekNumbers = showWeekNumbers,
                    showRokuyo = showRokuyo,
                    showSolarTerms = showSolarTerms,
                    showLuckyDays = showLuckyDays,
                    weatherByDay = weatherByDay,
                    viewModel = viewModel,
                    onCreateEvent = onCreateEvent,
                    onCloseDetail = ::closeDetail,
                    dragState = dragState,
                    dropResolvers = dropResolvers,
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { monthsCoords = it }
                        .eventDragHost(dragState, onDragDrop),
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    key = { it },
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { monthsCoords = it }
                        .eventDragHost(dragState, onDragDrop),
                ) { page ->
                    val gridMonth = MonthPages.monthAt(page)
                    MonthGrid(
                        month = gridMonth,
                        weekStart = weekStart,
                        eventsByDay = state.eventsByDay,
                        tasksByDay = state.tasksByDay,
                        selectedDate = selectedDate,
                        onSelect = { date ->
                            viewModel.select(date)
                            closeDetail()
                        },
                        onCreateNew = { date ->
                            viewModel.select(date)
                            onCreateEvent(date)
                        },
                        multiDayBars = multiDayBars,
                        showWeekNumbers = showWeekNumbers,
                        showRokuyo = showRokuyo,
                        showSolarTerms = showSolarTerms,
                        showLuckyDays = showLuckyDays,
                        weatherByDay = weatherByDay,
                        dragState = dragState,
                        onRegisterDropResolver = { resolver ->
                            if (resolver != null) {
                                dropResolvers[gridMonth] = resolver
                            } else {
                                dropResolvers.remove(gridMonth)
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp),
                    )
                }
            }
            DragGhostLayer(dragState = dragState, modifier = Modifier.fillMaxSize())
            }
        }
    }

    // 年月ジャンプ: tapping the "7月 2026" header opens a month picker.
    if (showMonthJump) {
        MonthJumpDialog(
            initial = visibleMonth,
            onDismiss = { showMonthJump = false },
            onSelect = { target ->
                showMonthJump = false
                scope.launch { scrollToMonth(target) }
            },
        )
    }

    // 複製: let the user pick which day the copy lands on.
    pendingDuplicate?.let { source ->
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = source.startDate
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        KoyomiDatePickerDialog(
            state = pickerState,
            onDismiss = { pendingDuplicate = null },
            confirmLabel = stringResource(R.string.duplicate),
            onConfirm = {
                pickerState.selectedDateMillis?.let { millis ->
                    val target = Instant.ofEpochMilli(millis)
                        .atZone(ZoneOffset.UTC).toLocalDate()
                    viewModel.duplicateEventTo(
                        source,
                        ChronoUnit.DAYS.between(source.startDate, target),
                    )
                }
                pendingDuplicate = null
                closeDetail()
            },
        )
    }

    pendingDrop?.let { drop ->
        AlertDialog(
            onDismissRequest = { pendingDrop = null },
            title = { Text(stringResource(R.string.drop_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.drop_message,
                        drop.event.title.ifBlank { stringResource(R.string.untitled) },
                    ),
                )
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(
                        onClick = {
                            viewModel.moveEvent(drop.event, drop.days)
                            pendingDrop = null
                        },
                    ) { Text(stringResource(R.string.drop_move)) }
                    TextButton(
                        onClick = {
                            viewModel.duplicateEventTo(drop.event, drop.days)
                            pendingDrop = null
                        },
                    ) { Text(stringResource(R.string.drop_copy)) }
                    TextButton(onClick = { pendingDrop = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            },
        )
    }

    pendingDelete?.let { pending ->
        val event = pending.event
        val title = event.title.ifBlank { stringResource(R.string.untitled) }
        if (pending.isRecurring) {
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text(stringResource(R.string.delete_recurring_title)) },
                text = { Text(stringResource(R.string.delete_recurring_message, title)) },
                confirmButton = {
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton(
                            onClick = {
                                viewModel.deleteEventInstance(event.eventId, event.begin)
                                pendingDelete = null
                                closeDetail()
                            },
                        ) { Text(stringResource(R.string.delete_this_occurrence)) }
                        TextButton(
                            onClick = {
                                viewModel.deleteEvent(event.eventId)
                                pendingDelete = null
                                closeDetail()
                            },
                        ) {
                            Text(
                                stringResource(R.string.delete_all_occurrences),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        TextButton(onClick = { pendingDelete = null }) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                },
            )
        } else {
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text(stringResource(R.string.delete_confirm_title)) },
                text = { Text(stringResource(R.string.delete_confirm_message, title)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteEvent(event.eventId)
                            pendingDelete = null
                            closeDetail()
                        },
                    ) {
                        Text(
                            stringResource(R.string.delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
            )
        }
    }
}

private data class PendingDelete(val event: EventInstance, val isRecurring: Boolean)

private data class PendingDrop(val event: EventInstance, val days: Long)

/** The notice after a drag & drop move, with a second answer: "make it a copy". */
private class DropMovedVisuals(
    override val message: String,
    override val actionLabel: String,
    val copyLabel: String,
) : androidx.compose.material3.SnackbarVisuals {
    override val withDismissAction: Boolean = false
    override val duration: androidx.compose.material3.SnackbarDuration =
        androidx.compose.material3.SnackbarDuration.Long
    var choseCopy: Boolean = false
}

/** Seamless vertically scrolling months (settings option). */
@Composable
private fun VerticalMonthList(
    listState: LazyListState,
    weekStart: DayOfWeek,
    state: MonthUiState,
    tasksByDay: Map<LocalDate, List<com.souru.koyomi.data.task.Task>>,
    selectedDate: LocalDate,
    multiDayBars: Boolean,
    showWeekNumbers: Boolean,
    showRokuyo: Boolean,
    showSolarTerms: Boolean,
    showLuckyDays: Boolean,
    weatherByDay: Map<LocalDate, com.souru.koyomi.data.weather.DailyWeather>,
    viewModel: MonthViewModel,
    onCreateEvent: (LocalDate) -> Unit,
    onCloseDetail: () -> Unit,
    dragState: EventDragState,
    dropResolvers: MutableMap<YearMonth, (androidx.compose.ui.geometry.Offset) -> LocalDate?>,
    modifier: Modifier = Modifier,
) {
    LazyColumn(state = listState, modifier = modifier) {
        items(count = MonthPages.COUNT, key = { it }) { page ->
            val month = MonthPages.monthAt(page)
            MonthGrid(
                month = month,
                weekStart = weekStart,
                eventsByDay = state.eventsByDay,
                tasksByDay = tasksByDay,
                selectedDate = selectedDate,
                onSelect = { date ->
                    viewModel.select(date)
                    onCloseDetail()
                },
                onCreateNew = { date ->
                    viewModel.select(date)
                    onCreateEvent(date)
                },
                dragState = dragState,
                onRegisterDropResolver = { resolver ->
                    if (resolver != null) dropResolvers[month] = resolver else dropResolvers.remove(month)
                },
                multiDayBars = multiDayBars,
                showWeekNumbers = showWeekNumbers,
                showRokuyo = showRokuyo,
                showSolarTerms = showSolarTerms,
                showLuckyDays = showLuckyDays,
                weatherByDay = weatherByDay,
                // Same cell density as the pager: a fixed compact height made
                // the chips overflow their cells in continuous scroll mode.
                modifier = Modifier
                    .fillMaxWidth()
                    .fillParentMaxHeight()
                    .padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun MonthTopBar(
    month: YearMonth,
    useJapaneseEra: Boolean,
    onTodayClick: () -> Unit,
    onOpenTimeline: (mode: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenYear: () -> Unit,
    onMonthClick: () -> Unit,
) {
    var viewMenuOpen by remember { mutableStateOf(false) }
    // BottomSheetScaffold does not wrap its topBar slot in a themed Surface,
    // so without one the content color falls back to plain black.
    Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(64.dp)
                .padding(start = 20.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MonthTopBarContent(
                month = month,
                useJapaneseEra = useJapaneseEra,
                onTodayClick = onTodayClick,
                onOpenTimeline = onOpenTimeline,
                onOpenSettings = onOpenSettings,
                onOpenSearch = onOpenSearch,
                onOpenTasks = onOpenTasks,
                onOpenYear = onOpenYear,
                onMonthClick = onMonthClick,
                viewMenuOpen = viewMenuOpen,
                onViewMenuChange = { viewMenuOpen = it },
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.MonthTopBarContent(
    month: YearMonth,
    useJapaneseEra: Boolean,
    onTodayClick: () -> Unit,
    onOpenTimeline: (mode: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenYear: () -> Unit,
    onMonthClick: () -> Unit,
    viewMenuOpen: Boolean,
    onViewMenuChange: (Boolean) -> Unit,
) {
    // Typography-led header: the month is the hero, the year whispers.
    val locale = Locale.getDefault()
    val monthLabel = if (locale.language == "ja") {
        "${month.monthValue}月"
    } else {
        month.format(DateTimeFormatter.ofPattern("MMMM", locale))
    }
    Row(
        verticalAlignment = Alignment.Bottom,
        // Tapping the month opens the year/month jump picker.
        modifier = Modifier.clickable(onClick = onMonthClick),
    ) {
        Text(
            text = monthLabel,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = if (useJapaneseEra) {
                com.souru.koyomi.util.JapaneseEraFormat.yearLabel(month.year, month.monthValue)
            } else {
                month.year.toString()
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp, bottom = 5.dp),
        )
        Icon(
            imageVector = Icons.Filled.ArrowDropDown,
            contentDescription = stringResource(R.string.jump_to_month),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 2.dp),
        )
    }
    Spacer(modifier = Modifier.weight(1f))
    IconButton(onClick = onOpenSearch) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = stringResource(R.string.search),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    IconButton(onClick = onTodayClick) {
        // Says what it does: today's date, in a small page — not a generic glyph.
        val todayLabel = stringResource(R.string.back_to_today)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(24.dp)
                .border(
                    1.5.dp,
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
                )
                .semantics { contentDescription = todayLabel },
        ) {
            Text(
                text = LocalDate.now().dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    IconButton(onClick = { onViewMenuChange(true) }) {
        Icon(
            imageVector = Icons.Outlined.CalendarViewMonth,
            contentDescription = stringResource(R.string.switch_view),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        DropdownMenu(expanded = viewMenuOpen, onDismissRequest = { onViewMenuChange(false) }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.view_week)) },
                onClick = {
                    onViewMenuChange(false)
                    onOpenTimeline("week")
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.view_day)) },
                onClick = {
                    onViewMenuChange(false)
                    onOpenTimeline("day")
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.view_year)) },
                onClick = {
                    onViewMenuChange(false)
                    onOpenYear()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tasks_list)) },
                onClick = {
                    onViewMenuChange(false)
                    onOpenTasks()
                },
            )
        }
    }
    IconButton(onClick = onOpenSettings) {
        Icon(
            imageVector = Icons.Outlined.Settings,
            contentDescription = stringResource(R.string.settings),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MonthJumpDialog(
    initial: YearMonth,
    onDismiss: () -> Unit,
    onSelect: (YearMonth) -> Unit,
) {
    var year by remember { androidx.compose.runtime.mutableIntStateOf(initial.year) }
    val locale = Locale.getDefault()
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
        text = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { if (year > 1970) year-- },
                    ) {
                        Icon(
                            Icons.Filled.ChevronLeft,
                            contentDescription = stringResource(R.string.previous_period),
                        )
                    }
                    Text(
                        text = if (locale.language == "ja") "${year}年" else year.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { if (year < 2169) year++ },
                    ) {
                        Icon(
                            Icons.Filled.ChevronRight,
                            contentDescription = stringResource(R.string.next_period),
                        )
                    }
                }
                for (rowIndex in 0 until 4) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (columnIndex in 0 until 3) {
                            val target = YearMonth.of(year, rowIndex * 3 + columnIndex + 1)
                            val selected = target == initial
                            TextButton(
                                onClick = { onSelect(target) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = target.month.getDisplayName(
                                        java.time.format.TextStyle.SHORT,
                                        locale,
                                    ),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.tertiary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    fontWeight = if (selected) {
                                        androidx.compose.ui.text.font.FontWeight.Bold
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun PermissionBanner(
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}
