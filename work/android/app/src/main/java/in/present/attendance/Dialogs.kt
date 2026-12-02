@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package `in`.present.attendance

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import java.time.ZoneOffset

@Composable fun PresentDialog(onDismissRequest: ()->Unit, title: @Composable ()->Unit, text: @Composable ()->Unit, confirmButton: @Composable ()->Unit, dismissButton: @Composable ()->Unit, containerColor: Color = Paper) {
    val landscape=LocalConfiguration.current.screenWidthDp>LocalConfiguration.current.screenHeightDp
    Dialog(onDismissRequest,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.padding(16.dp).widthIn(max=440.dp).fillMaxWidth().imePadding().heightIn(max=(LocalConfiguration.current.screenHeightDp-64).coerceAtLeast(200).dp),shape=RoundedCornerShape(20.dp),color=containerColor,contentColor=Ink,tonalElevation=0.dp) {
            Column(Modifier.padding(if(landscape)16.dp else 22.dp),verticalArrangement=Arrangement.spacedBy(if(landscape)12.dp else 20.dp)) {
                ProvideTextStyle(TextStyle(fontFamily=AwareFont,fontSize=if(landscape)20.sp else 24.sp,lineHeight=if(landscape)25.sp else 29.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.5).sp)){title()}
                HorizontalDivider(color=Line)
                Box(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
                    ProvideTextStyle(TextStyle(fontFamily=AwareFont,fontSize=14.sp,lineHeight=21.sp,color=Ink)){text()}
                }
                if(landscape) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)){confirmButton()}
                    Box(Modifier.weight(1f),contentAlignment=androidx.compose.ui.Alignment.Center){dismissButton()}
                } else Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    confirmButton()
                    Box(Modifier.fillMaxWidth(),contentAlignment=androidx.compose.ui.Alignment.Center){dismissButton()}
                }
            }
        }
    }
}

@Composable fun PresentDatePicker(value: String, close: ()->Unit, save: (String)->Unit, title: String = "Applies from") {
    var selected by remember { mutableStateOf(LocalDate.parse(value)) }
    var month by remember { mutableStateOf(java.time.YearMonth.from(selected)) }
    PresentDialog(close,title={Text(title)},text={Column {
        Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            TextButton({month=month.minusMonths(1)},Modifier.size(48.dp)){Text("‹",fontSize=24.sp)}
            Text(month.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy")),Modifier.weight(1f),textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            TextButton({month=month.plusMonths(1)},Modifier.size(48.dp)){Text("›",fontSize=24.sp)}
        }
        Row { listOf("M","T","W","T","F","S","S").forEach { Text(it,Modifier.weight(1f),textAlign=androidx.compose.ui.text.style.TextAlign.Center,color=Quiet,fontSize=11.sp) } }
        calendarDays(month).chunked(7).forEach { week -> Row(Modifier.fillMaxWidth()) {
            week.forEach { date ->
                if(date==null)Spacer(Modifier.weight(1f).height(44.dp)) else TextButton({selected=date},Modifier.weight(1f).height(44.dp),contentPadding=PaddingValues(0.dp),shape=RoundedCornerShape(10.dp),colors=ButtonDefaults.textButtonColors(containerColor=if(date==selected)Lime else Color.Transparent,contentColor=if(date==selected)Charcoal else Ink)) { Text(date.dayOfMonth.toString(),fontSize=13.sp,color=if(date==selected)Charcoal else Ink) }
            }
        } }
    }},confirmButton={DialogAction({save(selected.toString());close()}){Text("Use date")}},dismissButton={TextButton(close){Text("Cancel")}})
}

@Composable fun PresentTimePicker(value: String, close: ()->Unit, save: (String)->Unit, title: String = "Start time") {
    val parts=value.split(":");val state=rememberTimePickerState(parts[0].toInt(),parts[1].toInt(),true)
    PresentDialog(close,title={Text(title)},text={Box(Modifier.fillMaxWidth(),contentAlignment=androidx.compose.ui.Alignment.Center){TimeInput(state,colors=TimePickerDefaults.colors(containerColor=Paper,timeSelectorSelectedContainerColor=Panel,timeSelectorSelectedContentColor=Ink,timeSelectorUnselectedContainerColor=Panel,timeSelectorUnselectedContentColor=Ink))}},confirmButton={DialogAction({save(String.format(java.util.Locale.ROOT,"%02d:%02d",state.hour,state.minute));close()}){Text("Use time")}},dismissButton={TextButton(close){Text("Cancel")}})
}

@Composable fun DialogAction(onClick: ()->Unit, enabled: Boolean = true, content: @Composable androidx.compose.foundation.layout.RowScope.()->Unit) {
    Button(onClick,Modifier.fillMaxWidth().heightIn(min=50.dp),enabled=enabled,shape=RoundedCornerShape(12.dp),colors=ButtonDefaults.buttonColors(containerColor=Lime,contentColor=Charcoal,disabledContainerColor=Line,disabledContentColor=Quiet),content=content)
}
