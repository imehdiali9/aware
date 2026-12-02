package `in`.present.attendance

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONArray

data class Course(val code: String, val name: String, val semester: String, val kind: String)
data class Curriculum(val scheme: String, val department: String, val courses: List<Course>)
object Syllabus {
    val departments = listOf("Civil Engineering", "Computer Science and Engineering", "Electrical and Electronics Engineering", "Electronics and Communication Engineering", "Information Technology", "Mechanical Engineering", "Safety and Fire Engineering")
    private var cached: List<Curriculum>? = null
    @Synchronized fun load(context: Context): List<Curriculum> = cached ?: run {
        val a = JSONArray(context.assets.open("syllabus.json").bufferedReader().use { it.readText() })
        (0 until a.length()).map { i -> val o=a.getJSONObject(i); val courses=o.getJSONArray("courses")
            Curriculum(o.getString("scheme"),o.getString("department"),(0 until courses.length()).map { j ->
                val c=courses.getJSONObject(j); Course(c.getString("code"),c.getString("name"),c.getString("semester"),c.getString("kind"))
            })
        }.also { cached=it }
    }
}

@Composable fun SyllabusPicker(profile: Profile, existing: List<Subject>, close: ()->Unit, add: (List<Subject>)->Unit) {
    val context=LocalContext.current
    val catalog=remember { Syllabus.load(context) }
    var scheme by remember { mutableStateOf(profile.scheme.ifEmpty { "2023" }) }
    var dept by remember { mutableStateOf(profile.department.takeIf { it in Syllabus.departments } ?: "Information Technology") }
    var semester by remember { mutableStateOf(profile.semester) }
    var kind by remember { mutableStateOf("Core") }
    var selected by remember(scheme,dept,semester) { mutableStateOf(setOf<String>()) }
    val courses=catalog.firstOrNull { it.scheme==scheme && it.department==dept }?.courses.orEmpty().filter { it.semester==semester }
    fun exists(c: Course)=existing.any { it.name.equals(c.name,true) }
    Dialog(close,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=Paper) {
            Column(Modifier.safeDrawingPadding().padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Row { Text("Your syllabus",fontSize=26.sp,modifier=Modifier.weight(1f));TextButton(close){Text("Close")} }
                LazyColumn(Modifier.weight(1f)) {
                item { Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text("$scheme · $dept · Semester $semester",color=Quiet,fontSize=13.sp)
                Choice("Courses",kind,listOf("Core","Elective","Minor","Honours","Other / MOOC"),{kind=it})
                Text("Choose the courses you actually attend. Electives, optional programmes and internship requirements vary by enrolment.",color=Quiet,fontSize=12.sp)
                TextButton({selected=selected+courses.filter { it.kind==kind && !exists(it) }.map { it.code }}){Text("Select available ${kind.lowercase()} courses")}
                } }
                    if(courses.none { it.kind==kind })item { Text("No listed courses in this category. You can add a custom subject.",color=Quiet) }
                    items(courses.filter { it.kind==kind },key={it.code}) { c ->
                        val already=exists(c)
                        Row(Modifier.fillMaxWidth().padding(vertical=6.dp)) {
                            Checkbox(already || c.code in selected,{checked->selected=if(checked)selected+c.code else selected-c.code},enabled=!already)
                            Column(Modifier.weight(1f).padding(top=8.dp)) {Text(c.name);Text(c.code+if(already)" · Already added" else "",fontSize=13.sp,color=Quiet)}
                        }
                        HorizontalDivider(color=Line)
                    }
                }
                Primary("Add ${counted(selected.size,"subject")}",Modifier.fillMaxWidth(),selected.isNotEmpty() && existing.size+selected.size<=5000) {
                    add(courses.filter { it.code in selected && !exists(it) }.map { Subject(name=it.name,courseCode=it.code,source="syllabus") });close()
                }
                Text("SOE published curricula · 2023 revised / 2025. Existing attendance is kept.",fontSize=13.sp,color=Quiet)
            }
        }
    }
}

fun withSemesterSubjects(data: AppData, profile: Profile, catalog: List<Curriculum>): AppData {
    val targetKey=profile.curriculumKey()
    val previous=data.profile ?: data.curriculumKey.split("/").takeIf { it.size==4 }?.let { profile.copy(programme=it[0],scheme=it[1],department=it[2],semester=it[3]) } ?: profile
    val oldKey=data.curriculumKey.ifEmpty { previous.curriculumKey() }
    val oldCatalog=catalog.firstOrNull { it.scheme==previous.scheme && it.department==previous.department }?.courses.orEmpty()
    val target=catalog.firstOrNull { it.scheme==profile.scheme && it.department==profile.department }?.courses.orEmpty().filter { it.semester==profile.semester }
    val archives=data.archives.associateBy { it.key }.toMutableMap()
    archives[oldKey]=(archives[oldKey] ?: SemesterArchive(oldKey,emptyList(),emptyList(),emptyList())).copy(semesterDates=data.semesterDates)
    // Recover older builds' mixed semester lists by matching published course names.
    val groups=data.subjects.groupBy { subject ->
        val matches=oldCatalog.filter { it.name.equals(subject.name,true) }
        val sem=matches.firstOrNull { it.semester==previous.semester }?.semester ?: matches.firstOrNull()?.semester
        if(sem!=null)previous.copy(semester=sem).curriculumKey() else oldKey
    }
    groups.forEach { (key,subjects) ->
        val ids=subjects.map { it.id }.toSet()
        val old=archives[key]
        archives[key]=SemesterArchive(key,
            (old?.subjects.orEmpty().filterNot { it.id in ids }+subjects),
            (old?.periods.orEmpty().filterNot { it.subject in ids }+data.periods.filter { it.subject in ids }),
            (old?.entries.orEmpty().filterNot { it.subject in ids }+data.entries.filter { it.subject in ids }),old?.semesterDates ?: SemesterDates())
    }
    val restored=archives.remove(targetKey)
    val subjects=restored?.subjects.orEmpty().toMutableList()
    if(profile.programme=="B.Tech")target.filter { it.kind=="Core" }.forEach { course ->
        if(subjects.none { it.name.equals(course.name,true) }) subjects.add(Subject(name=course.name,courseCode=course.code,source="syllabus"))
    }
    return data.copy(profile=profile,subjects=subjects,periods=restored?.periods.orEmpty(),entries=restored?.entries.orEmpty(),curriculumKey=targetKey,archives=archives.values.toList(),semesterDates=restored?.semesterDates ?: SemesterDates())
}

// Earlier versions stored no course provenance. Only exact catalog matches can be recovered safely.
fun identifySyllabusSubjects(data: AppData,catalog: List<Curriculum>): AppData {
    fun coursesFor(key: String): List<Course> {
        val parts=key.split("/")
        if(parts.size!=4 || parts[0]!="B.Tech")return emptyList()
        return catalog.firstOrNull { it.scheme==parts[1] && it.department==parts[2] }?.courses.orEmpty().filter{it.semester==parts[3]}
    }
    fun identify(subjects: List<Subject>,courses: List<Course>)=subjects.map { subject ->
        if(subject.source!="legacy")subject else {
            val course=courses.firstOrNull{it.name.equals(subject.name.trim(),true)}
            if(course==null)subject.copy(source="custom") else subject.copy(name=course.name,courseCode=course.code,source="syllabus")
        }
    }
    val key=data.curriculumKey.ifEmpty{data.profile?.curriculumKey().orEmpty()}
    return data.copy(subjects=identify(data.subjects,coursesFor(key)),archives=data.archives.map{it.copy(subjects=identify(it.subjects,coursesFor(it.key)))})
}
