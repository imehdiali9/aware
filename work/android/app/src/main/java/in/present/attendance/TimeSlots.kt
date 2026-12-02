package `in`.present.attendance

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

fun rememberTimeSlot(context: Context,time: String,minutes: Int) {
    val prefs=context.getSharedPreferences("time_slots",0)
    val items=(listOf("$time|$minutes")+(prefs.getString("recent","")?:"").split(",")).filter{it.isNotEmpty()}.distinct().take(8)
    prefs.edit().putString("recent",items.joinToString(",")).apply()
}
@Composable fun TimeSlotSuggestions(data: AppData,pick: (String,String)->Unit) {
    val prefs=LocalContext.current.getSharedPreferences("time_slots",0)
    val items=((prefs.getString("recent","")?:"").split(",")+data.periods.map{"${it.time}|${it.minutes}"}).distinct().filter{it.contains('|')}.take(8)
    if(items.isNotEmpty())Column {
        Text("Reuse a time slot",color=Quiet)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            items.forEach{slot->val parts=slot.split('|');SuggestionChip({pick(parts[0],parts[1])},label={Text("${parts[0]} · ${parts[1]} min")})}
        }
    }
}
