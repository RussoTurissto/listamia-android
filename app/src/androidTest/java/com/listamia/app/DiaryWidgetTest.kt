package com.listamia.app

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.listamia.app.data.*
import com.listamia.app.widget.*
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlin.math.sqrt
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DiaryWidgetTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private fun task(id:String,title:String=id,status:TaskStatus=TaskStatus.PLANNED,day:Long=LocalDate.now().toEpochDay())=
        TaskEntity(id,day,title,TaskCategory.WORK,status=status,createdAtEpochMillis=1,updatedAtEpochMillis=1)

    @Test fun expiredWidgetRowRetainsItsColorAndEntireTitle() {
        val expired=task("expired","Срок истёк "+"длинная задача ".repeat(30),TaskStatus.NOT_DONE)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val bodySp=widgetBodySp(180f,100f)
            val row=widgetRow(context,expired,bodySp).apply(context,AppWidgetHostView(context)) as TextView
            assertEquals("! "+expired.title,row.text.toString())
            assertEquals(ContextCompat.getColor(context,R.color.widget_overdue),row.currentTextColor)
            assertEquals(Int.MAX_VALUE,row.maxLines)
            assertNull(row.ellipsize)
            val normal=widgetRow(context,expired.copy(status=TaskStatus.PLANNED),bodySp)
                .apply(context,AppWidgetHostView(context)) as TextView
            assertEquals(ContextCompat.getColor(context,R.color.widget_ink),normal.currentTextColor)
        }
    }

    @Test fun sheetFillsAllSizesWithUnchangedFontScaleAndScrollableList() {
        val provider=AppWidgetManager.getInstance(context).installedProviders.single {
            it.provider==ComponentName(context,DiaryWidget::class.java)
        }
        assertEquals(AppWidgetProviderInfo.RESIZE_BOTH,provider.resizeMode)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val metrics=context.resources.displayMetrics
            for((w,h) in listOf(100 to 100,320 to 320,320 to 90,90 to 320)) {
                val host=AppWidgetHostView(context)
                val view=widgetShell(context,123,w.toFloat(),h.toFloat()).apply(context,host)
                val width=(w*metrics.density).toInt()
                val height=(h*metrics.density).toInt()
                val expected=(11f+sqrt(w.toFloat()*h)/45f).coerceIn(12f,17f)
                assertEquals(expected,widgetBodySp(w.toFloat(),h.toFloat()),0.001f)
                val entries=view.findViewById<ListView>(R.id.widget_entries)
                val rows=List(60){task("row-$it","Строка "+it)}
                entries.adapter=object:BaseAdapter(){
                    override fun getCount()=rows.size
                    override fun getItem(position:Int)=rows[position]
                    override fun getItemId(position:Int)=position.toLong()
                    override fun getView(position:Int,convertView:View?,parent:ViewGroup):View=
                        widgetRow(context,rows[position],expected).apply(context,parent)
                }
                fun measure() {
                    view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY))
                    view.layout(0,0,width,height)
                }
                measure()
                assertNotNull(view.background)
                assertEquals(width,view.width)
                assertEquals(height,view.height)
                assertTrue(view.isClickable)
                assertTrue(entries.height>0)
                assertTrue(entries.canScrollVertically(1))
                val row=entries.getChildAt(0) as TextView
                assertEquals(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,expected,metrics),row.textSize,0.2f)
                entries.setSelection(59)
                measure()
                assertEquals(59,entries.lastVisiblePosition)
            }
        }
    }

    @Test fun collectionContainsAllTodayRowsAndRefreshesStatus()=runBlocking {
        val dao=ListamiaStore.get(context).taskDao()
        val prefix="widget-"+UUID.randomUUID()
        val day=LocalDate.now().toEpochDay()
        val rows=List(60){task("$prefix-$it","$prefix task $it",if(it==0)TaskStatus.NOT_DONE else TaskStatus.PLANNED)}
        val other=listOf(task("$prefix-old",day=day-1),task("$prefix-future",day=day+1),
            task("$prefix-done",status=TaskStatus.DONE),task("$prefix-skipped",status=TaskStatus.MISSED))
        val factory=DiaryWidgetFactory(context,180f,100f)
        try {
            (rows+other).forEach{dao.upsert(it)}
            factory.onCreate()
            factory.onDataSetChanged()
            fun visible():List<String> {
                val result=mutableListOf<String>()
                InstrumentationRegistry.getInstrumentation().runOnMainSync {
                    for(i in 0 until factory.getCount()) {
                        val row=requireNotNull(factory.getViewAt(i)).apply(context,AppWidgetHostView(context)) as TextView
                        if(row.text.contains(prefix))result+=row.text.toString()
                    }
                }
                return result
            }
            val first=visible()
            assertEquals(60,first.size)
            assertEquals("! "+rows[0].title,first.first())
            dao.upsert(rows[0].copy(status=TaskStatus.DONE))
            factory.onDataSetChanged()
            assertEquals(59,visible().size)
            assertFalse(visible().any{it=="! "+rows[0].title})
        } finally {
            factory.onDestroy()
            (rows+other).forEach{dao.deleteById(it.id)}
        }
        Unit
    }
}
