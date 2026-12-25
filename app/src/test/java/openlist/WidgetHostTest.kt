package com.kaansavukduran.openlist

import android.appwidget.AppWidgetManager
import android.widget.TextView
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[28,34])
class WidgetHostTest {
    @Test fun listAndPrivacy()=runBlocking {
        val c=RuntimeEnvironment.getApplication()
        val m=Shadows.shadowOf(AppWidgetManager.getInstance(c))
        val id=m.createWidget(TodayWidget::class.java,R.layout.widget)
        val dao=AgendaDB.of(c).dao()
        dao.clearTasks()
        dao.clearHistory()
        c.save(Prefs())
        val tasks=List(12){Task(title="test$it",date=LocalDate.now(),position=it.toLong())}
        dao.put(tasks)
        refreshWidgets(c)
        val factory=WidgetRows.Rows(c,id)
        factory.onDataSetChanged()
        assertEquals(12,factory.getCount())
        assertNotNull(factory.getViewAt(11))
        assertEquals("0/12",m.getViewFor(id).findViewById<TextView>(R.id.counter).text.toString())
        c.save(Prefs(lock=true))
        refreshWidgets(c)
        factory.onDataSetChanged()
        assertEquals(0,factory.getCount())
        assertEquals("Kilidi aç",m.getViewFor(id).findViewById<TextView>(R.id.empty).text.toString())
    }
}
