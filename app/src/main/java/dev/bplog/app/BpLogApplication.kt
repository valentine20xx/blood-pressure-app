package dev.bplog.app

import android.app.Application
import dev.bplog.app.reminders.ReminderNotifications

class BpLogApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderNotifications.createChannel(this)
        container.sweepOrphanPhotos()
        container.cleanBackupLeftovers()
        container.cleanReportLeftovers()
    }
}
