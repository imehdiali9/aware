package `in`.present.attendance

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

data class TimetableReview(val periods: List<Period>,val errors: List<String>)
fun csvRows(raw: String): List<List<String>> {
    require(raw.length<=100_000){"Use a CSV smaller than 100 KB."}
    val rows=mutableListOf<List<String>>();val row=mutableListOf<String>();val cell=StringBuilder()
    var quoted=false;var i=0
    fun finishRow(){ row.add(cell.toString().trim());cell.clear();if(row.any{it.isNotEmpty()})rows.add(row.toList());row.clear() }
    while(i<raw.length) {
        val c=raw[i]
        when {
            c=='"' && quoted && i+1<raw.length && raw[i+1]=='"' -> {cell.append('"');i++}
            c=='"' -> quoted=!quoted
            c==',' && !quoted -> {row.add(cell.toString().trim());cell.clear()}
            (c=='\n'||c=='\r') && !quoted -> {finishRow();if(c=='\r' && i+1<raw.length && raw[i+1]=='\n')i++}
            else -> cell.append(c)
        };i++
    }
    require(!quoted){"A quoted field is missing its closing quote."};finishRow()
    require(rows.size<=201){"Import up to 200 periods at once."}
    return rows
}
fun reviewTimetable(raw: String,data: AppData): TimetableReview {
    val rows=try{csvRows(raw.removePrefix("\uFEFF"))}catch(e: Exception){return TimetableReview(emptyList(),listOf(e.message?:"Invalid CSV."))}
    val header=listOf("day","subject","time","minutes","repeat","start")
    if(rows.isEmpty())return TimetableReview(emptyList(),listOf("Paste or choose a timetable CSV."))
    if(rows.first().map{it.lowercase()}!=header)return TimetableReview(emptyList(),listOf("Use this header: ${header.joinToString(",")}"))
    val periods=mutableListOf<Period>();val errors=mutableListOf<String>()
    rows.drop(1).forEachIndexed { index,row ->
        try {
            require(row.size==6){"Expected six columns."}
            val day=(1..5).firstOrNull { row[0].equals(java.time.DayOfWeek.of(it).name,true)||row[0].equals(java.time.DayOfWeek.of(it).name.take(3),true)||row[0]==it.toString() }
            require(day!=null){"Day must be Monday–Friday."}
            val matching=data.subjects.filter{it.name.equals(row[1],true)||(it.courseCode.isNotEmpty()&&it.courseCode.equals(row[1],true))}
            require(matching.size==1){"Subject '${row[1]}' must match one of your subjects or course codes."}
            val time=LocalTime.parse(row[2]); require(time.second==0 && time.nano==0){"Use HH:mm times."}
            val minutes=row[3].ifEmpty{"60"}.toInt();require(minutes in 15..180){"Duration must be 15–180 minutes."}
            val every=when(row[4].lowercase()){ "","weekly","1"->1;"fortnightly","2","alternate"->2;else->error("Repeat must be weekly or fortnightly.") }
            val start=LocalDate.parse(row[5].ifEmpty{semesterScheduleStart(data)})
            require(data.semesterDates.last.isEmpty() || start.toString()<=data.semesterDates.last){"Start is after the last working day."}
            val p=Period(subject=matching.single().id,time=time.toString(),weekday=day,start=start.toString(),minutes=minutes,everyWeeks=every)
            require(endMinute(p)<1440){"Period must end before midnight."}
            require((data.periods+periods).none{overlaps(p,it)}){"Time overlaps an existing or imported period."}
            periods.add(p)
        } catch(e: Exception){errors.add("Row ${index+2}: ${e.message?:"Invalid value."}")}
    }
    if(periods.isEmpty() && errors.isEmpty())errors.add("Add at least one timetable row.")
    if(data.periods.size+periods.size>2000)errors.add("The timetable would exceed 2,000 periods.")
    return TimetableReview(periods,errors)
}

@Composable fun TimetableImportDialog(data: AppData,close: ()->Unit,save: (String)->Unit) {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var raw by rememberSaveable{mutableStateOf("")};var preview by rememberSaveable{mutableStateOf(false)}
    var fileError by remember{mutableStateOf("")};var reading by remember{mutableStateOf(false)}
    val result=remember(raw,data,preview){if(preview)reviewTimetable(raw,data) else null}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)scope.launch{
        reading=true
        try {
            raw=withContext(Dispatchers.IO){val bytes=context.contentResolver.openInputStream(uri)!!.use{input->
                val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(4096)
                while(true){val n=input.read(buffer);if(n<0)break;require(out.size()+n<=100_000){"Use a CSV smaller than 100 KB."};out.write(buffer,0,n)};out.toByteArray()
            };bytes.toString(Charsets.UTF_8)}
            preview=true;fileError=""
        } catch(e: Exception){fileError="Could not read CSV. ${e.message.orEmpty()}"} finally{reading=false}
    }}
    PresentDialog(close,title={Text("Import timetable")},text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text("CSV columns: day,subject,time,minutes,repeat,start",fontSize=13.sp)
        Text("Use a subject name or course code. Repeat: weekly or fortnightly. Start: YYYY-MM-DD; blank uses your schedule start. Import adds periods without replacing your timetable.",color=Quiet,fontSize=13.sp)
        TextButton({picker.launch(arrayOf("text/*","application/csv","application/vnd.ms-excel"))},enabled=!reading){Text(if(reading)"Reading…" else "Choose CSV file")}
        if(!preview)OutlinedTextField(raw,{if(it.length<=100_000)raw=it},Modifier.fillMaxWidth().heightIn(min=140.dp),label={Text("Paste CSV")},placeholder={Text("day,subject,time,minutes,repeat,start\nMon,Course code,09:00,60,weekly,")})
        if(fileError.isNotEmpty())Text(fileError,color=Red)
        result?.let { r ->
            Text("${counted(r.periods.size,"period")} ready · ${counted(r.errors.size,"issue")}")
            r.errors.forEach{Text(it,color=Red,fontSize=13.sp)}
            r.periods.forEach{p->Text("${java.time.DayOfWeek.of(p.weekday).name.take(3)} ${periodRange(p)} · ${data.subjects.first{it.id==p.subject}.name}\n${if(p.everyWeeks==2)"Every other week" else "Weekly"} from ${p.start}",fontSize=13.sp)}
            TextButton({preview=false}){Text("Edit CSV")}
        }
    }},confirmButton={DialogAction({if(preview){save(raw);close()}else preview=true},enabled=!reading && if(preview)result?.errors?.isEmpty()==true && result.periods.isNotEmpty() else raw.isNotBlank()){Text(if(preview)"Import ${counted(result?.periods?.size?:0,"period")}" else "Review timetable")}},dismissButton={TextButton(close){Text("Cancel")}})
}
