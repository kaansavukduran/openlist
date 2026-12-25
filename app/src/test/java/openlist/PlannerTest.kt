package com.kaansavukduran.openlist

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class PlannerTest {
    private val mon=LocalDate.parse("2026-02-02")
    private val wed=mon.plusDays(2)
    private val base=Task(title="A",date=mon,time="11:00",repeat=WEEK,days=listOf(1,3,5),left=10)
    private val end=mon.plusYears(1)
    private fun List<Task>.dates()=flatMap { it.occurrences(mon,end).toList() }.sorted()

    @Test fun weekdayChangePreservesEarlierAndOtherDays() {
        for(step in 1..3) for(count in 1..13) {
            val t=base.copy(step=step,left=count)
            val dates=t.occurrences(mon,end).toList()
            for(d in dates) {
                val split=t.revise(d,t.at(d).copy(time="08:30"),Scope.WEEKDAY)
                assertEquals(dates,split.dates())
                assertEquals(split.size,split.map { it.id }.distinct().size)
                for(x in dates) {
                    val row=split.single { it.occurrences(x,x).any() }
                    assertEquals(if(x>=d && x.dayOfWeek==d.dayOfWeek) "08:30" else "11:00",row.time)
                }
            }
        }
    }
    @Test fun exceptionsAndInclusiveEnd() {
        val t=base.copy(left=0,until=wed.plusWeeks(2))
        val edit=t.revise(wed,t.at(wed).copy(time="19:00"),Scope.SINGLE)
        assertEquals(listOf(t).dates(),edit.dates())
        assertEquals(t.until,edit.dates().last())
        assertEquals(mon.plusDays(4),edit.first().advance(mon).date)
        assertEquals(1,edit.count { it.time=="19:00" })
        val skipped=t.skip(wed)
        assertTrue(skipped.occurrences(wed,wed).none())
        assertFalse(skipped.advance(mon).rules.omitted.contains(wed))
        assertEquals(28,base.copy(repeat=MONTH_END).align().date!!.dayOfMonth)
    }
    @Test fun ranksAndWidget() {
        val tasks=(0..99).map { base.copy(id="t$it",title="Task $it").ranked(mon,99-it).ranked(wed,it) }
        val sorted=tasks.map { Entry(it,wed) }.ordered(3)
        assertEquals("Task 0",sorted.first().task.title)
        val p=Prefs(sort=3)
        val o=WidgetOptions()
        val widget=o.content(tasks,emptyList(),p,mon)
        assertEquals(100,widget.total)
        assertEquals("Task 99",widget.lines.first().title)
        assertEquals(0,o.content(tasks,emptyList(),p.copy(lock=true),mon).lines.size)
        assertEquals(100,o.copy(source=1).content(tasks,emptyList(),p,wed.minusDays(1)).total)
        assertEquals(0,o.copy(source=2,name="Test").content(tasks,emptyList(),p,mon).total)
        val copy=base.weeklyCopy(wed,0,wed)
        assertNotEquals(base.id,copy.id)
        assertEquals(listOf(wed),listOf(copy).dates())
    }
}
