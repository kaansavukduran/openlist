package com.kaansavukduran.openlist

import android.annotation.SuppressLint
import android.app.*
import android.appwidget.*
import android.content.*
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.room.withTransaction
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.*
import java.util.concurrent.TimeUnit

private const val FLAGS=PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
private val scheduleLock=Mutex()
fun Context.exact():Boolean = Build.VERSION.SDK_INT<31 || getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
fun Context.allowed():Boolean = getSystemService(NotificationManager::class.java).areNotificationsEnabled()
fun Task.alarmTimes():List<Long> {
    if(!active()) return emptyList()
    val times=mutableListOf<Long>()
    if(snooze>0) times.add(snooze)
    if(date!=null && time.isNotBlank()) {
        val whenDue=date.atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        times.addAll(reminders.map { whenDue-it*60000L })
    }
    return times
}
private fun Context.launch(action:String="",id:String="")=PendingIntent.getActivity(this,(action+id).hashCode(),
    Intent(this,MainActivity::class.java).setAction(action).putExtra("open",id),FLAGS)

@SuppressLint("ScheduleExactAlarm")
suspend fun reschedule(c:Context) = scheduleLock.withLock {
    val tasks=AgendaDB.of(c).dao().all()
    val now=System.currentTimeMillis()
    val next=tasks.asSequence().flatMap { it.alarmTimes() }.filter { it>now }.minOrNull()
    val manager=c.getSystemService(AlarmManager::class.java)
    val alarm=PendingIntent.getBroadcast(c,0,Intent(c,Alerts::class.java).setAction("alert").putExtra("at",next?:0L),FLAGS)
    manager.cancel(alarm)
    if(next!=null) {
        if(c.exact()) {
            try { manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,alarm) }
            catch(_:SecurityException) { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,alarm) }
        } else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,alarm)
    }
    refreshWidgets(c,tasks)
}

class Alerts:BroadcastReceiver() {
    override fun onReceive(c:Context,intent:Intent) {
        val pending=goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db=AgendaDB.of(c)
                val dao=db.dao()
                val nm=c.getSystemService(NotificationManager::class.java)
                val prefs=c.options.first()
                when(intent.action) {
                    "finish","later" -> {
                        val id=intent.getStringExtra("id")?:return@launch
                        db.withTransaction {
                            val t=dao.get(id)?:return@withTransaction
                            if(!t.active()) return@withTransaction
                            val done=intent.action=="finish"
                            val next=if(done) t.advance(LocalDate.now()) else t.copy(snooze=System.currentTimeMillis()+600000)
                            dao.put(listOf(next))
                            dao.log(listOf(Event(taskId=id,title=t.title,action=if(done) FINISH else "Ertelendi")))
                        }
                        nm.cancel(id.hashCode())
                    }
                    "alert" -> {
                        val since=intent.getLongExtra("at",0L)
                        val now=System.currentTimeMillis()
                        nm.createNotificationChannel(NotificationChannel("tasks","Görevler",NotificationManager.IMPORTANCE_HIGH))
                        if(c.allowed()) for(t in dao.all().filter { it.alarmTimes().any { at->at in since..now } }) {
                            fun action(type:String)=PendingIntent.getBroadcast(c,t.id.hashCode(),Intent(c,Alerts::class.java)
                                .setAction(type).putExtra("id",t.id),FLAGS)
                            val n=NotificationCompat.Builder(c,"tasks").setSmallIcon(R.drawable.check)
                                .setContentTitle(if(prefs.lock) "OpenList" else t.title)
                                .setContentText(if(prefs.lock) "Görev hatırlatıcısı" else "Görev saati · "+t.time)
                                .setContentIntent(c.launch("view",t.id)).setAutoCancel(true)
                            if(!prefs.lock) n.addAction(0,"Tamamla",action("finish")).addAction(0,"10 dk ertele",action("later"))
                            try { nm.notify(t.id.hashCode(),n.build()) } catch(_:SecurityException) { break }
                        }
                    }
                }
                reschedule(c)
            } finally { pending.finish() }
        }
    }
}
class TodayWidget:AppWidgetProvider() {
    override fun onUpdate(c:Context,m:AppWidgetManager,ids:IntArray) {
        val pending=goAsync()
        CoroutineScope(Dispatchers.IO).launch { try { refreshWidgets(c) } finally { pending.finish() } }
    }
}
suspend fun refreshWidgets(c:Context,tasks:List<Task>?=null) {
    val m=AppWidgetManager.getInstance(c)
    val component=ComponentName(c,TodayWidget::class.java)
    if(m.getAppWidgetIds(component).isEmpty()) return
    val today=LocalDate.now()
    val locked=c.options.first().lock
    val items=(tasks?:AgendaDB.of(c).dao().all()).filter { it.active() && it.date!=null && it.date<=today }.sortedBy { it.time }
    val views=RemoteViews(c.packageName,R.layout.widget).apply {
        setTextViewText(R.id.header,if(locked) "OpenList" else "Bugün  ·  "+items.size)
        setTextViewText(R.id.items,if(locked) "Kilidi aç" else items.take(8).joinToString("\n") { "○  "+it.time+"  "+it.title }.ifEmpty { "Bugün boş" })
        setOnClickPendingIntent(R.id.widget,c.launch())
        setOnClickPendingIntent(R.id.quick,c.launch("openlist.ADD"))
    }
    m.updateAppWidget(component,views)
}
fun backupSchedule(c:Context,enable:Boolean) {
    val wm=WorkManager.getInstance(c)
    if(enable) wm.enqueueUniquePeriodicWork("backup",ExistingPeriodicWorkPolicy.KEEP,
        PeriodicWorkRequestBuilder<AutoBackup>(24,TimeUnit.HOURS).build())
    else wm.cancelUniqueWork("backup")
}
fun Context.backups() = filesDir.listFiles()?.filter { it.name.startsWith("Yedek-") && it.extension=="zip" }?.sortedByDescending { it.name }.orEmpty()
class AutoBackup(val ctx:Context,params:WorkerParameters):CoroutineWorker(ctx,params) {
    override suspend fun doWork() = withContext(Dispatchers.IO) {
        try {
            val tmp=File(ctx.filesDir,"copy.tmp")
            ctx.export(tmp.outputStream())
            check(tmp.renameTo(File(ctx.filesDir,"Yedek-"+LocalDate.now()+".zip")))
            ctx.backups().drop(7).forEach { it.delete() }
            Result.success()
        } catch(_:Exception) { Result.retry() }
    }
}
