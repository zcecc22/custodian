package xyz.frentzel.custodian.services

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
import android.os.IBinder
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.utils.AppUtil.randomRequestCode
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel


typealias NotificationService = NotificationServiceParam<Unit>

abstract class NotificationServiceParam<T> : Service() {

    protected var notificationManager: NotificationManagerCompat? = null
    private var colorNotificationAccent: Int = 0

    protected var mTimerJob: Job? = null

    protected abstract val notificationId: Int

    override fun onBind(intent: Intent): IBinder? {
        return null
    }

    open fun retrieveChannelId(): String {
        return CHANNEL_ID
    }

    open fun retrieveChannelName(): String {
        return CHANNEL_NAME
    }

    override fun onCreate() {
        super.onCreate()

        notificationManager = NotificationManagerCompat.from(this)

        // Create notification channel for Oreo+
        if (notificationManager?.getNotificationChannel(retrieveChannelId()) == null) {
            val channel = NotificationChannel(retrieveChannelId(),
                    retrieveChannelName(),
                    NotificationManager.IMPORTANCE_DEFAULT).apply {
                enableVibration(false)
                setSound(null, null)
            }
            notificationManager?.createNotificationChannel(channel)
        }

        colorNotificationAccent = getColor(R.color.selenized_cyan)
    }

    protected fun buildNewNotification(): NotificationCompat.Builder {
        return NotificationCompat.Builder(this, retrieveChannelId())
                .setColor(colorNotificationAccent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
    }

    protected fun startForegroundCompat(notificationId: Int,
                                        builder: NotificationCompat.Builder,
                                        type: NotificationServiceType
    ) {
        val foregroundType = when (type) {
            NotificationServiceType.DATABASE_TASK -> FOREGROUND_SERVICE_TYPE_DATA_SYNC
            NotificationServiceType.ATTACHMENT -> FOREGROUND_SERVICE_TYPE_DATA_SYNC
        }
        startForeground(notificationId, builder.build(), foregroundType)
    }

    protected open fun stopService() {
        // Stop the service in all cases
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        super.onTimeout(startId, fgsType)
        Log.e(javaClass::class.simpleName, "The service took too long to execute")
        cancelNotification()
        stopSelf()
    }

    protected open fun buildActivityPendingIntent(
        intent: Intent
    ): PendingIntent {
        return PendingIntent.getActivity(
            this,
            randomRequestCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    protected fun cancelNotification() {
        mTimerJob?.cancel()
        mTimerJob = null
        notificationManager?.cancel(notificationId)
    }

    override fun onDestroy() {
        cancelNotification()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "xyz.frentzel.custodian.notification.channel"
        private const val CHANNEL_NAME = "Custodian notification"

        fun checkNotificationsPermission(
            context: Context,
            showError: Boolean = true,
            action: () -> Unit
        ) {
            if (ContextCompat.checkSelfPermission(context,
                    Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
                action.invoke()
            } else {
                if (showError) {
                    Toast.makeText(
                        context,
                        R.string.warning_permission,
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }
}