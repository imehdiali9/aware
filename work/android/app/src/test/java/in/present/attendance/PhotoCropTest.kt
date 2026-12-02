package `in`.present.attendance

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoCropTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()
    private fun source()=Bitmap.createBitmap(800,400,Bitmap.Config.ARGB_8888).apply{
        eraseColor(Color.RED)
        android.graphics.Canvas(this).drawRect(400f,0f,800f,400f,android.graphics.Paint().apply{color=Color.BLUE})
    }
    @Test fun cropClampsEdgesAndSavesSelectedRegionWithoutRecyclingSource() {
        val source=source()
        val rect=photoCropRect(800,400,2f,2f,-1f)
        assertEquals(android.graphics.Rect(600,0,800,200),rect)
        val crop=cropProfilePhoto(source,rect)
        assertEquals(Color.BLUE,crop.getPixel(100,100))
        assertFalse(source.isRecycled)
        val square=Bitmap.createBitmap(40,40,Bitmap.Config.ARGB_8888)
        val copy=cropProfilePhoto(square,photoCropRect(40,40,1f,.5f,.5f))
        copy.recycle();assertFalse(square.isRecycled)
        crop.recycle();square.recycle();source.recycle()
    }
    @Test fun dragZoomRotateAndSaveUsePreviewSelection() {
        val source=source();var result:Bitmap?=null
        compose.runOnUiThread{compose.activity.setContent{PresentTheme{PhotoCropDialog(source,close={}){result=it}}}}
        compose.onNodeWithContentDescription("Photo zoom").performSemanticsAction(SemanticsActions.SetProgress){it(2f)}
        compose.onNodeWithContentDescription("Profile picture crop preview").performTouchInput{swipeLeft()}
        compose.onNodeWithText("Use photo").performClick()
        compose.runOnIdle{assertNotNull(result);assertEquals(200,result!!.width);assertEquals(Color.BLUE,result!!.getPixel(100,100));result!!.recycle()}
        compose.onNodeWithText("Rotate",substring=false).performClick()
        compose.onNodeWithText("Reset",substring=false).performClick()
        compose.onNodeWithContentDescription("Photo zoom").assertRangeInfoEquals(androidx.compose.ui.semantics.ProgressBarRangeInfo(1f,1f..4f))
        compose.runOnUiThread{
            val view=org.robolectric.shadows.ShadowDialog.getShownDialogs().last{it.isShowing}.window!!.decorView
            val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(image))
            File("build/screen-checks").mkdirs()
            File("build/screen-checks/28-photo-crop.png").outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
        }
    }
    @Test fun cancelDoesNotReplaceExistingPhoto() {
        val store=ProfilePhotoStore(compose.activity);val before=Bitmap.createBitmap(40,40,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.GREEN)}
        store.save(before);val open=mutableStateOf(true);var saved=false
        compose.runOnUiThread{compose.activity.setContent{PresentTheme{if(open.value)PhotoCropDialog(source(),close={open.value=false}){saved=true}else Text("Closed")}}}
        compose.onNodeWithText("Cancel",substring=false).performClick()
        compose.onNodeWithText("Closed").assertExists()
        assertFalse(saved);assertTrue(Color.green(store.load()!!.getPixel(0,0))>240)
        store.remove()
    }
}
