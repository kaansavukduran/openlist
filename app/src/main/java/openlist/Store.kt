package com.kaansavukduran.openlist

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.*
import androidx.room.*
import com.google.gson.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.*
import java.time.*
import java.util.*
import java.util.zip.*

private class DateAdapter:JsonSerializer<LocalDate>,JsonDeserializer<LocalDate> {
    override fun serialize(src:LocalDate,type:java.lang.reflect.Type,context:JsonSerializationContext) = JsonPrimitive(src.toString())
    override fun deserialize(json:JsonElement,type:java.lang.reflect.Type,context:JsonDeserializationContext) = LocalDate.parse(json.asString)
}
val json:Gson=GsonBuilder().registerTypeAdapter(LocalDate::class.java,DateAdapter()).create()
class Converters {
    @TypeConverter fun plan(p:Plan?):String?=p?.let { json.toJson(it) }
    @TypeConverter fun fromPlan(s:String?):Plan?=s?.let { json.fromJson(it,Plan::class.java) }
    @TypeConverter fun date(d:LocalDate?)=d?.toString()
    @TypeConverter fun fromDate(d:String?)=d?.let { LocalDate.parse(it) }
    @TypeConverter fun parts(l:List<Part>):String=json.toJson(l)
    @TypeConverter fun fromParts(s:String)=json.fromJson(s,Array<Part>::class.java).toList()
    @TypeConverter fun ints(l:List<Int>):String=json.toJson(l)
    @TypeConverter fun fromInts(s:String)=json.fromJson(s,IntArray::class.java).toList()
    @TypeConverter fun files(l:List<FileRef>):String=json.toJson(l)
    @TypeConverter fun fromFiles(s:String)=json.fromJson(s,Array<FileRef>::class.java).toList()
}

@Entity
data class Event(@PrimaryKey val key:String=UUID.randomUUID().toString(), val taskId:String,
    val title:String, val action:String, val day:LocalDate=LocalDate.now(), val stamp:Long=System.currentTimeMillis(),val scheduled:LocalDate?=null)
@Dao
interface Tasks {
    @Query("SELECT * FROM Task ORDER BY position") fun observe():Flow<List<Task>>
    @Query("SELECT * FROM Event ORDER BY stamp DESC") fun history():Flow<List<Event>>
    @Query("SELECT * FROM Task") suspend fun all():List<Task>
    @Query("SELECT EXISTS(SELECT 1 FROM Event WHERE `key`=:key)") suspend fun hasEvent(key:String):Boolean
    @Query("SELECT * FROM Event") suspend fun events():List<Event>
    @Query("SELECT * FROM Task WHERE id=:id") suspend fun get(id:String):Task?
    @Upsert suspend fun put(tasks:List<Task>)
    @Upsert suspend fun log(events:List<Event>)
    @Query("DELETE FROM Task WHERE id IN (:ids)") suspend fun remove(ids:List<String>)
    @Query("DELETE FROM Event WHERE `key` IN (:ids)") suspend fun unlog(ids:List<String>)
    @Query("DELETE FROM Task") suspend fun clearTasks()
    @Query("DELETE FROM Event") suspend fun clearHistory()
}

@Database(entities=[Task::class, Event::class],version=2)
@TypeConverters(Converters::class)
abstract class AgendaDB:RoomDatabase() {
    abstract fun dao():Tasks
    companion object {
        val upgrade=object:androidx.room.migration.Migration(1,2) {
            override fun migrate(db:androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Event ADD COLUMN scheduled TEXT")
                db.execSQL("ALTER TABLE Task ADD COLUMN plan TEXT")
            }
        }
        @Volatile private var db:AgendaDB?=null
        fun of(c:Context):AgendaDB = db?:synchronized(this) {
            db?:Room.databaseBuilder(c.applicationContext,AgendaDB::class.java,"agenda.db").addMigrations(upgrade).build().also { db=it }
        }
    }
}
data class Filter(val name:String="",val query:String="",val priority:Int=-1,val project:String="",val starred:Boolean=false,val range:Int=0) {
    fun applies(t:Task,today:LocalDate) = t.matches(query) && (priority<0||priority==t.priority) &&
        (project.isBlank() || t.project==project) && (!starred||t.star) && when(range) {
            1 -> t.date==today
            2 -> t.date!=null && t.date<today
            3 -> t.date==null
            4 -> t.date!=null && t.date in today..today.plusDays(6)
            else -> true
        }
}
data class Prefs(val theme:Int=0, val sunday:Boolean=false, val compact:Boolean=false, val haptic:Boolean=true,
    val smart:Boolean=true,val defaultTime:String="09:00",val daily:Int=5,val weekly:Int=25,
    val projects:List<String> = emptyList(), val filters:List<Filter> = emptyList(),
    val swipe:Boolean=true,val lock:Boolean=false,val auto:Boolean=false,val sort:Int=0,
    val numbers:Boolean=false,val programStart:LocalDate?=null,val programEnd:LocalDate?=null)
