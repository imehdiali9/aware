package `in`.present.attendance

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.*

data class ReminderPlan(val at: LocalDateTime, val date: LocalDate, val unmarked: Int)

fun reminderForDay(data: AppData, date: LocalDate, preferredTime: String? = null): ReminderPlan? {
    if(data.profile==null || date.dayOfWeek.value>=6 || date.toString() in data.daysOff) return null
    val schedule=periodsOn(data,date)
    if(schedule.isEmpty()) return null
    val unmarked=schedule.count { p -> data.entries.none { it.key=="$date/${p.id}" && it.status!="unmarked" } }
    if(unmarked==0) return null
    val end=schedule.maxOf { date.atTime(LocalTime.parse(it.time)).plusMinutes(it.minutes.toLong()) }
    val at=maxOf(end.plusMinutes(10),preferredTime?.let{date.atTime(LocalTime.parse(it))} ?: end.plusMinutes(10))
    return if(at.toLocalDate()!=date) null else ReminderPlan(at,date,unmarked)
}

fun nextReminder(data: AppData, now: LocalDateTime, notifiedDate: String = "", preferredTime: String? = null): ReminderPlan? {
    val first=maxOf(now.toLocalDate(),data.semesterDates.first.takeIf{it.isNotEmpty()}?.let{LocalDate.parse(it)} ?: now.toLocalDate())
    return (0L..370L).asSequence().mapNotNull { reminderForDay(data,first.plusDays(it),preferredTime) }
        .firstOrNull { it.date.toString()!=notifiedDate }
        ?.let { if(it.at<=now) it.copy(at=now.plusSeconds(5)) else it }
}

