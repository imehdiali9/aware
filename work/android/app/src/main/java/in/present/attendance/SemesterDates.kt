package `in`.present.attendance

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

fun semesterDateLabel(value: String) = if(value.isEmpty()) "Choose date" else LocalDate.parse(value).format(DateTimeFormatter.ofPattern("d MMM yyyy"))
fun semesterDateSummary(dates: SemesterDates) = if(dates.first.isEmpty()) "Set first and last working days" else "${semesterDateLabel(dates.first)} – ${semesterDateLabel(dates.last)}"
fun semesterScheduleStart(data: AppData) = maxOf(LocalDate.now().toString(),data.semesterDates.first)

@Composable fun SemesterDatesEditor(data: AppData, close: ()->Unit, save: (SemesterDates)->Unit) {
    var first by rememberSaveable { mutableStateOf(data.semesterDates.first) }
    var last by rememberSaveable { mutableStateOf(data.semesterDates.last) }
    var picker by remember { mutableStateOf("") }
    val dates=SemesterDates(first,last)
    val valid=first.isNotEmpty() && last.isNotEmpty() && validSemesterDates(dates)
    PresentDialog(close,title={Text("Semester working days")},text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text("Semester ${data.profile?.semester ?: data.curriculumKey.substringAfterLast('/')}")
        OutlinedButton({picker="first"},Modifier.fillMaxWidth(),shape=RoundedCornerShape(12.dp)) { Column(Modifier.fillMaxWidth().padding(vertical=8.dp)){Text("First working day");Text(semesterDateLabel(first),color=Quiet)} }
        OutlinedButton({picker="last"},Modifier.fillMaxWidth(),shape=RoundedCornerShape(12.dp)) { Column(Modifier.fillMaxWidth().padding(vertical=8.dp)){Text("Last working day");Text(semesterDateLabel(last),color=Quiet)} }
        Text("Both dates are included. Classes and reminders follow this range. Weekly classes skip weekends and days off. Existing attendance outside the range is kept and can still be corrected.",color=Quiet)
        if(first.isNotEmpty() && last.isNotEmpty() && !valid)Text("Last working day must be on or after the first working day.",color=Red)
        if(data.semesterDates.first.isNotEmpty())TextButton({save(SemesterDates());close()}) { Text("Clear semester dates") }
    }},confirmButton={DialogAction({save(dates);close()},enabled=valid){Text("Save working days")}},dismissButton={TextButton(close){Text("Cancel")}})
    if(picker.isNotEmpty()) {
        val field=picker
        val value=(if(field=="first")first else last).ifEmpty { first.ifEmpty { LocalDate.now().toString() } }
        PresentDatePicker(value,{picker=""},{if(field=="first")first=it else last=it},title=if(field=="first")"First working day" else "Last working day")
    }
}
