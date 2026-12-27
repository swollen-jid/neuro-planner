package com.neuroplanner

import android.app.Application
import com.neuroplanner.backup.BackupManager
import com.neuroplanner.data.AppDatabase
import com.neuroplanner.data.AttachmentStorage
import com.neuroplanner.data.PlannerRepository
import com.neuroplanner.focus.PomodoroController
import com.neuroplanner.reminders.ReminderScheduler
import com.neuroplanner.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class NeuroPlannerApp : Application() {
    lateinit var repository: PlannerRepository
        private set
    lateinit var backupManager: BackupManager
        private set
    lateinit var scheduler: ReminderScheduler
        private set
    lateinit var pomodoro: PomodoroController
        private set

    /** Lives as long as the process; for short background work such as playing an alert. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.create(this)
        val storage = AttachmentStorage(this)
        scheduler = ReminderScheduler(this)
        repository = PlannerRepository(db, storage, scheduler)
        backupManager = BackupManager(this, db, storage, scheduler)
        ReminderScheduler.createChannel(this)
        PomodoroController.createChannels(this)
        pomodoro = PomodoroController(this)
        pomodoro.restore()
        // Keep home-screen widgets in sync with any task change made in the app.
        appScope.launch { WidgetUpdater.publishPreviews(this@NeuroPlannerApp) }
        appScope.launch {
            repository.tasks.drop(1).debounce(500).collect { WidgetUpdater.updateAll(this@NeuroPlannerApp) }
        }
    }
}
