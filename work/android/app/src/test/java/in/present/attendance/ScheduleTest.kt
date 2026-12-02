package `in`.present.attendance

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ScheduleTest {
    private val date=LocalDate.of(2026,11,2)
    private val first=Period("p1","s","09:00",1,"2026-01-01")
    private val data=AppData(profile=Profile("Alex","CUSAT","IT",year="2023"),subjects=listOf(Subject("s","Math")),periods=listOf(first,first.copy(id="p2",time="10:00"),first.copy(id="p3",time="11:00")))

    @Test fun semesterBoundsAreInclusiveAndPreserveExistingHistory() {
        val bounded=data.copy(semesterDates=SemesterDates("2026-11-02","2026-11-02"))
        assertEquals(3,periodsOn(bounded,date).size)
        assertTrue(periodsOn(bounded,date.minusWeeks(1)).isEmpty())
        assertTrue(periodsOn(bounded,date.plusWeeks(1)).isEmpty())
        assertNotNull(reminderForDay(bounded,date))
        assertNull(reminderForDay(bounded,date.plusWeeks(1)))
        assertNull(nextReminder(bounded,date.plusDays(1).atStartOfDay()))
        assertTrue(runCatching{copySchedule(bounded,listOf(first),setOf(2),date.plusDays(1))}.isFailure)
        val outside=date.minusWeeks(1)
        assertTrue(runCatching{mark(bounded,first,outside,"present")}.isFailure)
        val recorded=mark(data,first,outside,"present").copy(semesterDates=bounded.semesterDates)
        assertEquals(Totals(1,1),totals(recorded))
        assertEquals(1,dayPeriods(recorded,outside).size)
        assertEquals("absent",mark(recorded,first,outside,"absent").entries.single().status)
    }

    @Test fun bulkPreservesExistingMarksAndUndoPreservesLaterCorrections() {
        val original=data.copy(entries=listOf(Entry("$date/p1","s","$date","absent")))
        val added=markUnmarkedPresent(original,date)
        assertEquals(listOf("$date/p2","$date/p3"),added.map { it.key })
        val marked=original.copy(entries=original.entries+added)
        assertTrue(markUnmarkedPresent(marked,date).isEmpty())
        val corrected=mark(marked,data.periods[1],date,"cancelled")
        assertEquals(listOf("absent","cancelled"),undoBulkMark(corrected,added).entries.map { it.status })
        assertEquals(original,undoBulkMark(marked,added))
        val switched=original.copy(curriculumKey="new",archives=listOf(SemesterArchive("old",marked.subjects,marked.periods,marked.entries)))
        val undoneArchive=undoBulkMark(switched,added,"old")
        assertEquals(original.entries,undoneArchive.archives.single().entries)
        assertEquals(original.entries,undoneArchive.entries)
    }
    @Test fun futureAndDaysOffCannotBeBulkMarked() {
        assertTrue(runCatching { markUnmarkedPresent(data,LocalDate.now().plusDays(1)) }.isFailure)
        assertTrue(runCatching { markUnmarkedPresent(data.copy(daysOff=mapOf("$date" to "Strike")),date) }.isFailure)
    }
    @Test fun doublePeriodCreatesDistinctIndependentlyMarkableRecords() {
        val pair=consecutivePeriods(first.copy(minutes=50),2)
        assertEquals(listOf("09:00","09:50"),pair.map { it.time })
        assertEquals(2,pair.map{it.id}.distinct().size)
        val marked=mark(mark(data.copy(periods=pair),pair[0],date,"present"),pair[1],date,"absent")
        assertEquals(Totals(1,2),totals(marked))
        assertTrue(runCatching { consecutivePeriods(first.copy(time="23:00"),2) }.isFailure)
    }
    @Test fun copyMultipleDaysPreservesSourceAndRejectsOverlappingDestination() {
        val copies=copySchedule(data,data.periods,setOf(2,4),date)
        assertEquals(6,copies.size)
        assertEquals(6,copies.map{it.id}.distinct().size)
        assertTrue(copies.none { c -> data.periods.any { it.id==c.id } })
        assertTrue(copies.all{it.start==date.toString()})
        assertTrue(runCatching { copySchedule(data,data.periods,setOf(1),date) }.isFailure)
        assertTrue(overlaps(first,first.copy(id="overlap",time="09:30")))
        assertFalse(overlaps(first,first.copy(id="adjacent",time="10:00")))
    }
    @Test fun historyRetainsRemovedAndRescheduledPeriodMarks() {
        val marked=mark(data,first,date,"present")
        val removed=marked.copy(periods=emptyList())
        assertEquals("09:00",dayPeriods(removed,date).single().time)
        assertEquals(Totals(1,1),totals(removed))
        assertEquals("absent",mark(removed,dayPeriods(removed,date).single(),date,"absent").entries.single().status)
    }
    @Test fun remindersUseLastEndTimeAndSkipOffDaysAndCompletedDays() {
        assertEquals(LocalDateTime.of(2026,11,2,12,10),reminderForDay(data,date)!!.at)
        assertEquals(3,reminderForDay(data,date)!!.unmarked)
        assertNull(reminderForDay(data.copy(daysOff=mapOf("$date" to "Strike")),date))
        assertNull(reminderForDay(data,date.plusDays(5)))
        val completed=data.copy(entries=markUnmarkedPresent(data,date))
        assertNull(reminderForDay(completed,date))
        assertEquals(date.plusWeeks(1),nextReminder(data,date.atTime(13,0),date.toString())!!.date)
        assertEquals(date.atTime(13,0,5),nextReminder(data,date.atTime(13,0))!!.at)
    }
}
