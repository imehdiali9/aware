package `in`.present.attendance

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable fun AwareBrand(large: Boolean = false, color: androidx.compose.ui.graphics.Color = Cream, markColor: androidx.compose.ui.graphics.Color = Lime) {
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(if(large)8.dp else 2.dp)) {
        Image(painterResource(R.drawable.ic_aware_foreground),contentDescription=null,colorFilter=androidx.compose.ui.graphics.ColorFilter.tint(markColor),modifier=Modifier.size(if(large)80.dp else 42.dp))
        Text("Aware",color=color,fontSize=if(large)44.sp else 24.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1).sp)
    }
}