enum class ReminderSlot(val id:Int,val label:String,val defaultTime:String) {
    MORNING(501,"Morning","08:00"), AFTERNOON(502,"Afternoon","16:00")
}
fun slotReminder(data:AppData,date:LocalDate,time:String):ReminderPlan? {
    if(data.profile==null || date.dayOfWeek.value>=6 || date.toString() in data.daysOff)return null
    val periods=periodsOn(data,date)
    val missing=periods.count{p->data.entries.none{it.key=="$date/${p.id}" && it.status!="unmarked"}}
    return if(missing==0)null else ReminderPlan(date.atTime(LocalTime.parse(time)),date,missing)
}
fun nextSlotReminder(data:AppData,now:LocalDateTime,time:String,notified:String=""):ReminderPlan? {
    val first=maxOf(now.toLocalDate(),data.semesterDates.first.takeIf{it.isNotEmpty()}?.let{LocalDate.parse(it)}?:now.toLocalDate())
    return (0L..370L).asSequence().mapNotNull{slotReminder(data,first.plusDays(it),time)}
        .firstOrNull{it.date.toString()!=notified && it.at.plusHours(2)>now}
        ?.let{if(it.at<=now)it.copy(at=now.plusSeconds(5))else it}
}
object AttendanceReminders {
    private const val CHANNEL="attendance_reminders"
    private fun prefs(context:Context)=context.getSharedPreferences("reminders",Context.MODE_PRIVATE)
    fun time(context:Context,slot:ReminderSlot)=prefs(context).getString("time/${slot.name}",null)
        ?: if(slot==ReminderSlot.AFTERNOON)prefs(context).getString("time",null)?:slot.defaultTime else slot.defaultTime
    fun slotEnabled(context:Context,slot:ReminderSlot)=prefs(context).getBoolean("enabled/${slot.name}",true)
    fun setSlotEnabled(context:Context,slot:ReminderSlot,value:Boolean,data:AppData){prefs(context).edit().putBoolean("enabled/${slot.name}",value).apply();schedule(context,data)}
    fun setSlotTime(context:Context,slot:ReminderSlot,value:String,data:AppData){
        val parsed=LocalTime.parse(value);require(parsed.second==0 && parsed.nano==0)
        prefs(context).edit().putString("time/${slot.name}",value).apply();schedule(context,data)
    }
    fun preferredTime(context:Context):String?=time(context,ReminderSlot.AFTERNOON)
    fun setTime(context:Context,time:String?,data:AppData)=setSlotTime(context,ReminderSlot.AFTERNOON,time?:"16:00",data)
    fun enabled(context:Context)=prefs(context).getBoolean("enabled",false)
    fun precise(context:Context)=Build.VERSION.SDK_INT<31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    fun channel(context:Context){context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL,"Attendance reminders",NotificationManager.IMPORTANCE_DEFAULT).apply{description="Morning and afternoon checks for unmarked attendance."})}
    fun allowed(context:Context):Boolean {
        val manager=context.getSystemService(NotificationManager::class.java)
        return (Build.VERSION.SDK_INT<33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) && manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance!=NotificationManager.IMPORTANCE_NONE
    }
    fun setEnabled(context:Context,value:Boolean,data:AppData){prefs(context).edit().putBoolean("enabled",value).apply();channel(context);schedule(context,data)}
    private fun pending(context:Context,id:Int,slot:String="")=PendingIntent.getBroadcast(context,id,Intent(context,AttendanceReminderReceiver::class.java).setAction("in.present.attendance.REMIND").putExtra("slot",slot),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun sentKey(context:Context,data:AppData,slot:ReminderSlot)="notified/${AccountSession.activeId(context)}/${data.curriculumKey}/${slot.name}"
    @Synchronized fun schedule(context:Context,data:AppData,now:LocalDateTime=LocalDateTime.now()) {
        val alarm=context.getSystemService(AlarmManager::class.java);val manager=context.getSystemService(NotificationManager::class.java)
        alarm.cancel(pending(context,491));manager.cancel(491)
        ReminderSlot.entries.forEach{slot->
            val intent=pending(context,slot.id,slot.name);alarm.cancel(intent)
            if(!enabled(context)||!allowed(context)||!slotEnabled(context,slot)||data.profile==null){manager.cancel(slot.id);return@forEach}
            if(slotReminder(data,now.toLocalDate(),time(context,slot))==null)manager.cancel(slot.id)
            val next=nextSlotReminder(data,now,time(context,slot),prefs(context).getString(sentKey(context,data,slot),"")?:"")?:return@forEach
            val stamp=next.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            try {if(precise(context))alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,stamp,intent)else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,stamp,intent)}
            catch(_:SecurityException){alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,stamp,intent)}
        }
    }
    @android.annotation.SuppressLint("MissingPermission")
    @Synchronized fun receive(context:Context,fire:Boolean,now:LocalDateTime=LocalDateTime.now(),slot:ReminderSlot?=null) {
        val data=Store(context).load()
        if(fire && enabled(context)&&allowed(context)) (slot?.let{listOf(it)}?:ReminderSlot.entries).forEach{part->
            val plan=slotReminder(data,now.toLocalDate(),time(context,part));val key=sentKey(context,data,part)
            if(slotEnabled(context,part)&&plan!=null&&plan.at<=now&&now<plan.at.plusHours(2)&&prefs(context).getString(key,"")!=plan.date.toString()){
                channel(context)
                val open=PendingIntent.getActivity(context,part.id,Intent(context,MainActivity::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val message=if(part==ReminderSlot.MORNING)"${counted(periodsOn(data,plan.date).size,"class","classes")} today. Remember to record your attendance." else "${counted(plan.unmarked,"period")} still unmarked. Tap to update your attendance."
                val notification=Notification.Builder(context,CHANNEL).setSmallIcon(R.drawable.ic_aware_foreground).setContentTitle(if(part==ReminderSlot.MORNING)"Your morning attendance check" else "Your afternoon attendance check").setContentText(message).setStyle(Notification.BigTextStyle().bigText(message)).setContentIntent(open).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build()
                context.getSystemService(NotificationManager::class.java).notify(part.id,notification)
                prefs(context).edit().putString(key,plan.date.toString()).commit()
            }
        }
        schedule(context,data,now)
    }
    @android.annotation.SuppressLint("MissingPermission")
    fun sendTest(context:Context):Boolean {
        channel(context);if(!allowed(context))return false
        val open=PendingIntent.getActivity(context,492,Intent(context,MainActivity::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        context.getSystemService(NotificationManager::class.java).notify(492,Notification.Builder(context,CHANNEL).setSmallIcon(R.drawable.ic_aware_foreground).setContentTitle("Aware reminders are working").setContentText("This is your test notification.").setContentIntent(open).setAutoCancel(true).build());return true
    }
}
class AttendanceReminderReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){val pending=goAsync();Thread{try{
        val slot=intent.getStringExtra("slot")?.let{runCatching{ReminderSlot.valueOf(it)}.getOrNull()}
        AttendanceReminders.receive(context,intent.action=="in.present.attendance.REMIND",slot=slot)
    }catch(e:Exception){android.util.Log.w("AwareReminder","Could not check attendance reminders",e)}finally{pending.finish()}}.start()}
}
@Composable fun ReminderSettings(data:AppData){
    val context=LocalContext.current;var enabled by remember{mutableStateOf(AttendanceReminders.enabled(context))}
    var allowed by remember{mutableStateOf(AttendanceReminders.allowed(context))};var exact by remember{mutableStateOf(AttendanceReminders.precise(context))}
    var revision by remember{mutableIntStateOf(0)};var picker by remember{mutableStateOf<ReminderSlot?>(null)};var testStatus by remember{mutableStateOf("")}
    val owner=LocalLifecycleOwner.current
    DisposableEffect(owner,data){val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_RESUME){allowed=AttendanceReminders.allowed(context);exact=AttendanceReminders.precise(context);AttendanceReminders.schedule(context,data)}};owner.lifecycle.addObserver(observer);onDispose{owner.lifecycle.removeObserver(observer)}}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->enabled=granted;AttendanceReminders.setEnabled(context,granted,data);allowed=AttendanceReminders.allowed(context)}
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){Text("Attendance reminders",Modifier.weight(1f),fontSize=15.sp);Switch(enabled,{value->if(value&&Build.VERSION.SDK_INT>=33&&context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)permission.launch(Manifest.permission.POST_NOTIFICATIONS)else{enabled=value;AttendanceReminders.setEnabled(context,value,data);allowed=AttendanceReminders.allowed(context)}})}
        if(enabled)key(revision){ReminderSlot.entries.forEach{slot->
            Row(verticalAlignment=Alignment.CenterVertically){TextButton({picker=slot},Modifier.weight(1f)){Text("${slot.label} · ${LocalTime.parse(AttendanceReminders.time(context,slot)).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))}")};Switch(AttendanceReminders.slotEnabled(context,slot),{AttendanceReminders.setSlotEnabled(context,slot,it,data);revision++})}
        }}
        Text("Morning and afternoon checks for unmarked classes. Weekends, days off and dates outside your semester are skipped.",fontSize=13.sp,lineHeight=20.sp,color=Quiet)
        Text(if(allowed)"Notifications allowed by Android" else "Notifications blocked by Android",fontSize=13.sp,color=Quiet)
        if(enabled&&!exact){Text("Android may delay reminders unless precise timing is allowed.",fontSize=13.sp,color=Quiet);TextButton({context.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,android.net.Uri.parse("package:${context.packageName}")))}){Text("Allow precise timing")}}
        TextButton({testStatus=if(AttendanceReminders.sendTest(context))"Test sent. Check your notification shade." else "Allow notifications in Android settings first."}){Text("Test notification")}
        if(testStatus.isNotEmpty())Text(testStatus,fontSize=13.sp,color=Quiet)
        if(!allowed)TextButton({context.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,context.packageName))}){Text("Notification settings")}
    }
    picker?.let{slot->PresentTimePicker(AttendanceReminders.time(context,slot),{picker=null},{AttendanceReminders.setSlotTime(context,slot,it,data);revision++},title="${slot.label} reminder")}
}
