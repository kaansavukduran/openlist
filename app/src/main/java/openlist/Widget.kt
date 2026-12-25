package com.kaansavukduran.openlist

import android.app.*
import android.appwidget.*
import android.content.*
import android.content.res.Configuration
import android.net.Uri
import android.os.*
import android.util.TypedValue
import android.view.View
import android.widget.*
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.time.*

data class WidgetOptions(
    val source:Int=0,val name:String="",val theme:Int=0,val opacity:Int=100,
    val density:Int=1,val size:Int=1,val numbers:Boolean=false,val time:Boolean=true,
    val progress:Boolean=true,val completed:Boolean=false
) {
    val title get()=when(source){0->"Bugün";1->"Yarın";3->"#$name";else->name}
    val font get()=listOf(13f,15f,18f)[size]
    fun dark(c:Context)=theme==2 || (theme==0 &&
        c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK==Configuration.UI_MODE_NIGHT_YES)
    fun paper(c:Context)=if(dark(c)) 0xff1c1e25.toInt() else 0xfffffcf9.toInt()
    fun ink(c:Context)=if(dark(c)) 0xfff3f3f6.toInt() else 0xff23242a.toInt()
    fun accent(c:Context)=if(dark(c)) 0xffff9060.toInt() else 0xffa53810.toInt()
    fun muted(c:Context)=if(dark(c)) 0xffb6bcc9.toInt() else 0xff595963.toInt()
}

val Context.widgetStore get()=getSharedPreferences("widgets",Context.MODE_PRIVATE)
fun Context.widgetOptions(id:Int)=widgetStore.getString("options$id",null)?.let {
    json.fromJson(it,WidgetOptions::class.java)
}?:WidgetOptions()

data class WidgetLine(val id:String,val day:LocalDate?,val title:String,val time:String,val done:Boolean=false)
data class WidgetData(val lines:List<WidgetLine>,val done:Int,val total:Int)
fun WidgetOptions.content(tasks:List<Task>,events:List<Event>,p:Prefs,today:LocalDate=LocalDate.now()):WidgetData {
    if(p.lock) return WidgetData(emptyList(),0,0)
    val target=if(source==1) today.plusDays(1) else today
    fun matches(t:Task)=when(source) {
        2->t.project==name || t.project.startsWith("$name/")
        3->name in t.labels()
        4->p.filters.find { it.name==name }?.applies(t,today)==true
        else->true
    }
    val entries=tasks.filter { it.active() && matches(it) }.mapNotNull { t->
        when {
            source>1 -> Entry(t)
            source==0 && t.date!=null && t.date<=today -> Entry(t)
            t.occurrences(target,target).any() -> Entry(t,target)
            else -> null
        }
    }.ordered(p.sort)
    val ordered=if(source==0) entries.sortedBy { it.day==today } else entries
    val byId=tasks.associateBy { it.id }
    val finished=events.filter { it.action==FINISH && (it.scheduled?:it.day)==target &&
        byId[it.taskId]?.let { t-> !t.trash && matches(t) }==true }
    val lines=ordered.mapIndexed { i,row->
        val prefix=if(numbers) (i+1).toString().padStart(2,'0')+"   " else ""
        val date=if(row.day!=null && row.day!=target) row.day.label("d MMM") else ""
        WidgetLine(row.task.id,row.day,prefix+row.task.title,listOf(date,if(time) row.task.time else "").filter { it.isNotEmpty() }.joinToString("\n"))
    }
    val checked=if(completed) finished.map { WidgetLine(it.taskId,it.day,it.title,"",true) } else emptyList()
    return WidgetData(lines+checked,finished.size,finished.size+lines.size)
}

