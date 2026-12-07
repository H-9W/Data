package com.yuqi.portal.service

import android.Manifest
import android.annotation.SuppressLint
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
import com.yuqi.portal.MainActivity
import com.yuqi.portal.core.NewDeviceAlert

/** 新设备接入 / 申请上网时的高优先级通知。 */
object AlertNotifier {

    private const val CHANNEL_ID = "new_device"
    private const val NOTIFICATION_ID = 2101

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(CHANNEL_ID, "新设备提醒", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "有新的访客设备接入热点或申请上网"
            enableVibration(true)
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    // 权限已在函数首行显式检查并直接 return，Lint 的数据流不跟踪自定义函数，这里按实际情况豁免
    @SuppressLint("MissingPermission")
    fun notify(context: Context, alert: NewDeviceAlert) {
        // 1.5：Android 13+ 未授通知权限时直接不发，避免走到 notify() 里被系统拒绝
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(context)
        val pending = openAppIntent(context)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(alert.title)
            .setContentText(alert.summary.ifBlank { alert.ip })
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    buildString {
                        append(alert.summary.ifBlank { "未知设备" })
                        if (alert.ip.isNotBlank()) append("\nIP：").append(alert.ip)
                        append("\n打开应用即可放行或拒绝。")
                    }
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(pending)
        val notification = builder.build()
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }


    fun cancel(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("focus", "devices")
        }
        return PendingIntent.getActivity(
            context,
            2,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
