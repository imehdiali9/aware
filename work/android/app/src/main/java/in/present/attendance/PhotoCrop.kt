package `in`.present.attendance

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

fun photoCropRect(width: Int,height: Int,zoom: Float,x: Float,y: Float): Rect {
    val side=(minOf(width,height)/zoom.coerceIn(1f,4f)).roundToInt().coerceIn(1,minOf(width,height))
    val left=(x*width-side/2f).roundToInt().coerceIn(0,width-side)
    val top=(y*height-side/2f).roundToInt().coerceIn(0,height-side)
    return Rect(left,top,left+side,top+side)
}
fun cropProfilePhoto(source: Bitmap,rect: Rect): Bitmap {
    val cut=Bitmap.createBitmap(source,rect.left,rect.top,rect.width(),rect.height())
    val scaled=Bitmap.createScaledBitmap(cut,minOf(512,cut.width),minOf(512,cut.height),true)
    // Always return an owned bitmap; the preview must remain valid after saving/cancelling.
    val owned=if(scaled===source)scaled.copy(Bitmap.Config.ARGB_8888,false) else scaled
    if(cut!==source && cut!==scaled)cut.recycle()
    return owned
}

@Composable fun PhotoCropDialog(source: Bitmap,busy: Boolean=false,error: String="",close: ()->Unit,save: (Bitmap)->Unit) {
    var zoom by rememberSaveable{mutableFloatStateOf(1f)}
    var x by rememberSaveable{mutableFloatStateOf(.5f)};var y by rememberSaveable{mutableFloatStateOf(.5f)}
    var turns by rememberSaveable{mutableIntStateOf(0)}
    val rotated=remember(source,turns){if(turns==0)source else Bitmap.createBitmap(source,0,0,source.width,source.height,Matrix().apply{postRotate(turns*90f)},true)}
    val rect=photoCropRect(rotated.width,rotated.height,zoom,x,y)
    val currentRect by rememberUpdatedState(rect)
    fun move(dx: Float,dy: Float){
        val r=photoCropRect(rotated.width,rotated.height,zoom,x+dx,y+dy)
        x=r.exactCenterX()/rotated.width;y=r.exactCenterY()/rotated.height
    }
    PresentDialog({if(!busy)close()},title={Text("Adjust photo")},text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Drag to position. Pinch or use the slider to zoom.",fontSize=13.sp,color=Quiet)
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(31)).semantics{
            contentDescription="Profile picture crop preview"
            customActions=listOf(
                CustomAccessibilityAction("Move left"){move(-.05f,0f);true},CustomAccessibilityAction("Move right"){move(.05f,0f);true},
                CustomAccessibilityAction("Move up"){move(0f,-.05f);true},CustomAccessibilityAction("Move down"){move(0f,.05f);true})
        }.pointerInput(rotated,busy){if(!busy)detectTransformGestures{_,pan,scale,_->
            val r=currentRect
            zoom=(zoom*scale).coerceIn(1f,4f)
            x=(r.exactCenterX()-pan.x/size.width*r.width())/rotated.width
            y=(r.exactCenterY()-pan.y/size.height*r.height())/rotated.height
            val bounded=photoCropRect(rotated.width,rotated.height,zoom,x,y)
            x=bounded.exactCenterX()/rotated.width;y=bounded.exactCenterY()/rotated.height
        }}){
            drawImage(rotated.asImageBitmap(),srcOffset=IntOffset(rect.left,rect.top),srcSize=IntSize(rect.width(),rect.height()),dstSize=IntSize(size.width.roundToInt(),size.height.roundToInt()))
        }
        Text("Zoom",fontSize=13.sp,color=Quiet)
        Slider(zoom,{zoom=it;move(0f,0f)},valueRange=1f..4f,enabled=!busy,colors=SliderDefaults.colors(thumbColor=Ink,activeTrackColor=Ink,inactiveTrackColor=Panel),modifier=Modifier.semantics{contentDescription="Photo zoom"})
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            TextButton({turns=(turns+1)%4;x=.5f;y=.5f;zoom=1f},enabled=!busy){Text("Rotate")}
            TextButton({turns=0;x=.5f;y=.5f;zoom=1f},enabled=!busy){Text("Reset")}
        }
        if(error.isNotEmpty())Text(error,color=Red,fontSize=13.sp)
    }},confirmButton={DialogAction({save(cropProfilePhoto(rotated,rect))},enabled=!busy){Text(if(busy)"Saving…" else "Use photo")}},dismissButton={TextButton(close,enabled=!busy){Text("Cancel")}})
}