data class Revert(val before:Task,val after:Task,val event:String)
suspend fun Context.widgetAction(id:Int,taskId:String,day:String?,undo:String?=null) {
    if(options.first().lock) return
    val db=AgendaDB.of(this)
    val dao=db.dao()
    db.withTransaction {
        val key="undo$id"
        if(undo!=null) {
            val prev=widgetStore.getString(key,null)?.let { json.fromJson(it,Revert::class.java) }?:return@withTransaction
            if(prev.event!=undo) return@withTransaction
            if(dao.get(prev.before.id)==prev.after && dao.hasEvent(prev.event)) {
                dao.put(listOf(prev.before))
                dao.unlog(listOf(prev.event))
            }
            widgetStore.edit().remove(key).apply()
        } else {
            val t=dao.get(taskId)?:return@withTransaction
            if(!t.active()) return@withTransaction
            val d=day?.let { LocalDate.parse(it) }
            if(d!=t.date && (d==null || t.occurrences(d,d).none())) return@withTransaction
            val next=if(d==t.date) t.advance(LocalDate.now()) else t.skip(d!!)
            val event=Event(taskId=t.id,title=t.title,action=FINISH,scheduled=d?.takeIf { it>LocalDate.now() })
            dao.put(listOf(next))
            dao.log(listOf(event))
            widgetStore.edit().putString(key,json.toJson(Revert(t,next,event.key))).apply()
        }
    }
    reschedule(this)
}

// The list has one pending-intent template. A no-display Activity can open the
// editor from a launcher tap without a background activity launch from a receiver.
class WidgetTap:Activity() {
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        val task=intent.getStringExtra("task")
        val day=intent.getStringExtra("day")
        if(intent.getBooleanExtra("check",false)) {
            sendBroadcast(Intent(this,Alerts::class.java).setAction("widget")
                .putExtra("widget",intent.getIntExtra("widget",0)).putExtra("task",task).putExtra("day",day))
        } else startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("open",task).putExtra("day",day))
        finish()
    }
}

@Suppress("DEPRECATION")
class WidgetRows:RemoteViewsService() {
    override fun onGetViewFactory(intent:Intent)=Rows(applicationContext,intent.getIntExtra("widget",0))
    class Rows(val c:Context,val id:Int):RemoteViewsFactory {
        var lines=listOf<WidgetLine>()
        var settings=WidgetOptions()
        override fun onCreate() {}
        override fun onDataSetChanged() {
            runBlocking(Dispatchers.IO) {
                settings=c.widgetOptions(id)
                val dao=AgendaDB.of(c).dao()
                lines=settings.content(dao.all(),dao.events(),c.options.first()).lines
            }
        }
        override fun getCount()=lines.size
        override fun getViewAt(index:Int):RemoteViews? {
            val line=lines.getOrNull(index)?:return null
            return widgetRow(c,line,settings)
        }
        override fun onDestroy(){lines=emptyList()}
        override fun getLoadingView():RemoteViews?=null
        override fun getViewTypeCount()=1
        override fun getItemId(position:Int)=position.toLong()
        override fun hasStableIds()=false
    }
}

fun widgetRow(c:Context,line:WidgetLine,o:WidgetOptions)=RemoteViews(c.packageName,R.layout.widget_task).apply {
    setTextViewText(R.id.tick,if(line.done) "✓" else "○")
    setTextColor(R.id.tick,o.accent(c))
    setContentDescription(R.id.tick,if(line.done) FINISH else "Tamamla, "+line.title)
    setTextViewText(R.id.title,line.title)
    setTextViewTextSize(R.id.title,TypedValue.COMPLEX_UNIT_SP,o.font)
    setTextColor(R.id.title,if(line.done) o.muted(c) else o.ink(c))
    setTextViewText(R.id.time,line.time)
    setTextColor(R.id.time,o.muted(c))
    setInt(R.id.title,"setMaxLines",o.density+1)
    val padding=(listOf(0,3,8)[o.density]*c.resources.displayMetrics.density).toInt()
    setViewPadding(R.id.row,0,padding,0,padding)
    fun tap(check:Boolean)=Intent().putExtra("task",line.id).putExtra("day",line.day?.toString()).putExtra("check",check)
    setOnClickFillInIntent(R.id.tick,tap(!line.done))
    setOnClickFillInIntent(R.id.title,tap(false))
    setOnClickFillInIntent(R.id.time,tap(false))
}

