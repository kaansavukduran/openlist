package com.kaansavukduran.openlist

import androidx.room.*
import java.time.*
import java.time.temporal.TemporalAdjusters.*
import java.time.format.DateTimeFormatter
import java.util.*

val tr = Locale.forLanguageTag("tr-TR")
val weekdays = listOf("Pazartesi","Salı","Çarşamba","Perşembe","Cuma","Cumartesi","Pazar")
val months = (1..12).map { Month.of(it).getDisplayName(java.time.format.TextStyle.FULL,tr) }
fun LocalDate.label(pattern:String="d MMMM EEEE") = format(DateTimeFormatter.ofPattern(pattern,tr))
fun String.foldTR() = lowercase(tr).replace("ı","i").replace("ğ","g").replace("ü","u").replace("ö","o").replace("ş","s").replace("ç","c")

const val ONCE=0
const val DAY=1
const val WEEK=2
const val MONTH=3
const val LAST=4
const val YEAR=5
const val AFTER=6
const val MONTH_END=7
val frequencies=listOf("Tek sefer","Günlük","Haftalık","Aylık","Ayın son haftası","Yıllık","Tamamladıktan sonra","Ayın son günü")
val priorities=listOf("Normal","Düşük","Orta","Yüksek")

data class Part(val title:String, val done:Boolean=false)
data class FileRef(val file:String,val title:String,val mime:String)
@Entity
data class Task(
    @PrimaryKey val id:String=UUID.randomUUID().toString(),
    val title:String="", val note:String="", val parts:List<Part> = emptyList(),
    val date:LocalDate?=null, val time:String="", val duration:Int=0, val deadline:LocalDate?=null,
    val repeat:Int=0, val step:Int=1, val days:List<Int> = emptyList(), val until:LocalDate?=null,
    val left:Int=0, val anchor:Int=0, val missed:Int=0,
    val reminders:List<Int> = emptyList(), val snooze:Long=0, val project:String="",
    val section:String="", val tags:String="", val priority:Int=0, val star:Boolean=false,
    val files:List<FileRef> = emptyList(), val done:Boolean=false, val trash:Boolean=false,
    val archived:Boolean=false, val template:Boolean=false, val position:Long=System.currentTimeMillis(),
    val plan:Plan?=null
) {
    fun active() = !done && !trash && !archived && !template
    fun labels() = tags.split(',', '#',' ').map { it.trim() }.filter { it.isNotBlank() }.distinct()
    fun matches(query:String) = query.isBlank() || listOf(title,note,project,section,tags).any { it.foldTR().contains(query.trim().foldTR()) }
    fun summary():String = when(repeat) {
        DAY -> if(step==1) "Her gün" else "$step günde bir"
        WEEK -> (if(step==1) "Her hafta" else "$step haftada bir") + " · " + days.sorted().joinToString(", ") { weekdays[it-1].take(3) }
        MONTH -> (if(step==1) "Her ay" else "$step ayda bir") + " · "+(anchor.takeIf { it>0 }?:date?.dayOfMonth?:"")
        LAST -> "Ayın son "+(date?.let { weekdays[it.dayOfWeek.value-1] }?:"")
        MONTH_END -> "Ayın son günü"
        YEAR -> if(step==1) "Her yıl" else "$step yılda bir"
        AFTER -> "Tamamlandıktan $step gün sonra"
        else -> ""
    }
    fun next(from:LocalDate, finished:LocalDate):LocalDate {
        val k=step.toLong().coerceAtLeast(1)
        return when(repeat) {
            WEEK -> {
                val d=from.dayOfWeek.value
                val selected=days.ifEmpty { listOf(d) }
                val delta=selected.filter { it>d }.minOrNull()?.let { (it-d).toLong() } ?: (7*k-d+selected.min())
                from.plusDays(delta)
            }
            MONTH,YEAR -> {
                val first=from.withDayOfMonth(1).plusMonths(if(repeat==YEAR) 12*k else k)
                first.withDayOfMonth(minOf(first.lengthOfMonth(),anchor.takeIf { it>0 }?:from.dayOfMonth))
            }
            MONTH_END -> from.plusMonths(k).with(lastDayOfMonth())
            LAST -> from.plusMonths(k).with(lastInMonth(from.dayOfWeek))
            AFTER -> finished.plusDays(k)
            else -> from.plusDays(k)
        }
    }
    // remaining count includes the active occurrence. Zero means unlimited.
    fun advance(today:LocalDate, skipBefore:LocalDate=today.plusDays(1)):Task {
        val end=copy(done=true,snooze=0)
        if(repeat==ONCE || date==null) return end
        var d:LocalDate=date
        var count=left
        do {
            if(count==1) return end
            if(count>0) count--
            d=next(d,today)
            if(until!=null && d>until) return end
        } while((missed!=1 && d<skipBefore && repeat!=AFTER) || d in rules.omitted)
        return copy(date=d,left=count,plan=plan?.copy(omitted=rules.omitted.filter { it>d }),snooze=0,parts=parts.map { it.copy(done=false) })
    }
    fun align():Task {
        if(repeat==ONCE || date==null) return copy(repeat=0,days=emptyList(),step=1,until=null,anchor=0,left=0)
        val selected=if(repeat==WEEK) days.ifEmpty { listOf(date.dayOfWeek.value) }.sorted() else emptyList()
        val first=when(repeat) {
            WEEK -> (0..6).map { date.plusDays(it.toLong()) }.first { it.dayOfWeek.value in selected }
            MONTH_END -> date.with(lastDayOfMonth())
            LAST -> date.with(lastInMonth(date.dayOfWeek))
            else -> date
        }
        return copy(date=first,days=selected,anchor=anchor.takeIf { it>0 }?:date.dayOfMonth)
    }
    fun occurrences(start:LocalDate,end:LocalDate) = rawDates(start,end).filterNot { it in rules.omitted }
    fun rawDates(start:LocalDate,end:LocalDate):Sequence<LocalDate> = sequence {
        var current=date?:return@sequence
        var count=left
        while(current<=end && (until==null || current<=until)) {
            if(current>=start) yield(current)
            if(repeat==ONCE || repeat==AFTER || count==1) break
            if(count>0) count--
            current=next(current,current)
        }
    }
}

