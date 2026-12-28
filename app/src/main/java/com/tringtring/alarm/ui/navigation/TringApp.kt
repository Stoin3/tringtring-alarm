package com.tringtring.alarm.ui.navigation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.sleep.SleepScreen
import com.tringtring.alarm.ui.editor.AlarmEditorScreen
import com.tringtring.alarm.ui.home.HomeScreen
import com.tringtring.alarm.ui.onboarding.OnboardingScreen
import com.tringtring.alarm.ui.settings.SettingsCategory
import com.tringtring.alarm.ui.settings.SettingsCategoryScreen
import com.tringtring.alarm.ui.settings.SettingsScreen

object Routes {
    const val HOME = "home"
    const val SLEEP = "sleep"
    const val SETTINGS = "settings"
    const val ALARM = "alarm/{id}"
    const val NEW_ID = "new"
    fun alarm(id: String) = "alarm/$id"
    val NEW_ALARM = alarm(NEW_ID)

    /** Een categoriepagina van de instellingen, optioneel met een instelling om naartoe te scrollen. */
    const val SETTINGS_CATEGORY = "settings/{category}?focus={focus}"
    fun settingsCategory(category: String, focus: String? = null): String =
        if (focus == null) "settings/$category" else "settings/$category?focus=${Uri.encode(focus)}"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Wekkers", Icons.Outlined.Alarm, Icons.Rounded.Alarm),
    Tab(Routes.SLEEP, "Slaap", Icons.Outlined.Bedtime, Icons.Rounded.Bedtime),
    Tab(Routes.SETTINGS, "Instellingen", Icons.Outlined.Settings, Icons.Rounded.Settings),
)

private const val UI_PREFS = "ui_prefs"
private const val KEY_NOTIF_ASKED = "notif_asked"

/** Wortel van de app: introductie bij eerste gebruik, daarna de navigatie met tabbladen. */
@Composable
fun TringAppRoot() {
    val context = LocalContext.current
    val settingsRepo = context.appContainer.settings
    val settings by settingsRepo.settings.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val messenger = remember { AppMessenger(snackbar, scope) }

    RequestNotificationsOnFirstLaunch()

    CompositionLocalProvider(LocalMessenger provides messenger) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Crossfade(targetState = settings.onboardingDone, label = "onboarding") { done ->
                if (done) {
                    MainNavigation()
                } else {
                    OnboardingScreen(onDone = { settingsRepo.update { it.copy(onboardingDone = true) } })
                }
            }
        }
    }
}

/** Android 13+: vraag bij de allereerste start om meldingen te mogen tonen. */
@Composable
private fun RequestNotificationsOnFirstLaunch() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted && !prefs.getBoolean(KEY_NOTIF_ASKED, false)) {
            prefs.edit().putBoolean(KEY_NOTIF_ASKED, true).apply()
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun MainNavigation() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val showBottomBar = destination == null || tabs.any { tab -> destination.hierarchy.any { it.route == tab.route } }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    tabs.forEach { tab ->
                        val selected = destination?.hierarchy?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { nav.navigateToTab(tab.route) },
                            icon = { Icon(if (selected) tab.selectedIcon else tab.icon, null) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding),
            enterTransition = { fadeIn(tween(220)) },
            exitTransition = { fadeOut(tween(180)) },
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenAlarm = { nav.navigate(Routes.alarm(it)) },
                    onNewAlarm = { nav.navigate(Routes.NEW_ALARM) },
                    onOpenOintment = { nav.navigate(Routes.settingsCategory(SettingsCategory.OINTMENT.id)) },
                    onOpenSettings = { nav.navigate(Routes.settingsCategory(SettingsCategory.PERMISSIONS.id)) },
                )
            }
            composable(Routes.SLEEP) {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    SleepScreen(Modifier.fillMaxSize())
                }
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(onOpenCategory = { category, focus -> nav.navigate(Routes.settingsCategory(category.id, focus)) })
            }
            composable(
                Routes.SETTINGS_CATEGORY,
                arguments = listOf(
                    navArgument("category") { type = NavType.StringType },
                    navArgument("focus") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
                enterTransition = { slideInHorizontally(tween(280)) { it / 5 } + fadeIn(tween(280)) },
                popExitTransition = { slideOutHorizontally(tween(220)) { it / 5 } + fadeOut(tween(220)) },
            ) { entry ->
                SettingsCategoryScreen(
                    categoryId = entry.arguments?.getString("category"),
                    focusKey = entry.arguments?.getString("focus"),
                    onBack = { nav.popBackStack() },
                    onOpenCategory = { category, focus -> nav.navigate(Routes.settingsCategory(category.id, focus)) },
                )
            }
            composable(
                Routes.ALARM,
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
                enterTransition = { slideInVertically(tween(300)) { it / 6 } + fadeIn(tween(300)) },
                popExitTransition = { slideOutVertically(tween(250)) { it / 6 } + fadeOut(tween(250)) },
            ) { entry ->
                val id = entry.arguments?.getString("id")
                AlarmEditorScreen(
                    alarmId = id?.takeIf { it != Routes.NEW_ID },
                    onClose = { nav.popBackStack() },
                )
            }
        }
    }
}

private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
