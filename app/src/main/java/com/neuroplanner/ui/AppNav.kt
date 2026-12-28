package com.neuroplanner.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.ui.platform.LocalContext
import com.neuroplanner.NeuroPlannerApp
import com.neuroplanner.ui.focus.FocusScreen
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.neuroplanner.data.Note
import com.neuroplanner.ui.calendar.CalendarScreen
import com.neuroplanner.ui.notes.NotesScreen
import com.neuroplanner.ui.notes.newNote
import com.neuroplanner.ui.settings.SettingsScreen
import com.neuroplanner.ui.tasks.SubtaskEditScreen
import com.neuroplanner.ui.tasks.TaskDetailScreen
import com.neuroplanner.ui.tasks.TaskEditScreen
import com.neuroplanner.ui.tasks.TaskListScreen
import java.time.LocalDate

private enum class Tab(val label: String, val icon: ImageVector) {
    Tasks("Tasks", Icons.Default.Checklist),
    Calendar("Calendar", Icons.Default.CalendarMonth),
    Notes("Notes", Icons.AutoMirrored.Filled.StickyNote2),
    Focus("Focus", Icons.Default.Timer),
}

/** Navigation requested from outside the UI: notifications and home-screen widgets. */
sealed interface NavRequest {
    data class OpenTask(val id: Long) : NavRequest
    data class OpenDate(val epochDay: Long) : NavRequest
    data object OpenTaskList : NavRequest
    data object NewTask : NavRequest
    data object OpenFocus : NavRequest
    data class OpenSubtask(val taskId: Long, val subtaskId: Long) : NavRequest
}

private data class HomeRequest(val tab: Tab, val epochDay: Long? = null)

@Composable
fun AppNav(vm: PlannerViewModel, navRequest: NavRequest?, onNavRequestHandled: () -> Unit) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    var homeRequest by remember { mutableStateOf<HomeRequest?>(null) }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(navRequest) {
        when (val r = navRequest ?: return@LaunchedEffect) {
            is NavRequest.OpenTask -> {
                nav.popBackStack("home", inclusive = false)
                nav.navigate("task/${r.id}") { launchSingleTop = true }
            }
            is NavRequest.OpenDate -> {
                nav.popBackStack("home", inclusive = false)
                homeRequest = HomeRequest(Tab.Calendar, r.epochDay)
            }
            NavRequest.OpenTaskList -> {
                nav.popBackStack("home", inclusive = false)
                homeRequest = HomeRequest(Tab.Tasks)
            }
            is NavRequest.OpenSubtask -> {
                nav.popBackStack("home", inclusive = false)
                nav.navigate("task/${r.taskId}")
                nav.navigate("subtask/${r.taskId}/${r.subtaskId}")
            }
            NavRequest.OpenFocus -> {
                nav.popBackStack("home", inclusive = false)
                homeRequest = HomeRequest(Tab.Focus)
            }
            NavRequest.NewTask -> {
                nav.popBackStack("home", inclusive = false)
                nav.navigate("edit/0")
            }
        }
        onNavRequestHandled()
    }

    Box(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = "home") {
            composable("home") {
                HomeScreen(
                    vm,
                    request = homeRequest,
                    onRequestHandled = { homeRequest = null },
                    onOpenTask = { nav.navigate("task/$it") },
                    onOpenSubtask = { t, sub -> nav.navigate("subtask/$t/$sub") },
                    onNewTask = { date -> nav.navigate("edit/0" + (date?.let { "?date=${it.toEpochDay()}" } ?: "")) },
                    onSettings = { nav.navigate("settings") },
                )
            }
            composable("task/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.arguments!!.getLong("id")
                TaskDetailScreen(
                    vm, id,
                    onBack = { nav.popBackStack() },
                    onEdit = { nav.navigate("edit/$id") },
                    onOpenSubtask = { subId -> nav.navigate("subtask/$id/$subId") },
                )
            }
            composable(
                "subtask/{taskId}/{subtaskId}",
                arguments = listOf(
                    navArgument("taskId") { type = NavType.LongType },
                    navArgument("subtaskId") { type = NavType.LongType },
                ),
            ) { entry ->
                SubtaskEditScreen(
                    vm,
                    taskId = entry.arguments!!.getLong("taskId"),
                    subtaskId = entry.arguments!!.getLong("subtaskId"),
                    onBack = { nav.popBackStack() },
                )
            }
            composable(
                "edit/{id}?date={date}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("date") { type = NavType.LongType; defaultValue = Long.MIN_VALUE },
                ),
            ) { entry ->
                val id = entry.arguments!!.getLong("id")
                val date = entry.arguments!!.getLong("date").takeIf { it != Long.MIN_VALUE }?.let(LocalDate::ofEpochDay)
                TaskEditScreen(
                    vm, id, date,
                    onBack = { nav.popBackStack() },
                    onSaved = { savedId, isNew ->
                        nav.popBackStack()
                        // After creating a task go to its detail page so subtasks/attachments can be added.
                        if (isNew) nav.navigate("task/$savedId")
                    },
                )
            }
            composable("settings") { SettingsScreen(vm, onBack = { nav.popBackStack() }) }
        }
        SnackbarHost(snackbar, Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(bottom = 88.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    vm: PlannerViewModel,
    request: HomeRequest?,
    onRequestHandled: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onOpenSubtask: (taskId: Long, subtaskId: Long) -> Unit,
    onNewTask: (LocalDate?) -> Unit,
    onSettings: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.Tasks) }
    var selectedDay by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    var editingNote by remember { mutableStateOf<Note?>(null) }

    LaunchedEffect(request) {
        request ?: return@LaunchedEffect
        tab = request.tab
        request.epochDay?.let { selectedDay = it }
        onRequestHandled()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (tab == Tab.Tasks) "Neuro Planner" else tab.label) },
                actions = { IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Settings") } },
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon, null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        floatingActionButton = {
            if (tab != Tab.Focus) {
                FloatingActionButton(onClick = {
                    when (tab) {
                        Tab.Tasks -> onNewTask(null)
                        Tab.Calendar -> onNewTask(LocalDate.ofEpochDay(selectedDay))
                        Tab.Notes -> editingNote = newNote()
                        Tab.Focus -> Unit
                    }
                }) { Icon(Icons.Default.Add, if (tab == Tab.Notes) "New note" else "New task") }
            }
        },
    ) { padding ->
        val m = Modifier.padding(padding)
        when (tab) {
            Tab.Tasks -> TaskListScreen(vm, onOpenTask, m)
            Tab.Calendar -> CalendarScreen(
                vm, LocalDate.ofEpochDay(selectedDay), onSelect = { selectedDay = it.toEpochDay() }, onOpenTask,
                onOpenSubtask, m,
            )
            Tab.Notes -> NotesScreen(vm, editingNote, onEdit = { editingNote = it }, m)
            Tab.Focus -> FocusScreen((LocalContext.current.applicationContext as NeuroPlannerApp).pomodoro, m)
        }
    }
}
