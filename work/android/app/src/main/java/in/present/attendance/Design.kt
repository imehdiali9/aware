package `in`.present.attendance

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Charcoal = Color(0xFF171C19)
val Cream = Color(0xFFF5F6F0)
val Lime = Color(0xFFD5F35B)
val DarkQuiet = Color(0xFFA4AFA5)
// Use the original Android sans-serif consistently across screens and dialogs.
val AwareFont = FontFamily.SansSerif
val Mono = AwareFont
val AwareTypography = Typography(displayLarge=TextStyle(fontFamily=AwareFont,fontSize=52.sp,lineHeight=60.sp,fontWeight=FontWeight.Bold),
displayMedium=TextStyle(fontFamily=AwareFont,fontSize=44.sp,lineHeight=52.sp,fontWeight=FontWeight.Bold),
displaySmall=TextStyle(fontFamily=AwareFont,fontSize=36.sp,lineHeight=44.sp,fontWeight=FontWeight.Bold),
headlineLarge=TextStyle(fontFamily=AwareFont,fontSize=32.sp,lineHeight=40.sp,fontWeight=FontWeight.Bold),
headlineMedium=TextStyle(fontFamily=AwareFont,fontSize=28.sp,lineHeight=36.sp,fontWeight=FontWeight.Bold),
headlineSmall=TextStyle(fontFamily=AwareFont,fontSize=24.sp,lineHeight=32.sp,fontWeight=FontWeight.Bold),
titleLarge=TextStyle(fontFamily=AwareFont,fontSize=22.sp,lineHeight=30.sp,fontWeight=FontWeight.SemiBold),
titleMedium=TextStyle(fontFamily=AwareFont,fontSize=16.sp,lineHeight=24.sp,fontWeight=FontWeight.SemiBold),
titleSmall=TextStyle(fontFamily=AwareFont,fontSize=14.sp,lineHeight=22.sp,fontWeight=FontWeight.SemiBold),
bodyLarge=TextStyle(fontFamily=AwareFont,fontSize=16.sp,lineHeight=24.sp,fontWeight=FontWeight.Normal),
bodyMedium=TextStyle(fontFamily=AwareFont,fontSize=14.sp,lineHeight=22.sp,fontWeight=FontWeight.Normal),
bodySmall=TextStyle(fontFamily=AwareFont,fontSize=13.sp,lineHeight=20.sp,fontWeight=FontWeight.Normal),
labelLarge=TextStyle(fontFamily=AwareFont,fontSize=14.sp,lineHeight=20.sp,fontWeight=FontWeight.SemiBold),
labelMedium=TextStyle(fontFamily=AwareFont,fontSize=13.sp,lineHeight=18.sp,fontWeight=FontWeight.Medium),
labelSmall=TextStyle(fontFamily=AwareFont,fontSize=12.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium))
val LocalNight = staticCompositionLocalOf { false }
val Ink: Color @Composable get() = if(LocalNight.current) Cream else Charcoal
val Paper: Color @Composable get() = if(LocalNight.current) Color(0xFF121713) else Cream
val Quiet: Color @Composable get() = if(LocalNight.current) Color(0xFFABB6AC) else Color(0xFF69736B)
val Line: Color @Composable get() = if(LocalNight.current) Color(0xFF354137) else Color(0xFFDEE2D8)
val Red: Color @Composable get() = if(LocalNight.current) Color(0xFFFFB4A4) else Color(0xFFA64232)
val Panel: Color @Composable get() = if(LocalNight.current) Color(0xFF232D25) else Color(0xFFE9EDE3)

