package com.listamia.app

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.listamia.app.widget.DiaryWidget
import com.listamia.app.widget.widgetSheet
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DiaryWidgetTest {
    @Test fun expiredWidgetTextRetainsItsColorSpan() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val task=com.listamia.app.data.TaskEntity("test",0,"Срок истёк",com.listamia.app.data.TaskCategory.WORK,
            status=com.listamia.app.data.TaskStatus.NOT_DONE,createdAtEpochMillis=1,updatedAtEpochMillis=1)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val entries=com.listamia.app.widget.widgetEntries(context,listOf(task,task.copy(id="normal",title="Обычная",status=com.listamia.app.data.TaskStatus.PLANNED)))
            val view=widgetSheet(context,320f,180f,entries).apply(context,AppWidgetHostView(context))
            val text=view.findViewById<TextView>(R.id.widget_entries).text as android.text.Spanned
            val spans=text.getSpans(0,text.length,android.text.style.ForegroundColorSpan::class.java)
            assertEquals(1,spans.size)
            assertEquals(0,text.getSpanStart(spans[0]))
            assertEquals("! Срок истёк",text.subSequence(0,text.getSpanEnd(spans[0])).toString())
        }
    }
    @Test fun sheetFillsAllSizesWithBoundedTypeAndSingleLaunchTarget() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val provider = AppWidgetManager.getInstance(context).installedProviders.single {
            it.provider == ComponentName(context, DiaryWidget::class.java)
        }
        assertEquals(AppWidgetProviderInfo.RESIZE_BOTH, provider.resizeMode)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val metrics = context.resources.displayMetrics
            val limit = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 17f, metrics)
            for ((w, h) in listOf(100 to 100, 320 to 320, 320 to 90, 90 to 320)) {
                for (sample in listOf("Звонок", "Первая задача\nВторая задача\nТретья задача")) {
                    val view = widgetSheet(context, w.toFloat(), h.toFloat(), sample)
                        .apply(context, AppWidgetHostView(context))
                    val width = (w * metrics.density).toInt()
                    val height = (h * metrics.density).toInt()
                    view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                    view.layout(0, 0, width, height)
                    assertNotNull(view.background)
                    assertEquals(width, view.width)
                    assertEquals(height, view.height)
                    val entries = view.findViewById<TextView>(R.id.widget_entries)
                    assertEquals(sample, entries.text.toString())
                    assertTrue(entries.textSize <= limit + 0.1f)
                    assertTrue(entries.height > 0)
                    assertTrue(view.isClickable)
                    assertFalse(entries.isClickable)
                }
            }
        }
    }
}