class TodayWidget:AppWidgetProvider() {
    override fun onUpdate(c:Context,m:AppWidgetManager,ids:IntArray) {
        val pending=goAsync()
        CoroutineScope(Dispatchers.IO).launch { try { reschedule(c) } finally { pending.finish() } }
    }
    override fun onDeleted(c:Context,ids:IntArray) {
        ids.forEach { c.widgetStore.edit().remove("options$it").remove("undo$it").apply() }
    }
}
private const val fixed=PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
@Suppress("DEPRECATION")
suspend fun refreshWidgets(c:Context,tasks:List<Task>?=null) {
    val m=AppWidgetManager.getInstance(c)
    val ids=m.getAppWidgetIds(ComponentName(c,TodayWidget::class.java))
    val manager=c.getSystemService(AlarmManager::class.java)
    val midnight=PendingIntent.getBroadcast(c,0,Intent(c,Alerts::class.java).setAction("midnight"),fixed)
    if(ids.isEmpty()) {manager.cancel(midnight);return}
    val next=LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,midnight)
    val p=c.options.first()
    val dao=AgendaDB.of(c).dao()
    val all=tasks?:dao.all()
    val events=dao.events()
    for(id in ids) {
        val o=c.widgetOptions(id)
        val data=o.content(all,events,p)
        val undo=c.widgetStore.getString("undo$id",null)?.let { json.fromJson(it,Revert::class.java) }
            ?.takeIf { !p.lock && it.after in all && events.any { e->e.key==it.event } }
        fun launch(action:String)=PendingIntent.getActivity(c,id,Intent(c,MainActivity::class.java)
            .setAction(action).putExtra("widget",id).putExtra("offset",if(o.source==1) 1 else 0)
            .putExtra("project",if(o.source==2) o.name else "").putExtra("tag",if(o.source==3) o.name else ""),fixed)
        val views=RemoteViews(c.packageName,R.layout.widget).apply {
            setInt(R.id.paper,"setColorFilter",o.paper(c))
            setInt(R.id.paper,"setImageAlpha",o.opacity*255/100)
            setTextViewText(R.id.header,if(p.lock) "OpenList" else o.title+"  ▾")
            setTextColor(R.id.header,o.accent(c))
            setTextColor(R.id.quick,o.accent(c))
            setTextColor(R.id.revert,o.accent(c))
            setTextColor(R.id.counter,o.muted(c))
            setTextColor(R.id.empty,o.muted(c))
            setTextViewText(R.id.counter,if(p.lock || undo!=null || !o.progress) "" else "${data.done}/${data.total}")
            setViewVisibility(R.id.meter,if(o.progress && !p.lock) View.VISIBLE else View.GONE)
            setProgressBar(R.id.meter,maxOf(1,data.total),data.done,false)
            setViewVisibility(R.id.revert,if(undo!=null) View.VISIBLE else View.GONE)
            if(undo!=null) setOnClickPendingIntent(R.id.revert,PendingIntent.getBroadcast(c,id,
                Intent(c,Alerts::class.java).setAction("widget").putExtra("widget",id).putExtra("undo",undo.event),fixed))
            setTextViewText(R.id.empty,when {p.lock->"Kilidi aç"; data.done>0->"Hepsi tamam";else->"Görev yok"})
            setViewVisibility(R.id.items,if(p.lock) View.GONE else View.VISIBLE)
            setViewVisibility(R.id.empty,if(p.lock) View.VISIBLE else View.GONE)
            setOnClickPendingIntent(R.id.header,launch("openlist.WIDGET"))
            setOnClickPendingIntent(R.id.empty,launch("openlist.HOME"))
            setOnClickPendingIntent(R.id.quick,launch("openlist.ADD"))
            if(!p.lock) {
                val service=Intent(c,WidgetRows::class.java).setData(Uri.parse("openlist://list/$id")).putExtra("widget",id)
                setRemoteAdapter(R.id.items,service)
                setEmptyView(R.id.items,R.id.empty)
                val mutable=if(Build.VERSION.SDK_INT>=31) PendingIntent.FLAG_MUTABLE else 0
                setPendingIntentTemplate(R.id.items,PendingIntent.getActivity(c,id,
                    Intent(c,WidgetTap::class.java).putExtra("widget",id),PendingIntent.FLAG_UPDATE_CURRENT or mutable))
            }
        }
        m.updateAppWidget(id,views)
        m.notifyAppWidgetViewDataChanged(id,R.id.items)
    }
}
