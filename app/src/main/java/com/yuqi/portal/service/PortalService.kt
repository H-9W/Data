package com.yuqi.portal.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.yuqi.portal.MainActivity
import com.yuqi.portal.core.PortalController
import com.yuqi.portal.widget.PortalWidget
import com.yuqi.portal.core.UiState
import com.yuqi.portal.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 门户前台服务：持有 PortalController 的运行状态，并把状态同步到常驻通知。
 */
class PortalService : Service() {

    companion object {
        const val ACTION_START = "com.yuqi.portal.action.START"
        const val ACTION_STOP = "com.yuqi.portal.action.STOP"

        private const val CHANNEL_ID = "portal_status"
        private const val CHANNEL_NAME = "门户运行状态"
        private const val NOTIFICATION_ID = 1001
        /** 常驻通知的最小刷新间隔：状态文字没变时完全不刷新，避免每 2 秒重绘通知。 */
        private const val NOTIFY_MIN_INTERVAL_MS = 4_000L

        fun start(context: Context) {
            val intent = Intent(context, PortalService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, PortalService::class.java).setAction(ACTION_STOP)
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var controller: PortalController
    private var collectJob: Job? = null
    private var stopRequested = false
    private var lastSignature: String = ""
    private var lastNotifyAt: Long = 0L
    private var lastRunning: Boolean = false

    override fun onCreate() {
        super.onCreate()
        controller = PortalController.get(this)
        runCatching { controller.init() }
        createChannel()
        AlertNotifier.ensureChannel(this)
        val started = runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(controller.uiState.value),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else {
                    0
                }
            )
        }.isSuccess
        if (!started) {
            // 前台服务启动失败时必须立即停止，否则系统会抛出异常终止进程
            stopSelf()
            return
        }
        lastSignature = notificationSignature(controller.uiState.value)
        lastNotifyAt = System.currentTimeMillis()
        lastRunning = controller.uiState.value.running
        collectJob = scope.launch {
            controller.uiState.collect { state ->
                // 桌面小组件跟着服务状态走，内部带节流
                PortalWidget.publish(this@PortalService, state)
                // 文字没变化就不重绘通知；运行/停止这种关键切换立即刷新，其余最多 4 秒一次
                val signature = notificationSignature(state)
                if (signature == lastSignature) return@collect
                val now = System.currentTimeMillis()
                val stateChanged = state.running != lastRunning
                if (!stateChanged && now - lastNotifyAt < NOTIFY_MIN_INTERVAL_MS) return@collect
                lastSignature = signature
                lastNotifyAt = now
                lastRunning = state.running
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        this@PortalService,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    try {
                        NotificationManagerCompat.from(this@PortalService)
                            .notify(NOTIFICATION_ID, buildNotification(state))
                    } catch (_: SecurityException) {
                        // 权限被撤销时忽略，避免前台服务崩溃
                    }
                }
            }
        }
    }

    private fun notificationSignature(state: UiState): String =
        // 速率按 KB 取整：几 B/s 的抖动不再触发通知重绘，只有明显变化才刷新
        "${state.running}|${state.onlineCount}|${state.totalDownBps / 1024}|${state.totalUpBps / 1024}"

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        runCatching {
            when (intent?.action) {
                ACTION_STOP -> {
                    stopRequested = true
                    controller.stopPortal()
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }

                else -> {
                    stopRequested = false
                    controller.startPortal()
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        collectJob?.cancel()
        // ACTION_STOP 已触发停止时不再重复执行，避免卸载/安装规则并发
        if (!stopRequested) controller.stopPortal()
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "显示热点门户的运行状态与实时流量"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(state: UiState): Notification {
        val title = if (state.running) "门户运行中" else "门户未运行"
        val content = if (state.running) {
            "已连接 ${state.onlineCount} 台设备 · ↓ ${Formatters.rate(state.totalDownBps)} " +
                "↑ ${Formatters.rate(state.totalUpBps)}"
        } else {
            "点击打开应用启动门户"
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPending = PendingIntent.getService(
            this, 1,
            Intent(this, PortalService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "停止", stopPending)
            .build()
    }
}
