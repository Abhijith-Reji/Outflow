package io.github.abhijithreji.outflow.data.reminder

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun scheduleDailyChecks() {
        val request = PeriodicWorkRequestBuilder<DueReminderWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_DAILY_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun refreshNow() {
        val request = OneTimeWorkRequestBuilder<DueReminderWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_REFRESH_WORK,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun cancelAll() {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(UNIQUE_DAILY_WORK)
        wm.cancelUniqueWork(UNIQUE_REFRESH_WORK)
        NotificationManagerCompat.from(context).cancelAll()
    }

    fun cancelForPayment(paymentId: Long) {
        val nm = NotificationManagerCompat.from(context)
        ReminderStage.entries.forEach { stage ->
            nm.cancel(ReminderEvaluator.stableNotificationId(paymentId, stage))
        }
    }

    companion object {
        private const val UNIQUE_DAILY_WORK = "outflow_daily_due_reminders"
        private const val UNIQUE_REFRESH_WORK = "outflow_refresh_due_reminders"
    }
}
