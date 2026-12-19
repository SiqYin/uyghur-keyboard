package com.siqyin.uyghurkeyboard.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.siqyin.uyghurkeyboard.R

/**
 * Posts and cancels system notifications for available Anar Keyboard updates.
 */
object UpdateNotifier {

    private const val CHANNEL_ID = "app-update"
    private const val NOTIFY_ID = 0x2001

    fun show(context: Context, latestVersion: String, pageUrl: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        createChannel(context, nm)

        val title = context.getString(R.string.update_dialog_title)
        val message = context.getString(R.string.update_notification_message, latestVersion)
        val actionText = context.getString(R.string.update_action_now)

        val pageIntent = Intent(Intent.ACTION_VIEW, Uri.parse(pageUrl))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            pageIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val actionIntent = PendingIntent.getActivity(
            context,
            1,
            pageIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_baseline_sync_24)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(contentIntent)
            .addAction(0, actionText, actionIntent)
            .setAutoCancel(true)
            .build()

        nm.notify(NOTIFY_ID, notification)
    }

    fun cancel(context: Context) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFY_ID)
        }
    }

    private fun createChannel(context: Context, nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.update_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.update_channel_desc)
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun canNotify(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }.getOrElse { false }
}
