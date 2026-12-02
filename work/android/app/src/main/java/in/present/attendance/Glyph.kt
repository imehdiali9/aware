package `in`.present.attendance

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp

@Composable fun SmallGlyph(kind: String, color: Color = Ink, modifier: Modifier = Modifier) {
    Canvas(modifier.size(20.dp)) {
        fun line(x1: Float,y1: Float,x2: Float,y2: Float)=drawLine(color,Offset(size.width*x1,size.height*y1),Offset(size.width*x2,size.height*y2),1.7.dp.toPx(),StrokeCap.Round)
        when(kind) {
            "photo" -> {line(.15f,.3f,.85f,.3f);line(.85f,.3f,.85f,.8f);line(.85f,.8f,.15f,.8f);line(.15f,.8f,.15f,.3f);line(.3f,.3f,.4f,.17f);line(.4f,.17f,.6f,.17f);line(.6f,.17f,.7f,.3f);drawCircle(color,size.width*.16f,Offset(size.width*.5f,size.height*.55f),style=androidx.compose.ui.graphics.drawscope.Stroke(1.4.dp.toPx()))}
            "down" -> {line(.25f,.4f,.5f,.65f);line(.5f,.65f,.75f,.4f)}
            "close" -> {line(.3f,.3f,.7f,.7f);line(.7f,.3f,.3f,.7f)}
            "copy" -> {line(.35f,.35f,.8f,.35f);line(.8f,.35f,.8f,.85f);line(.8f,.85f,.35f,.85f);line(.35f,.85f,.35f,.35f);line(.2f,.65f,.2f,.2f);line(.2f,.2f,.65f,.2f)}
            else -> {line(.25f,.75f,.75f,.25f);line(.35f,.25f,.75f,.25f);line(.75f,.25f,.75f,.65f)}
        }
    }
}
