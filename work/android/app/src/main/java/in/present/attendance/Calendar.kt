package `in`.present.attendance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

fun calendarDays(month: YearMonth): List<LocalDate?> {
    val offset=month.atDay(1).dayOfWeek.value-1
    val count=((offset+month.lengthOfMonth()+6)/7)*7
    return (0 until count).map { if(it in offset until offset+month.lengthOfMonth())month.atDay(it-offset+1) else null }
}

@Composable fun AttendanceCalendar(selected: LocalDate, data: AppData, select: (LocalDate)->Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(selected).toString()) }
    val month=YearMonth.parse(monthText);val today=LocalDate.now()
    Column(Modifier.fillMaxWidth().padding(top=16.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            IconButton({select(selected.minusDays(1))},Modifier.semantics{contentDescription="Previous day"}){Text("‹",fontSize=24.sp)}
            TextButton({expanded=!expanded;monthText=YearMonth.from(selected).toString()},Modifier.weight(1f).semantics{contentDescription=if(expanded)"Collapse calendar" else "Expand calendar"},contentPadding=PaddingValues(horizontal=2.dp)) {
                Text(selected.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy"))+if(expanded)"  ▴" else "  ▾",fontSize=14.sp)
            }
            IconButton({select(selected.plusDays(1))},Modifier.semantics{contentDescription="Next day"}){Text("›",fontSize=24.sp)}
        }
        AnimatedVisibility(expanded) {
            Column {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    TextButton({monthText=month.minusMonths(1).toString()},Modifier.semantics{contentDescription="Previous month"}){Text("‹")}
                    Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),Modifier.weight(1f))
                    TextButton({monthText=month.plusMonths(1).toString()},Modifier.semantics{contentDescription="Next month"}){Text("›")}
                }
                Row { listOf("M","T","W","T","F","S","S").forEach { Text(it,Modifier.weight(1f).padding(vertical=8.dp),textAlign=androidx.compose.ui.text.style.TextAlign.Center,color=Quiet,fontSize=13.sp) } }
                val days=calendarDays(month)
                days.chunked(7).forEach { week -> Row {
                    week.forEach { day ->
                        if(day==null)Spacer(Modifier.weight(1f).height(56.dp)) else {
                            val chosen=day==selected;val off=dayOffReason(data,day)!=null
                            val recorded=data.entries.any { it.date==day.toString() && it.status!="unmarked" }
                            Column(Modifier.weight(1f).heightIn(min=56.dp).clip(RoundedCornerShape(10.dp)).background(if(chosen)Charcoal else if(off)Panel else androidx.compose.ui.graphics.Color.Transparent).clickable { select(day); expanded=false }.semantics { contentDescription="$day${if(day==today) ", today" else ""}${if(off) ", ${dayOffReason(data,day)} off" else ""}${if(recorded) ", attendance recorded" else ""}" }.padding(vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                                Text(day.dayOfMonth.toString(),color=if(chosen)Lime else Ink,fontSize=16.sp)
                                Text(if(!inSemester(data,day))"—" else if(data.daysOff[day.toString()]=="Strike")"Off" else if(off)"Off" else if(recorded)"•" else if(day==today)"◦" else "",color=if(chosen)DarkQuiet else Quiet,fontSize=10.sp)
                            }
                        }
                    }
                } }
                Text("• Recorded · ◦ Today · Off: day off · — Outside semester",color=Quiet,fontSize=12.sp)
                TextButton({select(today);monthText=YearMonth.from(today).toString();expanded=false}) { Text("Back to today") }
            }
        }
    }
}

