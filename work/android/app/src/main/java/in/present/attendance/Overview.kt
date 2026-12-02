package `in`.present.attendance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

data class SemesterOverview(val unmarked: Map<LocalDate,Int>,val remaining: Map<String,Int>,val bounded: Boolean)
fun semesterOverview(data: AppData,today: LocalDate = LocalDate.now()): SemesterOverview {
    if(data.semesterDates.first.isEmpty())return SemesterOverview(emptyMap(),emptyMap(),false)
    val first=LocalDate.parse(data.semesterDates.first); val last=LocalDate.parse(data.semesterDates.last)
    val marked=data.entries.filter{it.status!="unmarked"}.map{it.key}.toHashSet()
    val missing=linkedMapOf<LocalDate,Int>();val remaining=mutableMapOf<String,Int>()
    // Iterate occurrences rather than every calendar day, even for a long date range.
    data.periods.forEach { period ->
        if(period.once.isNotEmpty()) {
            val date=LocalDate.parse(period.once)
            if(date in first..last && date.toString() !in data.daysOff) {
                if(date>today && "$date/${period.id}" !in marked)remaining[period.subject]=(remaining[period.subject]?:0)+1
                else if(date<=today && "$date/${period.id}" !in marked)missing[date]=(missing[date]?:0)+1
            }
        } else if(period.weekday<=5) {
            var date=maxOf(first,LocalDate.parse(period.start))
            date=date.plusDays(((period.weekday-date.dayOfWeek.value+7)%7).toLong())
            while(date<=last) {
                if(weeklyOccurs(period,date) && date.toString() !in data.daysOff) {
                    if(date>today && "$date/${period.id}" !in marked)remaining[period.subject]=(remaining[period.subject]?:0)+1
                    else if(date<=today && "$date/${period.id}" !in marked)missing[date]=(missing[date]?:0)+1
                }
                date=date.plusWeeks(1)
            }
        }
    }
    return SemesterOverview(missing.toSortedMap(compareByDescending{it}),remaining,true)
}

@Composable fun OverviewScreen(data: AppData,close: ()->Unit,review: (LocalDate)->Unit,update: ((AppData)->AppData)->Unit) {
    val summary=remember(data){semesterOverview(data)}
    val below=data.subjects.filter{(totals(data,it.id).percent?:100.0)<data.target}
    var dates by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize().background(Paper),contentPadding=PaddingValues(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item { Row(verticalAlignment=Alignment.CenterVertically){TextButton(close){Text("Back")};Spacer(Modifier.weight(1f));ThemeToggle()} }
        item { Text("Your semester.",fontSize=30.sp,fontWeight=FontWeight.Bold);Text("Semester ${data.profile!!.semester} · ${data.profile.year} admission",color=Quiet) }
        item { Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("${percent(totals(data))}% overall",fontSize=24.sp,fontWeight=FontWeight.SemiBold)
            Text("${counted(below.size,"subject")} below your ${data.target}% target",color=if(below.isEmpty())Quiet else Red)
            if(summary.bounded) {
                Text("${counted(summary.remaining.values.sum(),"scheduled period")} remaining after today")
                Text("${counted(summary.unmarked.size,"day")} with unmarked classes · ${counted(summary.unmarked.values.sum(),"period")}",color=Quiet)
            }
            TextButton({dates=true}){Text(semesterDateSummary(data.semesterDates))}
        } }
        if(!summary.bounded)item{Text("Set semester working days to see remaining periods and unmarked days.",color=Quiet)}
        item { Text("Subject outlook",fontSize=20.sp,fontWeight=FontWeight.Bold) }
        items(data.subjects.sortedBy{totals(data,it.id).percent?:101.0},key={it.id}) { s ->
            val total=totals(data,s.id); val left=summary.remaining[s.id]?:0
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text(s.name,fontWeight=FontWeight.SemiBold)
                Text("${percent(total)}% · ${forecastText(total,data.target)}",color=if((total.percent?:100.0)<data.target)Red else Quiet)
                if(summary.bounded)Text("${counted(left,"period")} remaining"+if(total.held+left>0)" · ${percent(Totals(total.attended+left,total.held+left))}% if all are attended" else "",fontSize=13.sp,color=Quiet)
                HorizontalDivider(color=Line,modifier=Modifier.padding(top=8.dp))
            }
        }
        if(summary.bounded)item { Text("Unmarked days",fontSize=20.sp,fontWeight=FontWeight.Bold); if(summary.unmarked.isEmpty())Text("No unmarked scheduled classes through today.",color=Quiet) }
        items(summary.unmarked.entries.toList(),key={it.key.toString()}) { (date,count) ->
            Row(Modifier.fillMaxWidth().clickable{review(date)}.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)){Text(semesterDateLabel(date.toString()));Text("${counted(count,"unmarked period")}",color=Quiet,fontSize=13.sp)}
                SmallGlyph("arrow",Quiet)
            }
        }
        item { Note("Estimates use your current timetable, working dates and days off. Unmarked past periods are excluded from attendance totals and projections; review them for a complete picture.") }
    }
    if(dates)SemesterDatesEditor(data,{dates=false}){d->update{it.copy(semesterDates=d)}}
}
