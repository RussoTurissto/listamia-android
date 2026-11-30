package com.listamia.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.listamia.app.MainActivity
import com.listamia.app.R
import com.listamia.app.data.ListamiaStore
import com.listamia.app.data.TaskEntity
import com.listamia.app.domain.Recurrence
import java.time.LocalDateTime
import kotlin.math.sqrt

class DiaryWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refresh(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_DATE_CHANGED || intent.action == Intent.ACTION_TIMEZONE_CHANGED) refresh(context)
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            if (manager.getAppWidgetIds(ComponentName(context, DiaryWidget::class.java)).isEmpty()) return
            WorkManager.getInstance(context).enqueueUniqueWork("diary-widget-refresh", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<WidgetRefreshWorker>().build())
        }
    }
}

class WidgetRefreshWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, DiaryWidget::class.java))
        if (ids.isEmpty()) return Result.success()
        val now = LocalDateTime.now()
        val tasks = Recurrence.tasksOn(ListamiaStore.get(context).taskDao().all(), now.toLocalDate(), now)
            .sortedWith(compareByDescending<TaskEntity> { it.priority }.thenBy { it.startMinute ?: 1440 }.thenBy { it.title })
        val entries = tasks.take(32).joinToString("\n") { "• " + it.title.replace('\n', ' ').take(200) }
            .ifEmpty { context.getString(R.string.widget_empty) }
        for (id in ids) {
            val options = manager.getAppWidgetOptions(id)
            manager.updateAppWidget(id, views(context, options, entries))
        }
        return Result.success()
    }

    @Suppress("DEPRECATION")
    private fun views(context: Context, options: Bundle, entries: String): RemoteViews {
        if (Build.VERSION.SDK_INT >= 31) {
            val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                .orEmpty().filter { it.width > 0 && it.height > 0 }.distinct()
            if (sizes.size in 1..16) return RemoteViews(sizes.associateWith { widgetSheet(context, it.width, it.height, entries) })
        }
        fun size(key: String, fallback: Int) = options.getInt(key).takeIf { it > 0 }?.toFloat() ?: fallback.toFloat()
        val portrait = widgetSheet(context, size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180),
            size(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 100), entries)
        val landscape = widgetSheet(context, size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 180),
            size(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 100), entries)
        return RemoteViews(landscape, portrait)
    }
}

internal fun widgetSheet(context: Context, width: Float, height: Float, entries: String): RemoteViews {
    val bodySp = (11f + sqrt(width * height) / 45f).coerceIn(12f, 17f)
    val headingSp = bodySp + 3f
    val scale = context.resources.configuration.fontScale.coerceAtLeast(0.5f)
    val maxLines = ((height - 8f - headingSp * scale * 1.3f) / (bodySp * scale * 1.3f)).toInt().coerceIn(1, 32)
    val open = Intent.makeMainActivity(ComponentName(context, MainActivity::class.java))
    val launch = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    return RemoteViews(context.packageName, R.layout.diary_widget).apply {
        setTextViewTextSize(R.id.widget_heading, TypedValue.COMPLEX_UNIT_SP, headingSp)
        setTextViewTextSize(R.id.widget_entries, TypedValue.COMPLEX_UNIT_SP, bodySp)
        setInt(R.id.widget_entries, "setMaxLines", maxLines)
        setTextViewText(R.id.widget_entries, entries)
        setOnClickPendingIntent(R.id.widget_sheet, launch)
    }
}
