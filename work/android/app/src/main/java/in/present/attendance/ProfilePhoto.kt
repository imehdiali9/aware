package `in`.present.attendance

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.AtomicFile
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File

class ProfilePhotoStore(context: Context) {
    private val file=AtomicFile(File(AccountFiles.directory(context),"profile-photo.jpg"))
    fun load(): Bitmap? = runCatching { file.openRead().use { BitmapFactory.decodeStream(it) } }.getOrNull()
    fun remove() { file.delete() }
    fun read(context: Context,uri: Uri): Bitmap {
        val bytes=context.contentResolver.openInputStream(uri)?.use { input ->
            val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192)
            while(true){val count=input.read(buffer);if(count<0)break;require(out.size()+count<=15_000_000){"Choose a photo smaller than 15 MB."};out.write(buffer,0,count)}
            out.toByteArray()
        } ?: error("Could not open this photo.")
        return decodePhoto(bytes)
    }
    fun decodePhoto(bytes: ByteArray): Bitmap {
        require(bytes.size<=15_000_000){"Choose a photo smaller than 15 MB."}
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
        require(bounds.outWidth in 1..30000 && bounds.outHeight in 1..30000){"Choose a valid image."}
        var sample=1
        while(maxOf(bounds.outWidth,bounds.outHeight)/sample>1024)sample*=2
        val decoded=BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=sample}) ?: error("Could not read this image.")
        val orientation=runCatching{ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION,1)}.getOrDefault(1)
        val matrix=Matrix().apply{when(orientation){2->setScale(-1f,1f);3->setRotate(180f);4->setScale(1f,-1f);5->{setRotate(90f);postScale(-1f,1f)};6->setRotate(90f);7->{setRotate(-90f);postScale(-1f,1f)};8->setRotate(-90f)}}
        val oriented=Bitmap.createBitmap(decoded,0,0,decoded.width,decoded.height,matrix,true)
        if(oriented!==decoded)decoded.recycle()
        return oriented
    }
    fun save(bytes: ByteArray) {
        val source=decodePhoto(bytes)
        try { save(source) } finally { source.recycle() }
    }
    fun save(source: Bitmap) {
        val oriented=source
        val side=minOf(oriented.width,oriented.height)
        val cropped=Bitmap.createBitmap(oriented,(oriented.width-side)/2,(oriented.height-side)/2,side,side)
        val scaled=Bitmap.createScaledBitmap(cropped,minOf(side,512),minOf(side,512),true)
        try {
            val output=file.startWrite()
            try { check(scaled.compress(Bitmap.CompressFormat.JPEG,90,output));file.finishWrite(output) }
            catch(e: Exception){file.failWrite(output);throw e}
        } finally { listOf(cropped,scaled).distinct().filter{it!==source}.forEach{it.recycle()} }
    }
}

@Composable fun ProfileIdentity(profile: Profile) {
    val context=LocalContext.current;val store=remember{ProfilePhotoStore(context)};val scope=rememberCoroutineScope()
    var photo by remember{mutableStateOf<Bitmap?>(null)}
    var loading by remember{mutableStateOf(true)};var error by remember{mutableStateOf("")}
    var menu by remember{mutableStateOf(false)}
    var draftPath by rememberSaveable{mutableStateOf<String?>(null)}
    var draft by remember{mutableStateOf<Bitmap?>(null)}
    LaunchedEffect(Unit){photo=withContext(Dispatchers.IO){store.load()};loading=false}
    LaunchedEffect(draftPath){
        draft=draftPath?.let{withContext(Dispatchers.IO){BitmapFactory.decodeFile(it)}}
        if(draftPath!=null && draft==null){error="Could not reopen the photo. Please choose it again.";draftPath=null}
    }
    fun closeCrop(){draftPath?.let{File(it).delete()};draftPath=null;draft=null}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->if(uri!=null)scope.launch{
        loading=true;error=""
        try {
            draftPath=withContext(Dispatchers.IO){
                val source=store.read(context,uri)
                val file=File.createTempFile("photo-crop-",".png",context.cacheDir)
                try {file.outputStream().use{check(source.compress(Bitmap.CompressFormat.PNG,100,it))};file.absolutePath}
                catch(e:Exception){file.delete();throw e} finally{source.recycle()}
            }
        } catch(e:Exception){error=e.message?:"Could not open this photo. Your previous photo was kept."}
        finally{loading=false}
    }}
    val avatar: @Composable ()->Unit = {
        Box {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Lime).clickable(enabled=!loading){menu=true}.semantics{contentDescription="Change profile picture"},contentAlignment=Alignment.Center) {
                photo?.let{Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)} ?: Text(profile.name.trim().split(" ").filter{it.isNotEmpty()}.take(2).joinToString(""){it.take(1)}.uppercase(),color=Charcoal,fontSize=22.sp,fontWeight=FontWeight.Bold)
                Box(Modifier.align(Alignment.BottomEnd).clip(RoundedCornerShape(topStart=8.dp)).background(Paper).padding(3.dp)){SmallGlyph("photo",Quiet,Modifier.size(14.dp))}
                if(loading)CircularProgressIndicator(Modifier.size(24.dp),color=Ink,strokeWidth=2.dp)
            }
            DropdownMenu(menu,{menu=false},containerColor=Paper,shape=RoundedCornerShape(14.dp),tonalElevation=0.dp) {
                DropdownMenuItem(text={Text(if(photo==null)"Choose photo" else "Change photo")},onClick={menu=false;picker.launch("image/*")})
                if(photo!=null)DropdownMenuItem(text={Text("Remove photo")},onClick={menu=false;scope.launch{loading=true;try{withContext(Dispatchers.IO){store.remove()};photo=null;error=""}catch(e:Exception){error="Could not remove photo."}finally{loading=false}}})
            }
        }
    }
    val details: @Composable ()->Unit = {
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(profile.name,fontSize=32.sp,lineHeight=38.sp,letterSpacing=(-1).sp,fontWeight=FontWeight.Bold)
            Text(profile.department,color=Ink,fontSize=14.sp,lineHeight=20.sp)
            Text(profile.college,color=Quiet,fontSize=13.sp,lineHeight=19.sp)
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        if(LocalDensity.current.fontScale>1.3f)Column(verticalArrangement=Arrangement.spacedBy(14.dp)){avatar();details()}
        else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(18.dp),verticalAlignment=Alignment.Top){Box(Modifier.weight(1f)){details()};avatar()}
        if(error.isNotEmpty())Text(error,color=Red,fontSize=13.sp)
    }
    draft?.let{source->key(draftPath){PhotoCropDialog(source,loading,error,{if(!loading)closeCrop()}){cropped->scope.launch{
        loading=true;error=""
        try{photo=withContext(Dispatchers.IO){store.save(cropped);store.load()};closeCrop()}
        catch(e:Exception){error="Could not save this photo. Please try again."}
        finally{cropped.recycle();loading=false}
    }}}}
}
