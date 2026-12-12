package com.tareas.diarias

import android.Manifest
import android.os.Build
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.tareas.diarias.ui.lists.ListDetailScreen
import com.tareas.diarias.ui.lists.ListsScreen
import com.tareas.diarias.ui.tasks.TaskEditScreen
import com.tareas.diarias.ui.tasks.TasksScreen
import com.tareas.diarias.ui.team.JoinScreen
import com.tareas.diarias.ui.team.MemberScreen
import com.tareas.diarias.ui.team.ShareScreen
import com.tareas.diarias.ui.team.SyncSetupScreen
import com.tareas.diarias.ui.team.TeamScreen
import com.tareas.diarias.ui.theme.TareasTheme
import com.tareas.diarias.ui.today.TodayScreen
import com.tareas.diarias.ui.update.UpdateScreen
import com.tareas.diarias.update.UpdateManager

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("today", "Hoy", Icons.Default.Today),
    Tab("tasks", "Tareas", Icons.AutoMirrored.Filled.FormatListBulleted),
    Tab("lists", "Listas", Icons.Default.Checklist),
    Tab("team", "Equipo", Icons.Default.Groups),
)

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_OPEN = "abrir"
        const val OPEN_NEW_TASK = "nueva_tarea"
    }

    /** Pedido de abrir una pantalla (desde el widget). */
    private val openRequest = mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRequest.value = intent.getStringExtra(EXTRA_OPEN)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openRequest.value = intent?.getStringExtra(EXTRA_OPEN)
        enableEdgeToEdge()
        setContent {
            TareasTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    NotificationPermission()
                    LaunchedEffect(Unit) { UpdateManager.autoCheck() }
                    AppNav(openRequest.value) { openRequest.value = null }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Al volver a la app, reconectar si hace falta y reprogramar avisos.
        val c = container
        if (c.sync.status.value is com.tareas.diarias.sync.SyncStatus.Error) c.sync.restart()
        c.scheduleReminders()
    }
}

@Composable
private fun NotificationPermission() {
    if (Build.VERSION.SDK_INT < 33) return
    val c = com.tareas.diarias.ui.rememberContainer()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        c.scheduleReminders()
    }
    LaunchedEffect(Unit) {
        if (!c.prefs.askedNotifications) {
            c.prefs.askedNotifications = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private fun NavHostController.goTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun AppNav(openRequest: String?, onOpenHandled: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = TABS.any { it.route == route }

    fun editTask(id: String?, assignee: String? = null) {
        nav.navigate("task?id=${id ?: ""}&assignee=${assignee ?: ""}")
    }

    LaunchedEffect(openRequest) {
        if (openRequest == MainActivity.OPEN_NEW_TASK) editTask(null)
        if (openRequest != null) onOpenHandled()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    TABS.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = { nav.goTab(tab.route) },
                            icon = { Icon(tab.icon, null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(
            Modifier
                .padding(bottom = padding.calculateBottomPadding())
                .consumeWindowInsets(padding),
        ) {
            NavHost(navController = nav, startDestination = "today") {
                composable("today") {
                    TodayScreen(
                        onEditTask = { editTask(it) },
                        onMyProgress = { nav.navigate("member/me") },
                        onUpdates = { nav.navigate("updates") },
                    )
                }
                composable("tasks") {
                    TasksScreen(onEditTask = { editTask(it) })
                }
                composable("lists") {
                    ListsScreen(onOpenList = { nav.navigate("list/$it") })
                }
                composable(
                    route = "list/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType }),
                ) { e ->
                    ListDetailScreen(listId = e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() })
                }
                composable("team") {
                    TeamScreen(
                        onOpenMember = { nav.navigate("member/$it") },
                        onShare = { nav.navigate("share") },
                        onJoin = { nav.navigate("join") },
                        onSyncSetup = { nav.navigate("sync") },
                    )
                }
                composable(
                    route = "task?id={id}&assignee={assignee}",
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType; defaultValue = "" },
                        navArgument("assignee") { type = NavType.StringType; defaultValue = "" },
                    ),
                ) { e ->
                    val id = e.arguments?.getString("id").orEmpty().ifBlank { null }
                    val assignee = e.arguments?.getString("assignee").orEmpty().ifBlank { null }
                    TaskEditScreen(id, assignee, onDone = { nav.popBackStack() })
                }
                composable(
                    route = "member/{key}",
                    arguments = listOf(navArgument("key") { type = NavType.StringType }),
                ) { e ->
                    MemberScreen(
                        memberKey = e.arguments?.getString("key") ?: "me",
                        onBack = { nav.popBackStack() },
                        onEditTask = { editTask(it) },
                        onAssignTask = { editTask(null, it) },
                    )
                }
                composable("share") { ShareScreen(onBack = { nav.popBackStack() }) }
                composable("join") {
                    JoinScreen(onBack = { nav.popBackStack() }, onJoined = { nav.popBackStack() })
                }
                composable("sync") { SyncSetupScreen(onBack = { nav.popBackStack() }) }
                composable("updates") { UpdateScreen(onBack = { nav.popBackStack() }) }
            }
        }
    }
}