val Context.store by preferencesDataStore("settings")
private val prefKey=stringPreferencesKey("options")
val Context.options get()=store.data.map { p-> p[prefKey]?.let { json.fromJson(it,Prefs::class.java) }?:Prefs() }
suspend fun Context.save(p:Prefs) { store.edit { it[prefKey]=json.toJson(p) } }

const val FINISH="Tamamlandı"
data class Undo(val before:List<Task>,val inserted:List<String>,val events:List<String>)

class Agenda(app:Application):AndroidViewModel(app) {
    val db=AgendaDB.of(app)
    private val dao=db.dao()
    val tasks=dao.observe().stateIn(viewModelScope,SharingStarted.Eagerly,emptyList())
    val events=dao.history().stateIn(viewModelScope,SharingStarted.Eagerly,emptyList())
    val prefs=app.options.stateIn(viewModelScope,SharingStarted.Eagerly,Prefs())
    val appContext get()=getApplication<Application>()
    val messages=MutableSharedFlow<Pair<String,Undo?>>(extraBufferCapacity=8)
    fun info(text:String) { messages.tryEmit(text to null) }
    fun runIO(block:suspend ()->Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try { block() } catch(e:Exception) {
                if(e is CancellationException) throw e
                info("İşlem tamamlanamadı. Dosyayı ve izinleri kontrol et.")
            }
        }
    }
    fun settings(p:Prefs)=runIO {
        appContext.save(p)
        backupSchedule(appContext,p.auto)
        refreshWidgets(appContext)
    }
    fun change(items:List<Task>,action:String,erase:Boolean=false,feedback:Boolean=true,scheduled:LocalDate?=null)=runIO {
        val previous=mutableListOf<Task>()
        val logs=items.map { Event(taskId=it.id,title=it.title,action=action,scheduled=scheduled) }
        db.withTransaction {
            items.mapNotNullTo(previous) { dao.get(it.id) }
            if(erase) items.map { it.id }.chunked(500).forEach { dao.remove(it) } else dao.put(items)
            dao.log(logs)
        }
        val undo=Undo(previous,items.map { it.id }-previous.map { it.id }.toSet(),logs.map { it.key })
        if(feedback) messages.emit(action to if(erase) null else undo)
        reschedule(appContext)
    }
    fun put(t:Task,action:String="Kaydedildi")=change(listOf(t),action)
    fun undo(u:Undo)=runIO {
        db.withTransaction {
            u.inserted.chunked(500).forEach { dao.remove(it) }
            dao.put(u.before)
            u.events.chunked(500).forEach { dao.unlog(it) }
        }
        reschedule(appContext)
    }
    fun normalize(today:LocalDate)=runIO {
        val stale=dao.all().filter { it.active()&&it.repeat!=0&&it.missed==2&&it.date!=null&&it.date<today }
        if(stale.isNotEmpty()) {
            dao.put(stale.map { it.advance(today,today) })
            reschedule(appContext)
        }
    }
    fun attach(uri:Uri,done:(FileRef)->Unit)=runIO {
        val r=appContext.contentResolver
        val name=r.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) it.getString(0) else null }?:"Dosya"
        val file=UUID.randomUUID().toString()
        r.openInputStream(uri)!!.use { input->appContext.attachment(file).outputStream().use { input.copyTo(it) } }
        withContext(Dispatchers.Main) { done(FileRef(file,name,r.getType(uri)?:"application/octet-stream")) }
    }
}

