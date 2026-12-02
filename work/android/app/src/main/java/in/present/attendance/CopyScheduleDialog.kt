package `in`.present.attendance

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.DayOfWeek

@Composable fun CopyScheduleDialog(data: AppData, source: List<Period>, close: ()->Unit, copy: (Set<Int>,LocalDate)->Unit) {
    var days by remember { mutableStateOf(emptySet<Int>()) }
    var from by remember { mutableStateOf(semesterScheduleStart(data)) }
    var datePicker by remember { mutableStateOf(false) }
    val result=if(days.isEmpty()) null else runCatching { copySchedule(data,source,days,LocalDate.parse(from)) }
    PresentDialog(close,title={Text(if(source.size==1)"Copy period" else "Copy day’s schedule")},text={Column {
        Text("${source.size} ${if(source.size==1)"period" else "periods"} per destination. Existing schedules and attendance are kept.")
        (1..5).forEach { day ->
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(value=day in days,role=Role.Checkbox,onValueChange={days=if(it) days+day else days-day}),verticalAlignment=Alignment.CenterVertically) {
                Checkbox(day in days,onCheckedChange=null)
                Spacer(Modifier.width(8.dp))
                Text(DayOfWeek.of(day).name.lowercase().replaceFirstChar{it.uppercase()})
            }
        }
        TextButton({datePicker=true}) { Text("Applies from $from") }
        result?.exceptionOrNull()?.let { Text(it.message?:"Unable to copy this schedule.",color=Red) }
        if(result?.isSuccess==true)Text("${source.size*days.size} new periods",color=Quiet)
    }},confirmButton={DialogAction({copy(days,LocalDate.parse(from))},enabled=result?.isSuccess==true){Text("Copy schedule")}},dismissButton={TextButton(close){Text("Cancel")}})
    if(datePicker)PresentDatePicker(from,{datePicker=false},{from=it})
}
