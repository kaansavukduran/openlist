package com.kaansavukduran.openlist

import java.time.LocalDate
import java.util.UUID

// Weekday positions belong to the series, not to a localized label or title.
data class Plan(
    val program:Boolean=false,
    val ranks:Map<Int,Long> = emptyMap(),
    val omitted:List<LocalDate> = emptyList()
)
val Task.rules get()=plan?:Plan()
fun Task.rank(day:LocalDate?)=rules.ranks[day?.dayOfWeek?.value]?:position
fun Task.ranked(day:LocalDate,index:Int)=copy(plan=rules.copy(ranks=rules.ranks+(day.dayOfWeek.value to index.toLong())))
fun Task.description()=summary()+when {
    repeat==ONCE -> ""
    until!=null -> " · "+until.label("d MMM yy")+" dahil"
    left>0 -> " · $left kez"
    else -> ""
}

fun List<Entry>.ordered(sort:Int):List<Entry> = when(sort) {
    1->sortedByDescending { it.task.priority }
    2->sortedBy { it.task.title.foldTR() }
    3->sortedBy { it.task.rank(it.day) }
    else->sortedWith(compareBy<Entry> { it.day?:LocalDate.MAX }.thenBy { it.task.time.ifEmpty { "99:00" } }.thenByDescending { it.task.priority })
}

fun Task.skip(day:LocalDate):Task {
    require(occurrences(day,day).any())
    if(day!=date) return copy(plan=rules.copy(omitted=(rules.omitted+day).distinct()))
    val next=copy(missed=1).advance(day).copy(missed=missed)
    return if(next.done) next.copy(done=false,archived=true) else next
}

fun Task.at(day:LocalDate):Task = if(date==day) this else
    copy(date=day,parts=parts.map { it.copy(done=false) },snooze=0,
        left=if(left==0) 0 else left-rawDates(date!!,day).count()+1)

enum class Scope { SINGLE, WEEKDAY, FOLLOWING, SERIES }

fun Task.canSplitDay() = repeat==WEEK || (repeat==DAY && step==1)

// Split only at the selected date. Earlier open occurrences keep their original
// identity. Finite counts include skipped slots and must not be reset by a split.
fun Task.revise(day:LocalDate,edited:Task,scope:Scope):List<Task> {
    require(occurrences(day,day).any())
    val start=at(day)
    val rest=rules.copy(omitted=rules.omitted.filter { it>=day })
    if(scope==Scope.SINGLE) {
        val single=edited.copy(id=UUID.randomUUID().toString(),repeat=ONCE,
            plan=Plan(ranks=rules.ranks)).align()
        return listOf(skip(day),single)
    }
    if(scope==Scope.SERIES) {
        val series=if(edited.date==day) edited.copy(date=date,anchor=anchor) else edited
        return listOf(series.copy(id=id,left=if(edited.left==start.left) left else edited.left).align().withoutSkippedHead())
    }
    val result=mutableListOf<Task>()
    if(day!=date) result.add(copy(until=day.minusDays(1),left=0,plan=rules.copy(program=false)))
    val newId=if(result.isEmpty()) id else UUID.randomUUID().toString()
    if(scope==Scope.FOLLOWING) {
        result.add(edited.copy(id=newId,plan=rest).withoutSkippedHead())
        return result
    }
    require(canSplitDay())
    val weekday=day.dayOfWeek.value
    val others=(if(repeat==DAY) (1..7).toList() else days)-weekday
    val slots=if(start.left==0) emptyList() else start.rawDates(day,LocalDate.MAX).toList()
    val mine=slots.count { it.dayOfWeek.value==weekday }
    result.add(edited.copy(id=newId,repeat=WEEK,days=listOf(weekday),left=mine,plan=rest).align())
    if(others.isNotEmpty() && (slots.isEmpty() || mine<slots.size)) {
        val first=start.next(day,day)
        val remaining=start.copy(id=UUID.randomUUID().toString(),date=first,repeat=WEEK,days=others,
            plan=rest,left=slots.size-mine,snooze=0,parts=parts.map { it.copy(done=false) })
        if((until==null || first<=until) && first.dayOfWeek.value in others) {
            val valid=remaining.withoutSkippedHead()
            if(!valid.archived) result.add(valid)
        }
    }
    return result
}

fun Task.withoutSkippedHead():Task = if(date!=null && date in rules.omitted) {
    val next=copy(missed=1).advance(date).copy(missed=missed)
    if(next.done) next.copy(archived=true,done=false) else next
} else this

fun Task.weeklyCopy(target:LocalDate,rank:Int,end:LocalDate?):Task =
    copy(id=UUID.randomUUID().toString(),date=target,days=listOf(target.dayOfWeek.value),
        repeat=WEEK,step=1,left=0,until=end,anchor=0,snooze=0,plan=Plan(program=true),
        parts=parts.map { it.copy(done=false) },position=System.currentTimeMillis()+rank)
        .align().ranked(target,rank)

fun LocalDate.nextWeekday(n:Int)=plusDays(((n-dayOfWeek.value+7)%7).toLong())

val weekdayPlural=listOf("pazartesiler","salılar","çarşambalar","perşembeler","cumalar","cumartesiler","pazarlar")
