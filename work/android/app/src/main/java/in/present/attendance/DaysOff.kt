package `in`.present.attendance

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable fun DayOffControl(date: LocalDate, data: AppData, update: ((AppData)->AppData)->Unit) {
    var open by remember(date) { mutableStateOf(false) }
    var reason by remember(date) { mutableStateOf(data.daysOff[date.toString()] ?: "Strike") }
    val existing=data.daysOff[date.toString()]
    TextButton({reason=data.daysOff[date.toString()] ?: "Strike";open=true}) { Text(if(existing==null)"Mark day off / Strike" else "$existing · Edit day off") }
    if(open)PresentDialog(onDismissRequest={open=false},title={Text("Day off · $date")},text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Choice("Reason",reason,listOf("Strike","Holiday","Other"),{reason=it})
        Text("All classes on this date will be excluded from attendance totals. Existing marks are kept and return if you remove the day off. Starting counts entered manually are unchanged.")
    }},confirmButton={DialogAction({update{it.copy(daysOff=it.daysOff+(date.toString() to reason))};open=false}){Text("Save day off")}},dismissButton={Row {
        if(existing!=null)TextButton({update{it.copy(daysOff=it.daysOff-date.toString())};open=false}){Text("Remove day off")}
        TextButton({open=false}){Text("Cancel")}
    }})
}
