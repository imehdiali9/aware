package `in`.present.attendance

import kotlin.math.ceil
import kotlin.math.floor
import java.time.LocalDate
import java.util.UUID

data class Profile(val name: String = "", val college: String = "", val department: String = "", val programme: String = "B.Tech", val year: String = "", val semester: String = "1", val scheme: String = "")
data class Subject(val id: String = UUID.randomUUID().toString(), val name: String, val attended: Int = 0, val held: Int = 0, val courseCode: String = "", val source: String = "custom")
data class Period(val id: String = UUID.randomUUID().toString(), val subject: String, val time: String, val weekday: Int = 1, val start: String = LocalDate.now().toString(), val once: String = "", val minutes: Int = 60, val everyWeeks: Int = 1)
data class Entry(val key: String, val subject: String, val date: String, val status: String, val time: String = "", val revision: String = "")
data class AppData(val profile: Profile? = null, val subjects: List<Subject> = emptyList(), val periods: List<Period> = emptyList(), val entries: List<Entry> = emptyList(), val target: Int = 75, val daysOff: Map<String, String> = emptyMap(), val curriculumKey: String = "", val archives: List<SemesterArchive> = emptyList(), val semesterDates: SemesterDates = SemesterDates())

data class SemesterDates(val first: String = "", val last: String = "")
fun validSemesterDates(dates: SemesterDates): Boolean = (dates.first.isEmpty() && dates.last.isEmpty()) || runCatching { LocalDate.parse(dates.first)<=LocalDate.parse(dates.last) }.getOrDefault(false)
fun inSemester(data: AppData,date: LocalDate): Boolean = data.semesterDates.first.isEmpty() || date.toString() in data.semesterDates.first..data.semesterDates.last
data class Totals(val attended: Int, val held: Int) { val percent: Double? get() = if (held == 0) null else attended * 100.0 / held }
fun totals(data: AppData, id: String? = null): Totals {
    val s = data.subjects.filter { id == null || it.id == id }
    val e = data.entries.filter { it.date !in data.daysOff && (id == null || it.subject == id) }
    return Totals(s.sumOf { it.attended } + e.count { it.status == "present" }, s.sumOf { it.held } + e.count { it.status in listOf("present", "absent") })
}
fun forecast(t: Totals, target: Int): Pair<Int, Boolean> {
    require(target in 1..99)
    val ratio = target / 100.0
    val below = t.held > 0 && t.attended.toDouble() / t.held < ratio
    return if (below) ceil((ratio * t.held - t.attended) / (1 - ratio) - 1e-9).toInt().coerceAtLeast(0) to true
    else floor(t.attended / ratio - t.held + 1e-9).toInt().coerceAtLeast(0) to false
}
fun periodsOn(data: AppData, date: LocalDate) = data.periods.filter { inSemester(data,date) && date.toString() !in data.daysOff && if (it.once.isNotEmpty()) it.once == date.toString() else weeklyOccurs(it,date) }.sortedBy { it.time }
fun mark(data: AppData, p: Period, date: LocalDate, status: String): AppData {
    require(status in listOf("present", "absent", "cancelled"))
    require(date.toString() !in data.daysOff) { "This date is marked off." }
    val key = "$date/${p.id}"
    val previous = data.entries.find { it.key == key }
    require(inSemester(data,date) || previous!=null) { "This date is outside the semester." }
    val rest = data.entries.filterNot { it.key == key }
    require(date <= LocalDate.now()) { "Future attendance cannot be marked." }
    val retainedStatus = if(previous?.status==status) {
        if(!inSemester(data,date)) "unmarked" else null
    } else status
    return data.copy(entries = if(retainedStatus==null) rest else rest + Entry(key, previous?.subject ?: p.subject, date.toString(), retainedStatus, previous?.time?.ifEmpty { p.time } ?: p.time, UUID.randomUUID().toString()))
}

fun dayOffReason(data: AppData, date: LocalDate): String? = data.daysOff[date.toString()] ?: if(!inSemester(data,date)) "Outside semester" else if(date.dayOfWeek.value>=6) "Weekend" else null

data class SemesterArchive(val key: String, val subjects: List<Subject>, val periods: List<Period>, val entries: List<Entry>, val semesterDates: SemesterDates = SemesterDates())
fun Profile.curriculumKey() = "$programme/$scheme/$department/$semester"

fun counted(count: Int,singular: String,plural: String = "${singular}s") = "$count ${if(count==1)singular else plural}"