@Composable fun PresentTheme(content: @Composable () -> Unit) {
    val prefs=LocalContext.current.getSharedPreferences("appearance",0)
    var mode by remember { mutableStateOf(prefs.getString("mode","System")!!) }
    DisposableEffect(prefs) {
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,_->mode=prefs.getString("mode","System")!! }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val night=mode=="Dark" || (mode=="System" && isSystemInDarkTheme())
    CompositionLocalProvider(LocalNight provides night) {
        val colors=if(night) darkColorScheme(primary=Lime,onPrimary=Charcoal,secondary=Lime,onSecondary=Charcoal,surface=Paper,onSurface=Ink,background=Paper,onBackground=Ink,surfaceVariant=Panel,onSurfaceVariant=Quiet,outline=Quiet,error=Red)
        else lightColorScheme(primary=Ink,onPrimary=Paper,secondary=Lime,onSecondary=Charcoal,surface=Paper,onSurface=Ink,background=Paper,onBackground=Ink,surfaceVariant=Panel,onSurfaceVariant=Quiet,outline=Quiet,error=Red)
        MaterialTheme(colorScheme=colors,typography=AwareTypography,content=content)
    }
}
@Composable fun Micro(text: String, color: Color = Quiet, modifier: Modifier = Modifier) { Text(text.uppercase(), modifier, color, fontFamily = Mono, fontSize = 12.sp, letterSpacing = .3.sp, fontWeight = FontWeight.Medium) }
@Composable fun Title(text: String, color: Color = Ink, size: Int = 34) { Text(text, color = color, fontSize = size.sp, letterSpacing = (-1.3).sp, lineHeight = (size + 3).sp, fontWeight = FontWeight.Bold) }
@Composable fun Primary(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, dark: Boolean = false, action: () -> Unit) {
    Button(action, modifier.heightIn(min = 54.dp), enabled = enabled, shape = RoundedCornerShape(15.dp), colors = ButtonDefaults.buttonColors(containerColor = if (dark) Lime else Ink, contentColor = if (dark) Charcoal else Paper)) {
        Text(text, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold); SmallGlyph("arrow",if(dark)Charcoal else Paper)
    }
}
@Composable fun PageHeading(kicker: String, title: String, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 25.dp, bottom = 25.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) { Micro(kicker); Title(title) }; Row(verticalAlignment=Alignment.CenterVertically) { trailing?.invoke(); ThemeToggle() }
    }
}
@Composable fun AddButton(label: String, action: () -> Unit) {
    FilledTonalButton(action, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.filledTonalButtonColors(containerColor = Lime, contentColor = Charcoal), contentPadding = PaddingValues(horizontal = 15.dp), modifier = Modifier.heightIn(min = 48.dp)) { Text("+  $label", fontWeight = FontWeight.Bold) }
}
@Composable fun EmptyState(number: String, title: String, body: String, actionLabel: String, action: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(number, color = Color(0xFFBAC2B6), fontFamily = Mono, fontSize = 52.sp, letterSpacing = (-4).sp)
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.6).sp)
        Text(body, color = Quiet, fontSize = 14.sp, lineHeight = 21.sp)
        TextButton(action, contentPadding = PaddingValues(0.dp)) { Text("$actionLabel  ↗", color = Ink, fontWeight = FontWeight.Bold) }
    }
}
@Composable fun NavGlyph(index: Int, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(22.dp)) {
        val w = size.width; val h = size.height; val stroke = 1.7.dp.toPx()
        fun line(x1: Float,y1: Float,x2: Float,y2: Float) = drawLine(color, Offset(x1*w,y1*h),Offset(x2*w,y2*h),stroke, StrokeCap.Round)
        when(index) {
            0 -> { drawRect(color, Offset(w*.15f,h*.22f), androidx.compose.ui.geometry.Size(w*.7f,h*.65f), style=Stroke(stroke));line(.15f,.43f,.85f,.43f);line(.33f,.12f,.33f,.3f);line(.67f,.12f,.67f,.3f);line(.33f,.64f,.47f,.76f);line(.47f,.76f,.7f,.55f) }
            1 -> { line(.2f,.2f,.2f,.82f);line(.2f,.82f,.85f,.82f);line(.4f,.63f,.4f,.77f);line(.6f,.43f,.6f,.77f);line(.8f,.17f,.8f,.77f) }
            2 -> { for(y in listOf(.22f,.5f,.78f)){line(.32f,y,.85f,y);drawCircle(color,2.dp.toPx(),Offset(.14f*w,y*h))} }
            3 -> { drawCircle(color,w*.18f,Offset(w*.5f,h*.3f), style=Stroke(stroke));drawPath(Path().apply{moveTo(.15f*w,.86f*h);cubicTo(.15f*w,.49f*h,.85f*w,.49f*h,.85f*w,.86f*h)},color,style=Stroke(stroke,cap=StrokeCap.Round)) }
        }
    }
}
@Composable fun BottomNav(selected: Int, change: (Int) -> Unit) {
    val animDuration = if (ValueAnimator.areAnimatorsEnabled()) 200 else 0
    Column(Modifier.background(Paper)) {
        HorizontalDivider(color = Line)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            listOf("Day", "Subjects", "Week", "You").forEachIndexed { i, label ->
                val active = i == selected
                val pillBg by animateColorAsState(
                    targetValue = if (active) Lime else Color.Transparent,
                    animationSpec = tween(durationMillis = animDuration, easing = FastOutSlowInEasing),
                    label = "navPillBg"
                )
                val glyphColor by animateColorAsState(
                    targetValue = if (active) Charcoal else Quiet,
                    animationSpec = tween(durationMillis = animDuration, easing = FastOutSlowInEasing),
                    label = "navGlyphColor"
                )
                val labelColor by animateColorAsState(
                    targetValue = if (active) Ink else Quiet,
                    animationSpec = tween(durationMillis = animDuration, easing = FastOutSlowInEasing),
                    label = "navLabelColor"
                )
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).selectable(selected=active,role=androidx.compose.ui.semantics.Role.Tab,onClick={change(i)}).padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.clip(RoundedCornerShape(9.dp)).background(pillBg).padding(horizontal = 17.dp, vertical = 4.dp)) { NavGlyph(i, glyphColor) }
                    Text(label, maxLines=1, fontSize = (12f * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtMost(1.3f) / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp, color = labelColor, fontWeight = if(active)FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}
@Composable fun SubjectTag(index: Int) { Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(listOf(Lime,Color(0xFFDBE7F0),Color(0xFFE8DDD2),Color(0xFFE2DDF0))[index%4]),contentAlignment=Alignment.Center){Text(String.format(java.util.Locale.ROOT,"%02d",index+1),fontFamily=Mono,fontSize=12.sp,fontWeight=FontWeight.Bold,color=Charcoal)} }
@Composable fun Note(text: String) { Text(text, color = Quiet, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(vertical = 12.dp)) }

