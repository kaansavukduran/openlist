package com.kaansavukduran.openlist

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
class StoreTest {
    @Test fun backupRoundTrip()=runBlocking {
        val c=RuntimeEnvironment.getApplication()
        val dao=AgendaDB.of(c).dao()
        dao.clearTasks()
        dao.clearHistory()
        c.save(Prefs())
        val file=FileRef(UUID.randomUUID().toString(),"kayıt","text/plain")
        c.attachment(file.file).writeText("Merhaba")
        val item=Task(title="İş",files=listOf(file),date=LocalDate.now(),time="17:30",reminders=listOf(0,10),
            repeat=WEEK,days=listOf(2,3),plan=Plan(true,mapOf(2 to 7L),listOf(LocalDate.now().plusDays(7))),parts=listOf(Part("A",true)))
        dao.put(listOf(item))
        assertEquals(item,dao.get(item.id))
        val out=ByteArrayOutputStream()
        c.export(out)
        dao.clearTasks()
        c.restore(out.toByteArray().inputStream())
        val saved=dao.get(item.id)!!
        assertEquals(item,saved.copy(files=item.files))
        assertEquals("Merhaba",c.attachment(saved.files[0].file).readText())
        assertTrue(runCatching { c.restore("bad".byteInputStream()) }.isFailure)
        assertEquals(saved,dao.get(item.id))
    }
}
