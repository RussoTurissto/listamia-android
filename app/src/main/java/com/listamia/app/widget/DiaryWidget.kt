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
import android.net.Uri
import android.widget.RemoteViewsService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import androidx.core.content.ContextCompat
import com.listamia.app.data.TaskStatus
import com.listamia.app.notifications.ReminderScheduler
import java.time.ZoneId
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
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context)
        ReminderScheduler.kick(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refresh(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action in setOf(Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED)) {
            refresh(context)
            ReminderScheduler.kick(context)
        }
    }

    companion object {
        fun hasWidgets(context:Context):Boolean =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context,DiaryWidget::class.java)).isNotEmpty()

        // Share the existing alarm scheduler: midnight and first expired deadline.
        internal fun nextRefresh(rows:List<TaskEntity>,now:LocalDateTime,zone:ZoneId,epochMillis:Long):Long {
            val today=now.toLocalDate()
            val midnight=today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            return Recurrence.widgetToday(rows,now).asSequence()
                .filter { it.status==TaskStatus.PLANNED && it.endDay()==today.toEpochDay() }
                .mapNotNull { task -> task.endMinute ?: task.startMinute.takeIf { task.durationDays==0 } }
                .map { today.atStartOfDay().plusMinutes(it.toLong()+1).atZone(zone).toInstant().toEpochMilli() }
                .filter { it>epochMillis }.minOrNull()?.let { minOf(it,midnight) } ?: midnight
        }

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
        for (id in ids) {
            val options = manager.getAppWidgetOptions(id)
            manager.updateAppWidget(id, views(context, id, options))
            @Suppress("DEPRECATION")
            manager.notifyAppWidgetViewDataChanged(id,R.id.widget_entries)
        }
        return Result.success()
    }

    @Suppress("DEPRECATION")
    private fun views(context: Context, id: Int, options: Bundle): RemoteViews {
        if (Build.VERSION.SDK_INT >= 31) {
            val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                .orEmpty().filter { it.width > 0 && it.height > 0 }.distinct()
            if (sizes.size in 1..16) return RemoteViews(sizes.associateWith { widgetSheet(context, id, it.width, it.height) })
        }
        fun size(key: String, fallback: Int) = options.getInt(key).takeIf { it > 0 }?.toFloat() ?: fallback.toFloat()
        val portrait = widgetSheet(context, id, size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180),
            size(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 100))
        val landscape = widgetSheet(context, id, size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 180),
            size(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 100))
        return RemoteViews(landscape, portrait)
    }
}

// Keep the exact sizing formula from 0.9.2-rc3. Task count never affects type size.
internal fun widgetBodySp(width:Float,height:Float):Float =
    (11f + sqrt(width * height) / 45f).coerceIn(12f,17f)

internal fun widgetRow(context:Context,task:TaskEntity,bodySp:Float):RemoteViews {
    val color=ContextCompat.getColor(context,if(task.status==TaskStatus.NOT_DONE) R.color.widget_overdue else R.color.widget_ink)
    val prefix=if(task.status==TaskStatus.NOT_DONE)"! " else if(task.priority)"★ " else "• "
    return RemoteViews(context.packageName,R.layout.diary_widget_row).apply {
        setTextViewText(R.id.widget_task,prefix+task.title)
        setTextColor(R.id.widget_task,color)
        setTextViewTextSize(R.id.widget_task,TypedValue.COMPLEX_UNIT_SP,bodySp)
        setOnClickFillInIntent(R.id.widget_task,Intent())
    }
}

// The service-backed collection streams rows on demand, avoiding a large single
// RemoteViews transaction. Keep it compatible with API 26-35.
class DiaryWidgetService:RemoteViewsService() {
    override fun onGetViewFactory(intent:Intent):RemoteViewsService.RemoteViewsFactory =
        DiaryWidgetFactory(applicationContext,intent.getFloatExtra("width",180f),intent.getFloatExtra("height",100f))
}

internal class DiaryWidgetFactory(private val context:Context,width:Float,height:Float):RemoteViewsService.RemoteViewsFactory {
    private val bodySp=widgetBodySp(width,height)
    @Volatile private var tasks:List<TaskEntity> = emptyList()
    override fun onCreate() = Unit
    override fun onDataSetChanged() {
        tasks=runBlocking(Dispatchers.IO) {
            val now=LocalDateTime.now()
            Recurrence.widgetToday(ListamiaStore.get(context).taskDao().all(),now)
        }
    }
    override fun onDestroy() { tasks=emptyList() }
    override fun getCount()=tasks.size
    override fun getViewAt(position:Int):RemoteViews?=tasks.getOrNull(position)?.let{widgetRow(context,it,bodySp)}
    override fun getLoadingView():RemoteViews?=null
    override fun getViewTypeCount()=1
    override fun getItemId(position:Int)=position.toLong()
    override fun hasStableIds()=false
}

internal fun widgetShell(context:Context,id:Int,width:Float,height:Float):RemoteViews {
    val bodySp=widgetBodySp(width,height)
    val open=Intent.makeMainActivity(ComponentName(context,MainActivity::class.java))
    val direct=PendingIntent.getActivity(context,id,open,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    // Collection clicks require a template, with an explicit target and no task-changing actions.
    val flags=PendingIntent.FLAG_UPDATE_CURRENT or (if(Build.VERSION.SDK_INT>=31) PendingIntent.FLAG_MUTABLE else 0)
    val template=PendingIntent.getActivity(context,id,Intent(open).setData(Uri.parse("listamia://widget/$id")),flags)
    return RemoteViews(context.packageName,R.layout.diary_widget).apply {
        setTextViewTextSize(R.id.widget_heading,TypedValue.COMPLEX_UNIT_SP,bodySp+3f)
        setTextViewTextSize(R.id.widget_empty,TypedValue.COMPLEX_UNIT_SP,bodySp)
        setEmptyView(R.id.widget_entries,R.id.widget_empty)
        setPendingIntentTemplate(R.id.widget_entries,template)
        setOnClickPendingIntent(R.id.widget_sheet,direct)
        setOnClickPendingIntent(R.id.widget_heading,direct)
        setOnClickPendingIntent(R.id.widget_empty,direct)
    }
}

@Suppress("DEPRECATION")
internal fun widgetSheet(context:Context,id:Int,width:Float,height:Float):RemoteViews {
    // The intent identity includes both widget and size; each responsive layout
    // receives its original font size instead of sharing stale adapter parameters.
    val adapter=Intent(context,DiaryWidgetService::class.java)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).putExtra("width",width).putExtra("height",height)
        .setData(Uri.parse("listamia://widget-list/$id/$width/$height"))
    return widgetShell(context,id,width,height).apply { setRemoteAdapter(R.id.widget_entries,adapter) }
}
