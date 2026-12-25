package com.kaansavukduran.openlist

import android.database.sqlite.SQLiteDatabase
import android.widget.FrameLayout
import android.widget.TextView
import androidx.room.Room
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
class UpgradeTest {
    @Test fun migratesActualV1Schema()=runBlocking {
        val c=RuntimeEnvironment.getApplication()
        val path=c.getDatabasePath("upgrade")
        path.parentFile!!.mkdirs()
        val schema=File("schemas/com.kaansavukduran.openlist.AgendaDB/1.json")
        val entities=JsonParser.parseString(schema.readText()).asJsonObject["database"].asJsonObject["entities"].asJsonArray
        SQLiteDatabase.openOrCreateDatabase(path,null).use { db->
            entities.forEach { el->
                val e=el.asJsonObject
                db.execSQL(e["createSql"].asString.replace("${'$'}{TABLE_NAME}",e["tableName"].asString))
            }
            db.execSQL("INSERT INTO Task VALUES ('a','Kitap','', '[]','2026-02-02','10:00',0,NULL,2,1,'[1]',NULL,0,0,0,'[]',0,'','','',0,0,'[]',0,0,0,0,1)")
            db.execSQL("INSERT INTO Event VALUES ('e','a','Kitap','Test','2026-02-02',1)")
            db.version=1
        }
        val db=Room.databaseBuilder(c,AgendaDB::class.java,"upgrade").addMigrations(AgendaDB.upgrade).build()
        val item=db.dao().get("a")!!
        assertEquals("Kitap",item.title)
        assertNull(item.plan)
        assertEquals(1,db.dao().events().size)
        db.close()
    }

    @Test fun widgetCompletesOnceAndUndoes()=runBlocking {
        val c=RuntimeEnvironment.getApplication()
        val dao=AgendaDB.of(c).dao()
        dao.clearTasks()
        dao.clearHistory()
        c.save(Prefs())
        val d=LocalDate.now()
        c.save(Prefs())
        val item=Task(title="Deneme",repeat=DAY,date=d).ranked(d,3)
        dao.put(listOf(item))
        repeat(2) { c.widgetAction(8,item.id,d.toString()) }
        assertEquals(d.plusDays(1),dao.get(item.id)!!.date)
        val e=dao.events().single()
        c.widgetAction(8,"",null,e.key)
        assertEquals(item,dao.get(item.id))
        assertTrue(dao.events().isEmpty())
        c.save(Prefs(lock=true))
        c.widgetAction(8,item.id,d.toString())
        assertEquals(item,dao.get(item.id))
        val line=WidgetLine("a",d,"Kitap","08:30")
        val row=widgetRow(c,line,WidgetOptions()).apply(c,FrameLayout(c))
        assertEquals("Kitap",row.findViewById<TextView>(R.id.title).text.toString())
    }
}
