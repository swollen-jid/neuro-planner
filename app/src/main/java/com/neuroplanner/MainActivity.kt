package com.neuroplanner

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.neuroplanner.ui.AppNav
import com.neuroplanner.ui.NavRequest
import com.neuroplanner.ui.PlannerViewModel
import com.neuroplanner.ui.theme.NeuroPlannerTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val navRequest = mutableStateOf<NavRequest?>(null)

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as NeuroPlannerApp
        if (savedInstanceState == null) handleIntent(intent)

        // Re-register alarms in case they were lost (e.g. app force-stopped).
        lifecycleScope.launch { app.repository.rescheduleAllReminders() }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            NeuroPlannerTheme {
                val vm: PlannerViewModel = viewModel(factory = viewModelFactory { initializer { PlannerViewModel(app) } })
                AppNav(vm, navRequest.value, onNavRequestHandled = { navRequest.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val taskId = intent.getLongExtra(EXTRA_OPEN_TASK, -1L)
        navRequest.value = when {
            taskId > 0 && intent.hasExtra(EXTRA_OPEN_SUBTASK) ->
                NavRequest.OpenSubtask(taskId, intent.getLongExtra(EXTRA_OPEN_SUBTASK, 0))
            taskId > 0 -> NavRequest.OpenTask(taskId)
            intent.hasExtra(EXTRA_OPEN_DATE) -> NavRequest.OpenDate(intent.getLongExtra(EXTRA_OPEN_DATE, 0))
            intent.getBooleanExtra(EXTRA_NEW_TASK, false) -> NavRequest.NewTask
            intent.getBooleanExtra(EXTRA_OPEN_TASK_LIST, false) -> NavRequest.OpenTaskList
            intent.getBooleanExtra(EXTRA_OPEN_FOCUS, false) -> NavRequest.OpenFocus
            else -> navRequest.value
        }
    }

    companion object {
        const val EXTRA_OPEN_TASK = "openTaskId"
        const val EXTRA_OPEN_DATE = "openDate"
        const val EXTRA_OPEN_TASK_LIST = "openTaskList"
        const val EXTRA_NEW_TASK = "newTask"
        const val EXTRA_OPEN_FOCUS = "openFocus"
        const val EXTRA_OPEN_SUBTASK = "openSubtaskId"
    }
}
