package `in`.present.attendance

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

@Composable fun ThemeToggle(color: Color = Ink) {
    val night=LocalNight.current
    val prefs=LocalContext.current.getSharedPreferences("appearance",0)
    val animate=ValueAnimator.areAnimatorsEnabled()
    IconButton(onClick={prefs.edit().putString("mode",if(night)"Light" else "Dark").apply()},modifier=Modifier.size(48.dp).semantics { contentDescription=if(night)"Switch to light mode" else "Switch to dark mode" }) {
        AnimatedContent(night,transitionSpec={
            (fadeIn(tween(if(animate)220 else 0))+scaleIn(animationSpec=tween(if(animate)220 else 0),initialScale=.65f)) togetherWith
                (fadeOut(tween(if(animate)140 else 0))+scaleOut(animationSpec=tween(if(animate)140 else 0),targetScale=.65f))
        },label="sun and moon") { showSun ->
            Canvas(Modifier.size(22.dp)) {
                val unit=size.width/24f;val stroke=1.7f*unit
                if(showSun) {
                    drawCircle(color,4f*unit,style=Stroke(stroke))
                    repeat(8) { i -> val angle=i*Math.PI/4
                        drawLine(color,center+Offset((cos(angle)*8*unit).toFloat(),(sin(angle)*8*unit).toFloat()),center+Offset((cos(angle)*10*unit).toFloat(),(sin(angle)*10*unit).toFloat()),stroke,StrokeCap.Round)
                    }
                } else {
                    val moon=Path().apply {
                        moveTo(16*unit,3*unit)
                        cubicTo(5*unit,-1*unit,-1*unit,14*unit,8*unit,20*unit)
                        cubicTo(14*unit,24*unit,22*unit,19*unit,22*unit,14*unit)
                        cubicTo(12*unit,18*unit,8*unit,7*unit,16*unit,3*unit)
                        close()
                    }
                    drawPath(moon,color,style=Stroke(stroke,cap=StrokeCap.Round))
                }
            }
        }
    }
}

@Composable fun OpeningAnimation(content: @Composable ()->Unit) {
    var finished by rememberSaveable { mutableStateOf(false) }
    val reveal=remember { Animatable(0f) }
    val exit=remember { Animatable(0f) }
    val appAlpha by animateFloatAsState(if(finished)1f else 0f,tween(if(ValueAnimator.areAnimatorsEnabled())180 else 0),label="opening content")
    LaunchedEffect(Unit) {
        if(!finished) {
            if(ValueAnimator.areAnimatorsEnabled()) {
                reveal.animateTo(1f,tween(420,easing=FastOutSlowInEasing))
                exit.animateTo(1f,tween(220))
            }
            finished=true
        }
    }
    if(finished)Box(Modifier.fillMaxSize().graphicsLayer { alpha=appAlpha }) { content() } else Box(Modifier.fillMaxSize().background(Charcoal),contentAlignment=Alignment.Center) {
        Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.graphicsLayer {
            alpha=reveal.value*(1-exit.value)
            translationY=(1-reveal.value)*18.dp.toPx()
            scaleX=.94f+.06f*reveal.value;scaleY=scaleX
        }) {
            AwareBrand(large=true)
        }
    }
}
