package `in`.present.attendance

import android.app.DatePickerDialog
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun percent(t: Totals) = t.percent?.let{String.format(Locale.ROOT,"%.1f",it)}?:"—"
fun forecastText(t: Totals, target: Int): String {
    if(t.held==0)return "Mark your first class to see your forecast."
    val (n,below)=forecast(t,target)
    return if(below)"Attend the next $n ${if(n==1)"period" else "periods"} to reach $target%." else "You can miss $n ${if(n==1)"period" else "periods"} and stay at $target%."
}
@Composable fun AttendanceTrack(value: Float, target: Int, modifier: Modifier = Modifier, dark: Boolean = false) {
    val progress by animateFloatAsState(value.coerceIn(0f,100f),label="attendance progress")
    val ink=Ink;val paper=Paper;val quiet=Quiet;val line=Line
    Canvas(modifier.fillMaxWidth().height(26.dp).semantics{contentDescription="Attendance ${value.toInt()} percent. Target $target percent."}) {
        val y=9.dp.toPx();val height=7.dp.toPx()
        drawRoundRect(if(dark)Color(0xFF39423A) else line,Offset(0f,y),Size(size.width,height),cornerRadius=androidx.compose.ui.geometry.CornerRadius(height))
        if(progress>0)drawRoundRect(if(dark)Lime else ink,Offset(0f,y),Size(size.width*progress/100,height),cornerRadius=androidx.compose.ui.geometry.CornerRadius(height))
        val x=size.width*target/100;drawLine(if(dark)Cream else quiet,Offset(x,y-3.dp.toPx()),Offset(x,y+height+3.dp.toPx()),1.dp.toPx())
    }
}
@Composable fun DayScreen(data: AppData, update: ((AppData)->AppData)->Unit, goWeek: ()->Unit, goSubjects: ()->Unit, markAll: (LocalDate)->Unit, requestedDate: String? = null, consumeDate: ()->Unit = {}) {
    var selected by rememberSaveable { mutableStateOf(LocalDate.now().toString()) };val date=LocalDate.parse(selected);val today=LocalDate.now()
    LaunchedEffect(requestedDate){requestedDate?.let{selected=it;consumeDate()}}
    var add by remember { mutableStateOf(false) };val context=LocalContext.current;val total=totals(data)
    val off=dayOffReason(data,date)
    val closed=selected in data.daysOff
    val periods=dayPeriods(data,date)
    val done=periods.count{p->data.entries.any{it.key=="$selected/${p.id}" && it.status!="unmarked"}}
    LazyColumn(Modifier.fillMaxSize().background(Paper),contentPadding=PaddingValues(bottom=24.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal=24.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically){AwareBrand(color=Ink,markColor=Ink);Spacer(Modifier.weight(1f));ThemeToggle()}
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    val profile=data.profile!!
                    Text(profile.name,color=Ink,fontSize=23.sp,lineHeight=29.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.5).sp)
                    Text(
                        listOfNotNull("Semester ${profile.semester}",profile.year.takeIf{it.isNotBlank()}?.let{"$it admission"}).joinToString("  ·  "),
                        color=Quiet,fontSize=14.sp,lineHeight=21.sp,fontWeight=FontWeight.Medium
                    )
                }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Charcoal).padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("Overall attendance · Goal ${data.target}%",color=DarkQuiet,fontSize=13.sp)
                    if(total.held==0) {
                        Text("Ready when you are.",color=Cream,fontSize=20.sp,lineHeight=27.sp,fontWeight=FontWeight.Bold)
                    } else {
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            Text(percent(total),color=Cream,fontSize=32.sp,lineHeight=40.sp,fontWeight=FontWeight.Bold)
                            Text("%",color=Lime,fontSize=20.sp)
                        }
                        Text("${total.attended} / ${total.held} periods · ${forecastText(total,data.target)}",color=Cream,fontSize=13.sp,lineHeight=19.sp)
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal=24.dp)) {
                AttendanceCalendar(date, data){selected=it.toString()}
                Row(Modifier.fillMaxWidth().padding(top=4.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically){Text(if(date==today)"Today’s classes" else "Attendance history",fontSize=20.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Text("$done / ${periods.size} marked",fontSize=13.sp,color=Quiet)}
                if(periods.isNotEmpty()) {
                    val marks=data.entries.filter { it.date==selected }
                    Text("${marks.count{it.status=="present"}} present · ${marks.count{it.status=="absent"}} absent · ${marks.count{it.status=="cancelled"}} cancelled · ${periods.size-done} unmarked",color=Quiet,fontSize=12.sp,lineHeight=19.sp)
                    if(date<=today && !closed && inSemester(data,date) && done<periods.size) TextButton({markAll(date)},contentPadding=PaddingValues(0.dp)) { Text("Mark all present",fontWeight=FontWeight.SemiBold) }
                }
                if(date>today) Text("Upcoming classes · marking opens on this date",color=Quiet,fontSize=13.sp)
            }
        }
        if(!inSemester(data,date) && periods.isNotEmpty())item{Note("Outside semester · saved records are kept for review and correction.")}
        if(periods.isEmpty())item{
            Column(Modifier.padding(horizontal=24.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                Text(if(off=="Outside semester")"Outside semester" else if(off!=null)"$off · Day off" else "Make room for your classes.",fontSize=20.sp,lineHeight=27.sp,fontWeight=FontWeight.Bold)
                Text(if(closed)"This date is excluded from your attendance. Remove the day off to restore its records." else if(off=="Outside semester")"Working days: ${semesterDateSummary(data.semesterDates)}. Change these dates in your profile if needed." else if(off!=null)"No regular classes today. Add an extra class if you need to." else "Set up your weekly timetable once. Your classes will appear here each day.",fontSize=14.sp,lineHeight=22.sp,color=Quiet)
                if(off==null)Primary("Set up my week",Modifier.fillMaxWidth(),dark=true,action=goWeek)
            }
        }
        items(periods,key={it.id}){p->
            val e=data.entries.find{it.key=="$selected/${p.id}"};val effective=p.copy(subject=e?.subject?:p.subject,time=e?.time?.ifEmpty{p.time}?:p.time)
            ClassRow(data,effective,e?.status?.takeUnless{it=="unmarked"},date<=today){status->update{mark(it,effective,date,status)}}
        }
        item {
            Column(Modifier.padding(horizontal=24.dp)) {
                DayOffControl(date,data,update)
                Spacer(Modifier.height(8.dp));TextButton({if(data.subjects.isEmpty())goSubjects()else add=true},enabled=date<=today && !closed && inSemester(data,date),contentPadding=PaddingValues(0.dp)){Text("+  Add an extra class",fontWeight=FontWeight.Bold)}
                Note("Tap a selected status to undo. Unmarked and cancelled periods are excluded from the percentage.")
            }
        }
    }
    if(add)PeriodEditor(data,null,false,date.dayOfWeek.value,date,{add=false},{added->update{it.copy(periods=it.periods+added)};add=false})
}
@Composable fun ClassRow(data: AppData, period: Period, status: String?, enabled: Boolean = true, mark: (String)->Unit) {
    val s=data.subjects.find{it.id==period.subject};val i=data.subjects.indexOfFirst{it.id==period.subject}.coerceAtLeast(0)
    Column(Modifier.padding(horizontal=24.dp)) {
        HorizontalDivider(color=Line)
        Row(Modifier.padding(top=14.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            SubjectTag(i)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){Text(s?.name?:"Subject",fontWeight=FontWeight.SemiBold,fontSize=16.sp);Text("${period.time} · ${status?.replaceFirstChar{it.uppercase()} ?: "Unmarked"}",color=if(status=="absent")Red else Quiet,fontFamily=Mono,fontSize=13.sp)}
            if(status!=null)Text(if(status=="present")"✓" else if(status=="absent")"−" else "·",color=if(status=="absent")Red else Quiet,fontSize=21.sp)
        }
        val largeText=androidx.compose.ui.platform.LocalDensity.current.fontScale>1.3f
        val choices=listOf("present" to "Present","absent" to "Absent","cancelled" to "Cancelled")
        if(largeText) Column(Modifier.fillMaxWidth().padding(bottom=12.dp)) {
            choices.forEach { (key,label) -> AttendanceChoice(key,label,status,enabled,Modifier.fillMaxWidth(),mark) }
        } else Row(Modifier.fillMaxWidth().padding(bottom=12.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            choices.forEach { (key,label) -> AttendanceChoice(key,label,status,enabled,Modifier.weight(1f),mark) }
        }
    }
}
@Composable private fun AttendanceChoice(key: String,label: String,status: String?,enabled: Boolean,modifier: Modifier,mark: (String)->Unit) {
    val haptic=androidx.compose.ui.platform.LocalView.current
    val chosen=status==key
    val bg by animateColorAsState(if(chosen)when(key){"present"->Lime;"absent"->if(LocalNight.current)Color(0xFF582D25)else Color(0xFFF3DCD4);else->Line}else Panel,label="attendance state")
    FilterChip(chosen,{haptic.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);mark(key)},enabled=enabled,label={Text(label,fontSize=13.sp,fontWeight=if(chosen)FontWeight.Bold else FontWeight.Normal)},modifier=modifier.heightIn(min=48.dp),shape=RoundedCornerShape(12.dp),border=null,colors=FilterChipDefaults.filterChipColors(containerColor=bg,selectedContainerColor=bg,labelColor=Quiet,selectedLabelColor=if(key=="absent")Red else if(key=="present")Charcoal else Ink))
}
@Composable fun SubjectsScreen(data: AppData, update: ((AppData)->AppData)->Unit, overview: ()->Unit = {}) {
    var syllabus by remember { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) };var editor by rememberSaveable{mutableStateOf(false)}
    val editing=data.subjects.find{it.id==editingId}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=24.dp,vertical=8.dp)) {
        item{PageHeading("SEMESTER ${data.profile!!.semester}","Subjects."){AddButton("Add"){editingId=null;editor=true}}}
        item{TextButton(overview){Text("Semester overview",fontWeight=FontWeight.SemiBold)}}
        item{AddButton("Choose from syllabus"){syllabus=true};Spacer(Modifier.height(16.dp))}
        if(data.subjects.isEmpty())item{EmptyState("01","Start with a subject.","Your subject totals and forecasts will live here.","Add a subject"){editor=true}}
        items(data.subjects,key={it.id}){s->val t=totals(data,s.id);val i=data.subjects.indexOf(s)
            Column(Modifier.fillMaxWidth().padding(bottom=12.dp).clip(RoundedCornerShape(16.dp)).background(Panel).clickable{editingId=s.id;editor=true}.padding(16.dp)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){SubjectTag(i);Text(s.name,Modifier.weight(1f),fontSize=17.sp,fontWeight=FontWeight.Bold);SmallGlyph("arrow",Quiet)}
                Row(Modifier.fillMaxWidth().padding(top=8.dp,bottom=2.dp),verticalAlignment=Alignment.Bottom){Text(percent(t),fontSize=26.sp,fontWeight=FontWeight.SemiBold);Text("%",fontSize=20.sp,color=Quiet,modifier=Modifier.padding(start=4.dp,bottom=5.dp))}
                Text("${t.attended} attended / ${t.held} held",fontSize=13.sp,color=Quiet)
                Text((if(t.held>0 && t.percent!!<data.target)"Below target · " else "")+forecastText(t,data.target),modifier=Modifier.padding(top=6.dp),fontSize=13.sp,lineHeight=21.sp,color=if((t.percent?:100.0)<data.target)Red else Quiet)
            }
        }
        item{Note("Tap a subject to edit starting counts. Syllabus names are fixed; custom subjects can be renamed. Overall attendance is weighted by periods, not by subject percentages.")}
    }
    if(syllabus)SyllabusPicker(data.profile!!,data.subjects,{syllabus=false}){subjects->update{it.copy(subjects=it.subjects+subjects)}}
    if(editor)SubjectEditor(editing,data.subjects,{editor=false}){s->update{d->d.copy(subjects=if(editing==null)d.subjects+s else d.subjects.map{if(it.id==s.id)s else it})};editor=false}
}
@Composable fun WeekScreen(data: AppData, update: ((AppData)->AppData)->Unit, goSubjects: ()->Unit) {
    var day by rememberSaveable { mutableIntStateOf(LocalDate.now().dayOfWeek.value) };var editor by rememberSaveable{mutableStateOf(false)};var editingId by rememberSaveable{mutableStateOf<String?>(null)}
    val editing=data.periods.find{it.id==editingId}
    var importing by rememberSaveable { mutableStateOf(false) }
    var copying by remember { mutableStateOf<List<Period>?>(null) }
    var datesEditor by rememberSaveable { mutableStateOf(false) }
    val periods=data.periods.filter{it.once.isEmpty()&&it.weekday==day}.sortedBy{it.time}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=24.dp,vertical=8.dp)) {
        item{PageHeading("YOUR REPEATING SCHEDULE","The week."){if(day<6)AddButton("Period"){if(data.subjects.isEmpty())goSubjects()else{editingId=null;editor=true}}}}
        item{
            Row(Modifier.fillMaxWidth().padding(bottom=24.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){(1..7).forEach{d->val chosen=day==d
                Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if(chosen)Charcoal else Panel).clickable{day=d}.padding(vertical=17.dp),contentAlignment=Alignment.Center){Text(java.time.DayOfWeek.of(d).name.take(2),color=if(chosen)Lime else Quiet,fontFamily=Mono,fontSize=13.sp,fontWeight=FontWeight.Bold)}
            }}}
        item{Row(Modifier.fillMaxWidth().padding(bottom=18.dp),horizontalArrangement=Arrangement.SpaceBetween){Micro(java.time.DayOfWeek.of(day).name);Micro(if(day>=6)"DAY OFF" else counted(periods.size,"period"))}}
        item{TextButton({datesEditor=true}){Text("Working days · ${semesterDateSummary(data.semesterDates)}")}}
        item{TextButton({importing=true}){Text("Import timetable CSV")}}
        if(day<6 && periods.isNotEmpty())item{TextButton({copying=periods}){Text("Copy this day to…")}}
        if(day>=6)item{Note("Weekends are off. Weekly Saturday and Sunday periods are paused; record any special class from Day.")}
        if(periods.isEmpty() && day<6)item{EmptyState("—","An open ${java.time.DayOfWeek.of(day).name.lowercase().replaceFirstChar{it.uppercase()}}.","Add the periods you attend each week. They’ll appear automatically in your daily register.","Add a period"){if(data.subjects.isEmpty())goSubjects()else{editingId=null;editor=true}}}
        items(periods,key={it.id}){p->
            HorizontalDivider(color=Line)
            Column(Modifier.fillMaxWidth().clickable{editingId=p.id;editor=true}.padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text(data.subjects.find{it.id==p.subject}?.name?:"Subject",Modifier.weight(1f),fontWeight=FontWeight.SemiBold,fontSize=16.sp)
                    IconButton({copying=listOf(p)},Modifier.semantics{contentDescription="Copy ${data.subjects.find{it.id==p.subject}?.name ?: "period"} at ${p.time}"}){SmallGlyph("copy",Quiet)}
                }
                Text("${periodRange(p)} · ${if(p.everyWeeks==2)"Alternate weeks" else "Weekly"} · from ${p.start}",fontSize=13.sp,color=Quiet)
            }
        }
        item{Note("Tap a period to edit it. Use its copy icon to add it to other weekdays. Each consecutive period can be marked separately.")}
    }
    if(editor)PeriodEditor(data,editing,true,day,LocalDate.now(),{editor=false},{added->update{d->d.copy(periods=d.periods.filterNot{it.id==editing?.id}+added)};editor=false},{p->update{d->d.copy(periods=d.periods.filterNot{it.id==p.id})}})
    if(datesEditor)SemesterDatesEditor(data,{datesEditor=false}){dates->update{it.copy(semesterDates=dates)}}
    if(importing)TimetableImportDialog(data,{importing=false}){raw->update{d->val result=reviewTimetable(raw,d);require(result.errors.isEmpty()){result.errors.joinToString("\n")};d.copy(periods=d.periods+result.periods)}}
    copying?.let { source -> CopyScheduleDialog(data,source,{copying=null}){days,from->update{d->d.copy(periods=d.periods+copySchedule(d,source,days,from))};copying=null} }
}
@Composable fun YouScreen(data: AppData, update: ((AppData)->AppData)->Unit, edit: ()->Unit, export: ()->Unit, restore: ()->Unit, undoLabel: String? = null, undo: ()->Unit = {}, account: ()->Unit = {}) {
    var datesEditor by rememberSaveable { mutableStateOf(false) }
    val p=data.profile!!;var targetEditor by rememberSaveable{mutableStateOf(false)};var target by rememberSaveable(data.target){mutableStateOf(data.target.toString())}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=24.dp,vertical=16.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
        item{Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Micro("PROFILE",modifier=Modifier.weight(1f));ThemeToggle()}}
        item{ProfileIdentity(p)}
        item{
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(18.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
                val details=listOf("Semester" to p.semester,"Admission" to p.year,"Scheme" to p.scheme.ifEmpty{"—"})
                if(androidx.compose.ui.platform.LocalDensity.current.fontScale>1.3f) Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    details.forEach { (label,value) -> Text("$label · $value",fontSize=16.sp) }
                } else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    details.forEach { (label,value) -> Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){Micro(label);Text(value,fontSize=22.sp,fontWeight=FontWeight.SemiBold)} }
                }
                HorizontalDivider(color=Line)
                Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(onClick=edit),verticalAlignment=Alignment.CenterVertically){Text("Profile details",Modifier.weight(1f),fontSize=14.sp,fontWeight=FontWeight.SemiBold);SmallGlyph("arrow",Quiet)}
            }
        }
        item{
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).clickable{target=data.target.toString();targetEditor=true}.padding(18.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){Text("Attendance target",fontWeight=FontWeight.SemiBold,fontSize=15.sp);Text("Your personal planning goal",fontSize=12.sp,color=Quiet)}
                Text("${data.target}%",fontFamily=Mono,fontSize=24.sp,fontWeight=FontWeight.Medium)
                SmallGlyph("arrow",Quiet)
            }
        }
        item{SettingsRow("Semester working days",semesterDateSummary(data.semesterDates)){datesEditor=true}}
        if(undoLabel!=null)item{SettingsRow("Undo last edit",undoLabel,undo)}
        item{SettingsRow("Account & sync",AccountSession.username(LocalContext.current).ifEmpty{"Sign in or create an account"},account)}
        item{ReminderSettings(data)}
        item{
            Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
                Micro("BACKUP & RESTORE")
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(horizontal=18.dp)){
                    ProfileAction("Export backup","Save your records to a file",export)
                    HorizontalDivider(color=Line)
                    ProfileAction("Restore backup","Load a saved Aware file",restore)
                }
                BackupStatus()
            }
        }
        item{
            Column(Modifier.fillMaxWidth().padding(top=4.dp,bottom=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text("Developed By Mehdi Ali",fontSize=13.sp,fontWeight=FontWeight.Medium)
                Micro("AWARE / 0.14.0")
                Text("Independent CUSAT attendance companion. Confirm attendance requirements with your department.",color=Quiet,fontSize=13.sp,lineHeight=16.sp)
            }
        }
    }
    if(datesEditor)SemesterDatesEditor(data,{datesEditor=false}){dates->update{it.copy(semesterDates=dates)}}
    if(targetEditor)PresentDialog(onDismissRequest={targetEditor=false},title={Text("Your attendance target")},text={Column{Input("Target (%)",target,{target=it},numeric=true,max=2);Note("Set a target between 50% and 99%. It should be at least your department’s required minimum.")}},confirmButton={DialogAction({update{it.copy(target=target.toInt())};targetEditor=false},enabled=(target.toIntOrNull()?:0)in 50..99){Text("Save target")}},dismissButton={TextButton({targetEditor=false}){Text("Cancel")}})
}
@Composable fun SettingsRow(title: String, value: String, action: ()->Unit) {
    HorizontalDivider(color=Line)
    Row(Modifier.fillMaxWidth().clickable(onClick=action).padding(vertical=22.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){Text(title,fontWeight=FontWeight.SemiBold,fontSize=15.sp);Text(value,color=Quiet,fontSize=12.sp)};SmallGlyph("arrow",Quiet)}
}

@Composable private fun ProfileAction(title: String, subtitle: String, action: ()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=action).padding(vertical=16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){Text(title,fontSize=14.sp,fontWeight=FontWeight.SemiBold);Text(subtitle,fontSize=12.sp,color=Quiet)}
        SmallGlyph("arrow",Quiet)
    }
}

@Composable private fun BackupStatus() {
    val prefs=LocalContext.current.getSharedPreferences("backup_status",0)
    var stamp by remember{mutableLongStateOf(prefs.getLong("last_export",0))}
    DisposableEffect(prefs){val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener{_,_->stamp=prefs.getLong("last_export",0)};prefs.registerOnSharedPreferenceChangeListener(listener);onDispose{prefs.unregisterOnSharedPreferenceChangeListener(listener)}}
    Text(if(stamp==0L)"No backup exported yet." else "Last exported ${java.time.Instant.ofEpochMilli(stamp).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm"))}",color=Quiet,fontSize=13.sp)
    Text("Saved on this device. Export a backup before changing phones or uninstalling.",color=Quiet,fontSize=12.sp,lineHeight=18.sp)
}
