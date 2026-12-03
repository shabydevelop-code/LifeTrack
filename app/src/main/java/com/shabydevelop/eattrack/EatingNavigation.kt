package com.shabydevelop.eattrack

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.*
import androidx.navigation.NavGraph.Companion.findStartDestination
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun EatingNavigation(model: CounterViewModel, appearance: AppearanceMode, changeAppearance: (AppearanceMode) -> Unit) {
    var insightPeriod by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(ReportPeriod.WEEKLY.days) }
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "home"
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" }
    val view = androidx.compose.ui.platform.LocalView.current
    OnPlatformResume(context as androidx.activity.ComponentActivity) { model.reload() }
    NavigationShell(model, route, drawer, version, PlatformClock, { PlatformFeedback.success(view) },
        { PlatformFeedback.animationsEnabled(context) }, { target ->
            nav.navigate(target) {
                popUpTo(nav.graph.findStartDestination().id)
                launchSingleTop = true
            }
        }) {
                NavHost(navController = nav, startDestination = "home", modifier = Modifier.fillMaxSize()) {
                    composable("home") {
                        var showWeightDialog by remember { mutableStateOf(false) }
                        CounterScreen(model.report, model.error, model::increment, model::addActivity, model::addWater, model.busy, model::addFood, banner = { HomeBanner(it) }) { showWeightDialog = true }
                        if (showWeightDialog) AndroidWeightDialog(model, null) { showWeightDialog = false }
                    }
                    composable("insights") { val (unlocked, toggle) = WeightAccess(); InsightsScreen(model, PlatformDateTime::startOfDays, { timestamp -> java.util.Calendar.getInstance().apply { timeInMillis = timestamp }.get(java.util.Calendar.HOUR_OF_DAY) }, insightPeriod, { insightPeriod = it }, unlocked, toggle) { onInsightFound -> AndroidWeightInsightsScreen(insightPeriod, onInsightFound) } }
                    composable("history") {
                        val (unlocked, toggle) = WeightAccess()
                        val (load, _) = WeightOperations(model)
                        HistoryScreen(model, PlatformDateTime::date, PlatformDateTime::time, unlocked, toggle, load, ::editableWeightKg,
                            { entry, dismiss -> AndroidWeightDialog(model, entry, dismiss) }) { event, dismiss -> EditEventDialog(event, model, PlatformClock, { timestamp, enabled, change -> DateTimeFields(timestamp, enabled, change) }, dismiss) } }
                    composable("about") { AboutScreen(version) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(R.drawable.lifetrack_logo),
                            contentDescription = null,
                            modifier = Modifier.size(UiSpacing.aboutLogo)
                        )
                    } }
                    composable("settings") {
                        val authenticator = remember(context) { AuthenticationManager(context as androidx.fragment.app.FragmentActivity) }
                        BackupActions(model, authenticator) { create, restore, busy ->
                            SettingsScreen(model, appearance, changeAppearance, authenticator, create, restore, busy)
                        }
                    }
                }
                // Register after NavHost so the open drawer takes precedence over navigation.
                BackHandler(drawer.currentValue == DrawerValue.Open || drawer.targetValue == DrawerValue.Open) {
                    scope.launch { drawer.close() }
                }
    }
}