fun Context.attachment(name:String):File {
    require(UUID.fromString(name).toString()==name)
    return File(File(filesDir,"attachments").apply { mkdirs() },name)
}
data class Backup(val version:Int, val tasks:List<Task>, val events:List<Event>, val prefs:Prefs)
suspend fun Context.export(out:OutputStream) {
    out.buffered().use { stream->
        val db=AgendaDB.of(this)
        val content=db.withTransaction { Backup(2,db.dao().all(),db.dao().events(),options.first().copy(lock=false,auto=false)) }
        ZipOutputStream(stream).use { z->
            z.putNextEntry(ZipEntry("openlist.json"))
            z.write(json.toJson(content).toByteArray())
            z.closeEntry()
            for(f in content.tasks.flatMap { it.files }.distinctBy { it.file }) {
                z.putNextEntry(ZipEntry(f.file))
                attachment(f.file).inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
        }
    }
}
suspend fun Context.restore(input:InputStream) {
    val db=AgendaDB.of(this)
    val created=mutableMapOf<String,String>()
    try {
        ZipInputStream(input.buffered()).use { z->
            require(z.nextEntry?.name=="openlist.json")
            val b=json.fromJson(z.reader(Charsets.UTF_8),Backup::class.java)
            require(b.version in 1..2 && b.tasks.distinctBy { it.id }.size==b.tasks.size)
            val expected=b.tasks.flatMap { it.files }.map { it.file }.toSet()
            while(true) {
                val name=z.nextEntry?.name?:break
                require(name in expected && name !in created)
                val key=UUID.randomUUID().toString()
                created[name]=key
                attachment(key).outputStream().use { z.copyTo(it) }
            }
            require(expected==created.keys && b.prefs.theme in 0..2 && b.prefs.sort in 0..3)
            require(b.prefs.daily>0 && b.prefs.weekly>0)
            b.prefs.projects.forEach { require(it.isNotBlank()) }
            b.prefs.filters.forEach { require(it.name.isNotBlank() && it.priority in -1..3 && it.range in 0..4) }
            b.events.forEach { require(it.title.isNotBlank() && it.day.year in 1..9999) }
            LocalTime.parse(b.prefs.defaultTime)
            val tasks=b.tasks.map { t->
                require(t.title.isNotBlank() && t.priority in 0..3 && t.repeat in 0..7 && t.step in 1..999 &&
                    t.days.all { it in 1..7 } && t.anchor in 0..31 && t.missed in 0..2 && t.left>=0)
                require(t.rules.ranks.keys.all { it in 1..7 } && t.rules.omitted.all { it.year in 1..9999 })
                require(t.left<=9999)
                require(t.date==null || t.date.year in 1..9999)
                require(t.until==null || t.until.year in 1..9999)
                require(t.repeat==0 || t.date!=null)
                t.parts.forEach { require(it.title.isNotBlank()) }
                t.reminders.forEach { require(it in 0..1440) }
                if(t.time.isNotBlank()) LocalTime.parse(t.time)
                t.copy(files=t.files.map { it.copy(file=created.getValue(it.file)) })
            }
            val current=options.first()
            db.withTransaction {
                db.dao().clearTasks()
                db.dao().clearHistory()
                db.dao().put(tasks)
                db.dao().log(b.events)
            }
            created.clear()
            widgetStore.edit().clear().apply()
            save(b.prefs.copy(lock=current.lock,auto=current.auto))
        }
    } finally { created.values.forEach { attachment(it).delete() } }
    reschedule(this)
}
fun csv(tasks:List<Task>):String = buildString {
    append("\uFEFFGörev;Tarih;Saat;Öncelik;Proje;Bölüm;Etiketler;Tekrar;Not;Durum\r\n")
    for(t in tasks) {
        append(listOf(t.title,t.date?.toString().orEmpty(),t.time,priorities[t.priority],t.project,t.section,t.tags,t.summary(),t.note,
            if(t.done) FINISH else "Açık").joinToString(";") {
            val escaped=it.replace("\"","\"\"")
            "\"" + (if(escaped.firstOrNull() in listOf('=','+','-','@')) "'" else "")+escaped+"\""
        })
        append("\r\n")
    }
}
