package dev.bplog.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.bplog.app.reminders.ReminderNotifications
import dev.bplog.app.ui.navigation.BpLogNavHost
import dev.bplog.app.ui.theme.BpLogTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    /** Set when a reminder notification was tapped; cleared once the form is open. */
    private val openAddReading = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Only a fresh launch; after recreation the request has already been handled.
        if (savedInstanceState == null) handleOpenRequest(intent)
        setContent {
            val open by openAddReading.collectAsStateWithLifecycle()
            BpLogTheme {
                BpLogNavHost(
                    openAddReading = open,
                    onOpenAddReadingHandled = { openAddReading.value = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Handled right away and never read again, so the activity keeps its original intent.
        handleOpenRequest(intent)
    }

    private fun handleOpenRequest(intent: Intent?) {
        if (intent?.getStringExtra(ReminderNotifications.EXTRA_OPEN) == ReminderNotifications.OPEN_ADD_READING) {
            intent.removeExtra(ReminderNotifications.EXTRA_OPEN)
            openAddReading.value = true
        }
    }
}
