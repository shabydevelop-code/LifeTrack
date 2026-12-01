package com.shabydevelop.eattrack

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.platform.LocalAccessibilityManager

internal val LocalChartFeedback = staticCompositionLocalOf<(String, Color) -> Unit> { { _, _ -> } }

@Composable
fun NavigationShell(model: CounterViewModel, route: String, drawer: DrawerState, version: String, clock: AppClock, successFeedback: () -> Unit, animationsEnabled: () -> Boolean, navigate: (String) -> Unit, destination: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val accessibilityManager = LocalAccessibilityManager.current
    val successDuration = accessibilityManager?.calculateRecommendedTimeoutMillis(
        originalTimeoutMillis = 1200L, containsIcons = false, containsText = true, containsControls = false
    ) ?: 1200L
    val feedbackHost = remember { SnackbarHostState() }
    var chartFeedbackJob by remember(route) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val chartFeedbackHost = remember(route) { SnackbarHostState() }
    var chartFeedbackColor by remember(route) { mutableStateOf(UiColors.primary) }
    DisposableEffect(route) { onDispose { chartFeedbackJob?.cancel() } }
    var feedbackColor by remember { mutableStateOf(UiColors.primary) }
    var handledSequence by androidx.compose.runtime.saveable.rememberSaveable { mutableLongStateOf(model.successSequence) }
    LaunchedEffect(model.successSequence, route) {
        if (model.successSequence > handledSequence) {
            handledSequence = model.successSequence
            feedbackHost.currentSnackbarData?.dismiss()
            feedbackColor = metricFeedbackColor(model.feedbackType)
            successFeedback()
            val undoId = model.feedbackUndoId
            val externalUndo = model.externalUndo
            val canUndo = undoId != null || externalUndo != null
            val duration = if (!canUndo) successDuration else accessibilityManager?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = 5000L, containsIcons = false, containsText = true, containsControls = true
            ) ?: 5000L
            val result = withTimeoutOrNull(duration) {
                feedbackHost.showSnackbar(model.feedback, actionLabel = if (canUndo) "ביטול" else null, duration = SnackbarDuration.Indefinite)
            }
            if (result == SnackbarResult.ActionPerformed) {
                if (undoId != null) model.undoFeedback(undoId) else externalUndo?.invoke()
            }
        }
    }
    var handledFailure by androidx.compose.runtime.saveable.rememberSaveable { mutableLongStateOf(model.failureSequence) }
    val errorColor = MaterialTheme.colorScheme.error
    LaunchedEffect(model.failureSequence) {
        if (model.failureSequence > handledFailure) {
            handledFailure = model.failureSequence
            feedbackHost.currentSnackbarData?.dismiss()
            feedbackColor = errorColor
            feedbackHost.showSnackbar("לא ניתן להשלים את הפעולה. בדוק את מצב הדיווח.", duration = SnackbarDuration.Long)
        }
    }
    LaunchedEffect(route) {
        while (true) {
            model.reload()
            val now = clock.nowMillis()
            delay(60000L - now % 60000L)
        }
    }
    model.pendingReasonId?.let { id -> key(id) { ReasonDialog(model) } }
    ModalNavigationDrawer(
        modifier = Modifier.fillMaxSize().background(UiColors.appHeader)
            .windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.statusBars).union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(drawerShape = RectangleShape, windowInsets = WindowInsets(0, 0, 0, 0)) {
                Column(Modifier.weight(1f).visibleVerticalScroll(rememberScrollState())) {
                Text("LifeTrack", Modifier.padding(20.dp).semantics { heading() }, style = UiTypography.screenTitle)
                menuDestinations.forEach { item ->
                    AppMenuItem(item, route == item.route) {
                        navigate(item.route)
                        scope.launch { drawer.close() }
                    }
                }
                }

                HorizontalDivider()
                Text("גרסה $version", Modifier.align(Alignment.CenterHorizontally).padding(UiSpacing.screen), style = UiTypography.tableCell)
            }
        }
    ) {
        Box(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                AppHeader(
                    title = "LifeTrack",
                    onMenu = { scope.launch { drawer.open() } }
                )
                val screen = menuDestinations.firstOrNull { it.route == route && it.route != "home" }
                screen?.let { ScreenSubtitle(it) }
                val loadingState = remember(route) { ScreenLoadingState() }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    CompositionLocalProvider(LocalScreenLoading provides loadingState, LocalChartFeedback provides { message, color ->
                        chartFeedbackJob?.cancel()
                        chartFeedbackColor = color
                        chartFeedbackJob = scope.launch {
                            withTimeoutOrNull(2000L) {
                                chartFeedbackHost.showSnackbar(message, duration = SnackbarDuration.Indefinite)
                            }
                        }
                    }) { destination() }
                    loadingState.messages.values.firstOrNull()?.let { message ->
                        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = UiSpacing.screen)) {
                            AppLoadingIndicator(message)
                        }
                    }
                }
            }
        }
        ConfettiEffect(model.celebrationSequence, when (model.celebrationType) { EventType.HEALTHY -> ConfettiStyle.Healthy; EventType.AEROBIC -> ConfettiStyle.Aerobic; EventType.WATER -> ConfettiStyle.Water; else -> ConfettiStyle.Avoided }, Modifier.matchParentSize()) { animationsEnabled() }
        AppFeedbackHost(chartFeedbackHost, chartFeedbackColor, Modifier.align(Alignment.BottomCenter).padding(UiSpacing.screen).widthIn(max = 320.dp))
        AppFeedbackHost(feedbackHost, feedbackColor, Modifier.align(Alignment.BottomCenter).padding(UiSpacing.screen))
        }
    }
}

private data class MenuDestination(val route: String, val label: String, val icon: HabitSymbol)

private val menuDestinations = listOf(
                    MenuDestination("home", "דף הבית", HabitSymbol.HOME),
                    MenuDestination("insights", "דוחות ותובנות", HabitSymbol.INSIGHTS),
                    MenuDestination("history", "היסטוריית דיווחים", HabitSymbol.HISTORY),
                    MenuDestination("settings", "הגדרות", HabitSymbol.SETTINGS),
                    MenuDestination("about", "אודות", HabitSymbol.INFO)
                )

@Composable
private fun ScreenSubtitle(item: MenuDestination) {
    Row(
        Modifier.fillMaxWidth().background(UiColors.screenTitleBackground)
            .padding(horizontal = UiSpacing.screen, vertical = UiSpacing.normal),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UiSpacing.small)
    ) {
        HabitIcon(item.icon, UiColors.primary, 20.dp)
        Text(item.label, Modifier.weight(1f).semantics { heading() }, color = UiColors.primary, style = UiTypography.screenTitle)
    }
}

@Composable
private fun AppMenuItem(item: MenuDestination, selected: Boolean, onClick: () -> Unit) {
    NavigationDrawerItem(
        label = { Text(item.label, style = UiTypography.body) },
        icon = { HabitIcon(item.icon, LocalContentColor.current, 24.dp) },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.padding(horizontal = UiSpacing.medium)
    )
}
