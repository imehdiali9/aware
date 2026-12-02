package `in`.present.attendance

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

class Store(context: Context, accountId: String = AccountSession.activeId(context)) {
    companion object { private val access = Any() }
    private val file = AtomicFile(File(AccountFiles.directory(context,accountId), "attendance.json"))
    fun load(): AppData = synchronized(access) {
        if (file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()) decode(file.openRead().bufferedReader().use { it.readText() }) else AppData()
    }
    fun update(transform:(AppData)->AppData):AppData = synchronized(access) { val next=transform(load());save(next);next }
    fun replaceIfUnchanged(expected:AppData,replacement:AppData):Boolean = synchronized(access) {
        if(load()!=expected)false else {save(replacement);true}
    }
    fun save(data: AppData) = synchronized(access) {
        val serialized = encode(data)
        decode(serialized) // Validate before touching the existing atomic file.
        val stream = file.startWrite()
        try { stream.write(serialized.toByteArray(Charsets.UTF_8)); file.finishWrite(stream) }
        catch (e: Exception) { file.failWrite(stream); throw e }
    }
}
fun encode(d: AppData): String = JSONObject().apply {
    put("schema", 1); put("target", d.target)
    put("semesterDates", JSONObject().put("first",d.semesterDates.first).put("last",d.semesterDates.last))
    put("daysOff", JSONObject(d.daysOff))
    put("curriculumKey",d.curriculumKey)
    put("archives",JSONArray().apply { d.archives.forEach { a -> put(JSONObject().put("key",a.key).put("data",JSONObject(encode(AppData(subjects=a.subjects,periods=a.periods,entries=a.entries,semesterDates=a.semesterDates))))) } })
    d.profile?.let { p -> put("profile", JSONObject().apply { put("name", p.name); put("college", p.college); put("department", p.department); put("programme", p.programme); put("year", p.year); put("semester", p.semester); put("scheme", p.scheme) }) }
    put("subjects", JSONArray().apply { d.subjects.forEach { s -> put(JSONObject().apply { put("id", s.id); put("name", s.name); put("attended", s.attended); put("held", s.held); put("courseCode",s.courseCode); put("source",s.source) }) } })
    put("periods", JSONArray().apply { d.periods.forEach { p -> put(JSONObject().apply { put("id", p.id); put("subject", p.subject); put("time", p.time); put("weekday", p.weekday); put("start", p.start); put("once", p.once); put("minutes", p.minutes); put("everyWeeks",p.everyWeeks) }) } })
    put("entries", JSONArray().apply { d.entries.forEach { e -> put(JSONObject().apply { put("key", e.key); put("subject", e.subject); put("date", e.date); put("status", e.status); put("time", e.time); put("revision",e.revision) }) } })
}.toString(2)
private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
fun decode(raw: String, nested: Boolean = false): AppData {
    require(raw.length <= 4_000_000) { "Backup is too large." }
    val o = JSONObject(raw)
    require(o.getInt("schema") == 1) { "Unrecognised backup format." }
    require(!nested || (o.optJSONArray("archives")?.length() ?: 0)==0)
    val archived=(o.optJSONArray("archives") ?: JSONArray()).objects().map { a -> val snapshot=decode(a.getJSONObject("data").toString(),true); SemesterArchive(a.getString("key"),snapshot.subjects,snapshot.periods,snapshot.entries,snapshot.semesterDates) }
    val p = o.optJSONObject("profile")?.let { Profile(it.getString("name"), it.getString("college"), it.getString("department"), it.getString("programme"), it.getString("year"), it.getString("semester"), it.optString("scheme", "")) }
    val d = AppData(p,
        o.getJSONArray("subjects").objects().map { Subject(it.getString("id"), it.getString("name"), it.getInt("attended"), it.getInt("held"),it.optString("courseCode",""),it.optString("source","legacy")) },
        o.getJSONArray("periods").objects().map { Period(it.getString("id"), it.getString("subject"), it.getString("time"), it.getInt("weekday"), it.getString("start"), it.getString("once"), it.optInt("minutes",60),it.optInt("everyWeeks",1)) },
        o.getJSONArray("entries").objects().map { Entry(it.getString("key"), it.getString("subject"), it.getString("date"), it.getString("status"), it.optString("time",""),it.optString("revision","")) }, o.getInt("target"), o.optJSONObject("daysOff")?.let { days -> days.keys().asSequence().associateWith { days.getString(it) } } ?: emptyMap(),o.optString("curriculumKey",""),archived, o.optJSONObject("semesterDates")?.let { SemesterDates(it.optString("first",""),it.optString("last","")) } ?: SemesterDates())
    require(validSemesterDates(d.semesterDates)) { "Invalid semester working dates." }
    require(d.target in 50..99) { "Choose a target between 50% and 99%." }
    require(d.subjects.size<=5000) { "Subject limit reached (5,000)." }
    require(d.periods.size<=2000) { "Timetable limit reached (2,000 periods). Export a backup before removing old periods." }
    require(d.entries.size<=30000) { "Attendance limit reached (30,000 records). Your previous data was kept." }
    require(d.subjects.map { it.id }.distinct().size == d.subjects.size)
    require(d.periods.map { it.id }.distinct().size == d.periods.size)
    require(d.entries.map { it.key }.distinct().size == d.entries.size)
    p?.let { require(it.scheme in listOf("", "2023", "2025")); require(it.name.isNotBlank() && it.name.length <= 40 && it.college.isNotBlank() && it.college.length <= 100 && it.department.isNotBlank() && it.department.length <= 80 && it.programme.isNotBlank() && it.programme.length <= 40 && (it.year.toIntOrNull() ?: 0) in 2000..2100 && (it.semester.toIntOrNull() ?: 0) in 1..12) }
    require(d.daysOff.size <= 10000)
    d.daysOff.forEach { (date, reason) -> LocalDate.parse(date); require(reason in listOf("Strike", "Holiday", "Other")) }
    val ids = d.subjects.map { it.id }.toSet()
    d.subjects.forEach { require(it.source in listOf("custom","syllabus","legacy") && it.courseCode.length<=80); require(it.name.isNotBlank() && it.name.length <= 160 && it.id.length <= 80 && it.attended in 0..10000 && it.held in it.attended..10000) }
    d.periods.forEach { require(it.subject in ids && it.id.length <= 80 && it.weekday in 1..7); LocalTime.parse(it.time); require(it.minutes in 15..180 && it.everyWeeks in 1..2); LocalDate.parse(it.start); if (it.once.isNotEmpty()) LocalDate.parse(it.once) }
    d.entries.forEach { require(it.subject in ids && it.status in listOf("present", "absent", "cancelled", "unmarked") && it.key.length <= 120 && it.revision.length<=80 && it.key.startsWith("${it.date}/") && it.key.substringAfter('/').isNotBlank() && !it.key.substringAfter('/').contains('/')); LocalDate.parse(it.date); if(it.time.isNotEmpty() && it.time!="—") LocalTime.parse(it.time) }
    return d
}
