package com.yuqi.portal.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.edit
import com.yuqi.portal.MainActivity
import com.yuqi.portal.R
import com.yuqi.portal.core.UiState
import com.yuqi.portal.util.Formatters

/**
 * 桌面小组件的统一刷新入口。
 *
 * 门户的实时状态只有 PortalService 里那份 UiState 最准，所以由服务在状态回调里
 * 调 [publish] 推给桌面；系统重新添加小组件时，[PortalWidgetProvider] 再从
 * SharedPreferences 里读最后一次快照，保证拖上桌面立刻有内容。
 */
object PortalWidget {

    private const val PREFS = "portal_widget"
    private const val KEY_RUNNING = "running"
    private const val KEY_ONLINE = "online"
    private const val KEY_PENDING = "pending"
    private const val KEY_DOWN = "down"
    private const val KEY_UP = "up"

    private const val MIN_INTERVAL_MS = 5_000L

    private var lastPublishAt = 0L
    private var lastRunning: Boolean? = null

    /** 服务里每次状态变化都会调到这里，内部自己做节流，避免每 2 秒刷一次桌面。 */
    fun publish(context: Context, state: UiState) {
        val now = System.currentTimeMillis()
        val switched = lastRunning != state.running
        if (!switched && now - lastPublishAt < MIN_INTERVAL_MS) return
        lastPublishAt = now
        lastRunning = state.running

        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_RUNNING, state.running)
            putInt(KEY_ONLINE, state.onlineCount)
            putInt(KEY_PENDING, state.pendingCount)
            putLong(KEY_DOWN, state.totalDownBps)
            putLong(KEY_UP, state.totalUpBps)
        }

        render(context, state.running, state.onlineCount, state.pendingCount, state.totalDownBps, state.totalUpBps)
    }

    /** 系统 onUpdate 时没有 UiState，只能用最后一次快照。 */
    fun publishFromCache(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        render(
            context,
            prefs.getBoolean(KEY_RUNNING, false),
            prefs.getInt(KEY_ONLINE, 0),
            prefs.getInt(KEY_PENDING, 0),
            prefs.getLong(KEY_DOWN, 0L),
            prefs.getLong(KEY_UP, 0L)
        )
    }

    private fun render(
        context: Context,
        running: Boolean,
        online: Int,
        pending: Int,
        downBps: Long,
        upBps: Long
    ) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val ids = manager.getAppWidgetIds(ComponentName(context, PortalWidgetProvider::class.java))
        if (ids.isEmpty()) return

        val views = RemoteViews(context.packageName, R.layout.widget_portal)
        views.setTextViewText(R.id.widget_status, if (running) "门户运行中" else "门户已停止")
        views.setTextViewText(
            R.id.widget_devices,
            if (running) "已连 $online 台 · 待处理 $pending 台" else "点击卡片启动门户"
        )
        views.setTextViewText(
            R.id.widget_rates,
            if (running) "↓ ${Formatters.rate(downBps)}   ↑ ${Formatters.rate(upBps)}" else "↓ 0 B/s   ↑ 0 B/s"
        )

        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_title, pendingIntent)
        views.setOnClickPendingIntent(R.id.widget_status, pendingIntent)
        views.setOnClickPendingIntent(R.id.widget_devices, pendingIntent)
        views.setOnClickPendingIntent(R.id.widget_rates, pendingIntent)

        manager.updateAppWidget(ids, views)
    }
}
