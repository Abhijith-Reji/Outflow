package io.github.abhijithreji.outflow.data.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import io.github.abhijithreji.outflow.MainActivity
import io.github.abhijithreji.outflow.R
import io.github.abhijithreji.outflow.core.time.DateProvider
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.data.local.DatabaseOpenState
import io.github.abhijithreji.outflow.data.local.OutflowDatabaseHolder
import io.github.abhijithreji.outflow.data.local.ReminderStateStore
import io.github.abhijithreji.outflow.data.local.toDomain
import io.github.abhijithreji.outflow.domain.repository.CommitmentRepository
import kotlinx.coroutines.flow.first

@HiltWorker
class DueReminderWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val databaseHolder: OutflowDatabaseHolder,
    private val commitmentRepository: CommitmentRepository,
    private val reminderStateStore: ReminderStateStore,
    private val dateProvider: DateProvider,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!hasNotificationPermission(context)) return Result.success()
        val openState = databaseHolder.open()
        if (openState !is DatabaseOpenState.Ready) return Result.success()

        val db = openState.database
        val settings = db.portableSettingsDao().get()?.toDomain() ?: return Result.success()
        if (!settings.remindersEnabled) {
            NotificationManagerCompat.from(context).cancelAll()
            return Result.success()
        }

        ensureChannel(context)
        val today = dateProvider.today()
        commitmentRepository.materializeThrough(MonthKey.fromDate(today), today)

        val templates = commitmentRepository.observeTemplates().first()
        val payments = commitmentRepository.observeAllPayments().first()
        val delivered = reminderStateStore.deliveredKeys()

        val candidates = ReminderEvaluator.evaluate(
            templates = templates,
            payments = payments,
            today = today,
            leadDays = settings.reminderLeadDays,
            deliveredKeys = delivered,
        )

        val nm = NotificationManagerCompat.from(context)
        for (candidate in candidates) {
            // Re-check permission right before posting (PRD §5).
            if (!hasNotificationPermission(context)) break

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                // Pass only opaque template ID — no amounts, titles, or personal data.
                putExtra(EXTRA_TEMPLATE_ID, candidate.templateId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                candidate.notificationId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            // Generic lock-screen notification (PRD §5 & §7).
            val publicNotification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Outflow reminder")
                .setContentText("You have an upcoming payment due.")
                .setAutoCancel(true)
                .build()

            val body = if (candidate.stage == ReminderStage.DUE_DAY) {
                "An obligation is due today. Open Outflow to review."
            } else {
                "An obligation is coming up soon. Open Outflow to review."
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Outflow reminder")
                .setContentText(body)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicNotification)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

            try {
                nm.notify(candidate.notificationId, notification)
                reminderStateStore.markDelivered(candidate.dedupKey)
            } catch (_: SecurityException) {
                break
            }
        }
        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "outflow_due_reminders"
        const val EXTRA_TEMPLATE_ID = "outflow_reminder_template_id"

        fun ensureChannel(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Due reminders",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Generic local reminders for upcoming commitment dues."
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
                }
                manager.createNotificationChannel(channel)
            }
        }

        fun hasNotificationPermission(context: Context): Boolean {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun isChannelBlocked(context: Context): Boolean {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
            val channel = manager.getNotificationChannel(CHANNEL_ID) ?: return false
            return channel.importance == NotificationManager.IMPORTANCE_NONE
        }
    }
}