fun parse(input:String,today:LocalDate=LocalDate.now()):Task {
    var s=input.trim()
    var t=Task(title=s)
    fun consume(pattern:String, accept:(MatchResult)->Boolean) {
        val m=Regex(pattern).find(s.foldTR())?:return
        if(accept(m)) s=s.removeRange(m.range).trim().trim(',').replace(Regex("\\s+")," ")
    }
    val names=months.joinToString("|"){it.foldTR()}
    val days=weekdays.joinToString("|"){it.foldTR()}
    consume("""\b([1-9]|[12]\d|3[01]) ($names)(?: (\d{4}))?['’]?[ayen]* kadar\b""") { m->
        val values=m.groupValues
        val month=months.indexOfFirst { it.foldTR()==values[2] }+1
        var d=runCatching { LocalDate.of(values[3].toIntOrNull()?:today.year,month,values[1].toInt()) }.getOrNull()?:return@consume false
        if(d<today && values[3].isEmpty()) d=d.plusYears(1)
        t=t.copy(until=d)
        true
    }
    consume("""\b(?:saat\s+)?([01]?\d|2[0-3])[:.]([0-5]\d)(?:['’]?[dt][ae])?\b""") {
        t=t.copy(time=it.groupValues[1].padStart(2,'0')+":"+it.groupValues[2])
        true
    }
    consume("""\b(bugun|yarin|obur gun)\b""") {
        t=t.copy(date=today.plusDays(when(it.value) { "bugun"->0L; "yarin"->1L; else->2L }))
        true
    }
    consume("""\b(her )?($days)\b""") {
        val n=weekdays.indexOfFirst { d->d.foldTR()==it.groupValues[2] }+1
        val d=today.with(nextOrSame(DayOfWeek.of(n)))
        t=t.copy(date=d,repeat=if(it.groupValues[1].isEmpty()) ONCE else WEEK,days=listOf(n))
        true
    }
    consume("""\bher (?:(\d{1,3}) )?(gun|hafta|ay|yil)(?:da bir|de bir)?\b""") {
        val freq=when(it.groupValues[2]) { "gun"->DAY; "hafta"->WEEK; "ay"->MONTH; else->YEAR }
        t=t.copy(repeat=freq,step=it.groupValues[1].toIntOrNull()?.coerceAtLeast(1)?:1,date=t.date?:today)
        true
    }
    if(t.time.isNotEmpty() && t.date==null) t=t.copy(date=today)
    if(t.repeat==ONCE && t.until!=null) t=t.copy(deadline=t.until,until=null)
    return if(s.isBlank()) Task(title=input) else t.copy(title=s).align()
}
