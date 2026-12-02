package `in`.present.attendance

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import java.io.File

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk=[35],qualifiers="w320dp-h640dp-xhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class SmallDialogTest {
    private val compose=createAndroidComposeRule<MainActivity>()
    private val seed=object: ExternalResource() {
        override fun before() {
            val context=InstrumentationRegistry.getInstrumentation().targetContext
            context.getSharedPreferences("appearance",0).edit().putString("mode","Light").commit()
            Store(context).save(AppData(profile=Profile("Alex","CUSAT","Information Technology","B.Tech","2023","6","2023"),subjects=listOf(Subject("lab","Software Engineering Lab")),curriculumKey="B.Tech/2023/Information Technology/6"))
        }
    }
    @get:Rule val rules: RuleChain=RuleChain.outerRule(seed).around(compose)
    @Test fun subjectDialogFitsCompactPhone() {
        compose.waitUntil(15000){compose.onAllNodesWithText("Subjects",substring=false).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("Ready when you are.").assertExists()
        compose.runOnUiThread {
            val view=compose.activity.window.decorView
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            val dir=File("build/screen-checks").apply{mkdirs()}
            File(dir,"14-empty-home.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
            bitmap.recycle()
        }
        compose.onNodeWithText("Subjects",substring=false).performClick()
        compose.onNodeWithText("Software Engineering Lab",substring=false).performClick()
        compose.onNodeWithText("Save subject").assertIsDisplayed()
        compose.onNodeWithText("Cancel",substring=false).assertIsDisplayed()
        compose.runOnUiThread {
            val view=org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            val dir=File("build/screen-checks").apply{mkdirs()}
            File(dir,"13-small-subject-dialog.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
            bitmap.recycle()
        }
        compose.onNodeWithText("Cancel",substring=false).performClick()
        compose.onNodeWithText("Subjects.").assertExists()
    }
}
