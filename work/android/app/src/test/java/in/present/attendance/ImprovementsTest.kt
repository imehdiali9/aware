package `in`.present.attendance

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class ImprovementsTest {
    private val monday=LocalDate.of(2026,11,2)
    private val period=Period("p","s","09:00",1,"2026-11-02",everyWeeks=2)
    private val data=AppData(profile=Profile("Alex","CUSAT","IT",year="2023"),subjects=listOf(Subject("s","Math",courseCode="MA1")),periods=listOf(period),semesterDates=SemesterDates("2026-11-02","2026-11-30"))

    @Test fun alternatingWeeksAndConflictsRespectAnchor() {
        assertEquals(1,periodsOn(data,monday).size)
        assertTrue(periodsOn(data,monday.plusWeeks(1)).isEmpty())
        assertEquals(1,periodsOn(data,monday.plusWeeks(2)).size)
        assertFalse(overlaps(period,period.copy(id="q",start="2026-11-09")))
        assertTrue(overlaps(period,period.copy(id="q",start="2026-11-16")))
        assertTrue(overlaps(period,period.copy(id="q",everyWeeks=1)))
        assertEquals(data,decode(encode(data)))
    }

    @Test fun overviewExcludesOffDaysAndDistinguishesUnmarked() {
        val d=data.copy(periods=listOf(period.copy(everyWeeks=1)),daysOff=mapOf("2026-11-16" to "Strike"),entries=listOf(Entry("2026-11-02/p","s","2026-11-02","cancelled")))
        val result=semesterOverview(d,monday.plusWeeks(1))
        assertEquals(mapOf(monday.plusWeeks(1) to 1),result.unmarked)
        assertEquals(mapOf("s" to 2),result.remaining)
        assertFalse(semesterOverview(d.copy(semesterDates=SemesterDates())).bounded)
    }

    @Test fun importReviewsNamesCodesAndConflictsWithoutMutatingData() {
        val header="day,subject,time,minutes,repeat,start\n"
        val valid=reviewTimetable(header+"Mon,MA1,09:00,60,fortnightly,2026-11-09",data)
        assertTrue(valid.errors.toString(),valid.errors.isEmpty())
        assertEquals(2,valid.periods.single().everyWeeks)
        assertTrue(reviewTimetable(header+"Mon,Math,09:00,60,weekly,2026-11-02",data).errors.isNotEmpty())
        assertTrue(reviewTimetable(header+"Tue,Unknown,09:00,60,weekly,",data).errors.isNotEmpty())
        assertTrue(reviewTimetable(header+"Tue,MA1,09:00,60,weekly,\nTue,MA1,09:00,60,weekly,",data).errors.isNotEmpty())
        assertEquals(1,data.periods.size)
        assertEquals(listOf(listOf("A, B","a\"b")),csvRows("\"A, B\",\"a\"\"b\""))
    }

    @Test fun undoRestoresSnapshotButCannotOverwriteLaterChanges() {
        val changed=data.copy(periods=emptyList())
        val edit=ReversibleEdit(data,changed,"Timetable updated")
        assertEquals(data,recoverEdit(changed,edit))
        assertTrue(runCatching{recoverEdit(changed.copy(target=80),edit)}.isFailure)
        assertEquals("Timetable updated",importantEdit(data,changed))
    }

    @Test fun preferredReminderNeverPrecedesLastClass() {
        assertEquals(monday.atTime(10,10),reminderForDay(data,monday,"08:00")!!.at)
        assertEquals(monday.atTime(18,0),reminderForDay(data,monday,"18:00")!!.at)
        assertNull(reminderForDay(data,monday.plusWeeks(1),"18:00"))
        assertNull(reminderForDay(data.copy(daysOff=mapOf(monday.toString() to "Strike")),monday,"18:00"))
    }
}
