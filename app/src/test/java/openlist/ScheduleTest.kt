package com.kaansavukduran.openlist

import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate

class ScheduleTest {
    val wed = LocalDate.parse("2026-01-07")
    val weekly = Task(title="Spor", date=wed, repeat=WEEK, days=listOf(3))

    @Test fun parseTurkish() {
        val t = parse("Her çarşamba saat 19.00'da spor yap, 30 Haziran'a kadar", wed.minusDays(1))
        assertEquals("spor yap", t.title)
        assertEquals(wed, t.date)
        assertEquals("19:00", t.time)
        assertEquals(LocalDate.parse("2026-06-30"),t.until)
        assertEquals(listOf(3),t.days)
        assertEquals("Ekmek al",parse("Ekmek al yarın 08:00",wed).title)
        assertEquals(wed.plusDays(1),parse("Ekmek al yarın 08:00",wed).date)
        assertEquals("Rapor 34:95", parse("Rapor 34:95",wed).title)
    }
    @Test fun handlesLateDatesAndIntervals() {
        assertEquals(wed.plusWeeks(3),weekly.advance(wed.plusWeeks(2)).date)
        assertEquals(wed.plusWeeks(1),weekly.copy(missed=1).advance(wed.plusWeeks(2)).date)
        assertEquals(wed.plusDays(2),weekly.copy(days=listOf(3,5), step=2).advance(wed).date)
        assertEquals(wed.plusWeeks(2),weekly.copy(date=wed.plusDays(2), days=listOf(3,5), step=2).advance(wed.plusDays(2)).date)
        assertEquals(wed.plusDays(10),weekly.copy(repeat=AFTER, step=3).advance(wed.plusDays(7)).date)
        assertTrue(weekly.copy(left=1).advance(wed).done)
        assertFalse(weekly.copy(until=wed.plusWeeks(1)).advance(wed).done)
        assertTrue(weekly.copy(until=wed.plusDays(6)).advance(wed).done)
    }
    @Test fun monthBoundaries() {
        val jan = LocalDate.parse("2024-01-31")
        val feb=Task(date=jan,repeat=MONTH,anchor=31).advance(jan)
        assertEquals("2024-02-29",feb.date.toString())
        assertEquals("2024-03-31",feb.advance(feb.date!!).date.toString())
        assertEquals("2024-02-23",Task(date=jan.minusDays(5),repeat=LAST).advance(jan).date.toString())
        var leap=Task(date=feb.date,repeat=YEAR,anchor=29)
        repeat(4) { leap=leap.advance(leap.date!!) }
        assertEquals("2028-02-29",leap.date.toString())
    }
    @Test fun tenThousandTasks() {
        val tasks=List(10000) { weekly.copy(title="Çalışma $it") }
        assertEquals(10000,tasks.count { it.matches("çalışma") })
        assertEquals(1,tasks.count { it.matches("ÇALIŞMA 9999") })
    }
}

class CalendarTest {
    @Test fun actualCalendarWindows() {
        val first=LocalDate.parse("2026-01-07")
        val item=Task(date=first,repeat=WEEK,days=listOf(3,5),step=2,left=4)
        assertEquals(listOf(7,9,21,23),item.occurrences(first,first.plusYears(1)).map { it.dayOfMonth }.toList())
        assertEquals(first.plusDays(2),item.copy(missed=2).advance(first.plusDays(2),first.plusDays(2)).date)
        assertEquals(2,item.copy(until=first.plusDays(2)).occurrences(first,first.plusWeeks(3)).count())
        assertEquals(1,item.copy(repeat=AFTER).occurrences(first,first.plusYears(1)).count())
    }
    @Test fun reminderOffsetsAndSnooze() {
        val t=Task(date=LocalDate.parse("2026-01-07"),time="12:30",reminders=listOf(0,30,1440))
        val at=t.alarmTimes()
        assertEquals(1800000L,at[0]-at[1])
        assertEquals(86400000L,at[0]-at[2])
        assertTrue(t.copy(done=true).alarmTimes().isEmpty())
        assertTrue(t.copy(trash=true).alarmTimes().isEmpty())
        assertEquals(10L,t.copy(snooze=10L).alarmTimes().first())
    }
    @Test fun filtersAndCsv() {
        val today=LocalDate.now()
        val f=Filter(name="Bugün",priority=3,query="egitim",starred=true,range=1)
        val t=Task(title="=2+2",date=today,priority=3,star=true,tags="Eğitim,okul")
        assertTrue(f.applies(t,today))
        assertFalse(f.applies(t.copy(priority=1),today))
        assertTrue(csv(listOf(t)).contains("'=2+2"))
    }
}
