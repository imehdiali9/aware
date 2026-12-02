package `in`.present.attendance

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProfilePhotoTest {
    @Test fun photoPersistsLocallyRejectsBadReplacementAndCanBeRemoved() {
        val context=RuntimeEnvironment.getApplication()
        val store=ProfilePhotoStore(context)
        store.remove()
        val bitmap=Bitmap.createBitmap(1200,800,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.BLUE)}
        val bytes=java.io.ByteArrayOutputStream().also{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}.toByteArray()
        store.save(bytes)
        val restored=ProfilePhotoStore(context).load()!!
        assertEquals(restored.width,restored.height)
        assertTrue(restored.width<=512)
        assertTrue(Color.blue(restored.getPixel(0,0))>240)
        assertTrue(runCatching{store.save("not an image".toByteArray())}.isFailure)
        assertNotNull(store.load())
        assertTrue(runCatching{store.save(ByteArray(15_000_001))}.isFailure)
        assertNotNull(store.load())
        store.remove()
        assertNull(ProfilePhotoStore(context).load())
        bitmap.recycle();restored.recycle()
    }
}
