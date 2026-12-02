package `in`.present.attendance

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class SyllabusTest {
    @Test fun onboardingBackThenSemesterChangeReplacesTheActiveCourseList() {
        val catalog=Syllabus.load(InstrumentationRegistry.getInstrumentation().targetContext)
        val first=Profile("Alex","CUSAT","Information Technology","B.Tech","2023","1","2023")
        val draft=withSemesterSubjects(AppData(),first,catalog).copy(profile=null)
        val next=withSemesterSubjects(draft,first.copy(semester="2"),catalog).copy(profile=null)
        val expected=catalog.single{it.department==first.department && it.scheme==first.scheme}.courses.filter{it.semester=="2" && it.kind=="Core"}
        assertEquals(expected.map{it.name}.toSet(),next.subjects.map{it.name}.toSet())
        assertEquals(expected.map{it.code}.toSet(),next.subjects.map{it.courseCode}.toSet())
        assertEquals(next.subjects,withSemesterSubjects(next,first.copy(semester="2"),catalog).subjects)
    }
    @Test fun legacyNamesAcquireProvenanceWithoutGuessingRenamedSubjects() {
        val p=Profile("Alex","CUSAT","Information Technology","B.Tech","2023","3","2023")
        val data=AppData(profile=p,curriculumKey=p.curriculumKey(),subjects=listOf(Subject("db","Database Management Systems",8,10,source="legacy"),Subject("changed","IAD",source="legacy"),Subject("custom","Database Management Systems")))
        val migrated=identifySyllabusSubjects(data,Syllabus.load(InstrumentationRegistry.getInstrumentation().targetContext))
        assertEquals("syllabus",migrated.subjects[0].source)
        assertTrue(migrated.subjects[0].courseCode.isNotBlank())
        assertEquals("db",migrated.subjects[0].id)
        assertEquals(8,migrated.subjects[0].attended)
        assertEquals("custom",migrated.subjects[1].source)
        assertEquals("IAD",migrated.subjects[1].name)
        assertEquals("custom",migrated.subjects[2].source)
        assertEquals(migrated,decode(encode(migrated)))
    }
    @Test fun semesterDatesFollowTheSemesterAndSurviveBackup() {
        val catalog=Syllabus.load(InstrumentationRegistry.getInstrumentation().targetContext)
        val p=Profile("Alex","CUSAT","Information Technology","B.Tech","2023","3","2023")
        val dates=SemesterDates("2026-07-01","2026-11-30")
        val initial=withSemesterSubjects(AppData(),p,catalog).copy(semesterDates=dates)
        assertTrue(initial.subjects.all{it.source=="syllabus" && it.courseCode.isNotEmpty()})
        assertEquals(dates,withSemesterSubjects(initial,p.copy(name="Updated"),catalog).semesterDates)
        val next=withSemesterSubjects(initial,p.copy(semester="4"),catalog)
        assertEquals(SemesterDates(),next.semesterDates)
        val restored=withSemesterSubjects(decode(encode(next)),p,catalog)
        assertEquals(dates,restored.semesterDates)
        assertEquals(initial.subjects,restored.subjects)
        val empty=AppData(profile=p,curriculumKey=p.curriculumKey(),semesterDates=dates)
        assertEquals(dates,withSemesterSubjects(withSemesterSubjects(empty,p.copy(semester="4"),catalog),p,catalog).semesterDates)
    }
    @Test fun invalidAndLegacySemesterDateBackupsAreHandled() {
        val data=AppData(semesterDates=SemesterDates("2026-11-02","2026-11-06"))
        assertEquals(data,decode(encode(data)))
        assertTrue(runCatching{decode(encode(data.copy(semesterDates=SemesterDates("2026-11-06","2026-11-02"))))}.isFailure)
        assertTrue(runCatching{decode(encode(data.copy(semesterDates=SemesterDates("2026-02-30","2026-11-02"))))}.isFailure)
        assertTrue(runCatching{decode(encode(data.copy(semesterDates=SemesterDates("2026-11-02",""))))}.isFailure)
        val old=org.json.JSONObject(encode(data));old.remove("semesterDates")
        assertEquals(SemesterDates(),decode(old.toString()).semesterDates)
    }
    @Test fun catalogCoversBothSchemesAndSeparatesOptionalCourses() {
        val catalog=Syllabus.load(InstrumentationRegistry.getInstrumentation().targetContext)
        assertEquals(14,catalog.size)
        catalog.forEach { c ->
            assertEquals((1..8).map { it.toString() }.toSet(),c.courses.map { it.semester }.toSet())
            assertEquals(c.courses.size,c.courses.map { it.code }.distinct().size)
            c.courses.forEach { assertTrue(it.name.length in 3..160) }
        }
        val it=catalog.single { it.scheme=="2023" && it.department=="Information Technology" }
        assertEquals(10,it.courses.count { it.semester=="1" })
        assertTrue(it.courses.any { it.semester=="3" && it.name=="Database Management Systems" && it.kind=="Core" })
        assertTrue(it.courses.any { it.name=="Computational Thinking" && it.kind=="Honours" })
        assertTrue(it.courses.any { it.name=="Augmented Reality" && it.kind=="Elective" })
    }
    @Test fun oldBackupsAndNewSchemeKeepAttendance() {
        val data=AppData(profile=Profile("Alex","CUSAT","Information Technology","B.Tech","2023","3","2023"),subjects=listOf(Subject("db","Database Management Systems",8,10)))
        assertEquals(data,decode(encode(data)))
        val old=org.json.JSONObject(encode(data));old.getJSONObject("profile").remove("scheme")
        assertEquals("",decode(old.toString()).profile!!.scheme)
        assertEquals(Totals(8,10),totals(decode(old.toString())))
    }

    @Test fun automaticSemesterSubjectsAreIdempotentAndKeepRecords() {
        val catalog=Syllabus.load(InstrumentationRegistry.getInstrumentation().targetContext)
        val p=Profile("Alex","CUSAT","Information Technology","B.Tech","2023","3","2023")
        val initial=AppData(subjects=listOf(Subject("db","Database Management Systems",8,10)),daysOff=mapOf("2026-11-04" to "Strike"))
        val filled=withSemesterSubjects(initial,p,catalog)
        assertEquals(8,filled.subjects.size)
        assertEquals(initial.subjects.first(),filled.subjects.first())
        assertEquals(filled,withSemesterSubjects(filled,p,catalog))
        assertEquals(filled,decode(encode(filled)))
        val next=withSemesterSubjects(filled,p.copy(semester="4"),catalog)
        assertTrue(next.subjects.any { it.name=="Operating Systems" })
        assertFalse(next.subjects.any { it.name=="Database Management Systems" })
        assertEquals(Totals(0,0),totals(next))
        val restored=withSemesterSubjects(decode(encode(next)),p,catalog)
        assertEquals(initial.subjects.first(),restored.subjects.first())
        assertEquals(Totals(8,10),totals(restored))
        val legacy=filled.copy(subjects=filled.subjects+Subject("os","Operating Systems",3,4),curriculumKey="")
        val repaired=withSemesterSubjects(legacy,p.copy(semester="4"),catalog)
        assertFalse(repaired.subjects.any { it.name=="Database Management Systems" })
        assertEquals(Totals(3,4),totals(repaired))
        assertEquals(Totals(8,10),totals(withSemesterSubjects(repaired,p,catalog)))
    }
}
