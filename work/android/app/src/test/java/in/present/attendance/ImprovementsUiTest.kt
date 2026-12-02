package `in`.present.attendance

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImprovementsUiTest {
    private val compose=createAndroidComposeRule<MainActivity>()
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private val seed=object: ExternalResource() {
        override fun before() {
            context.getSharedPreferences("appearance",0).edit().putString("mode","Light").commit()
            Store(context).save(AppData(profile=Profile("Alex Morgan","CUSAT","Information Technology","B.Tech","2023","4","2023"),subjects=listOf(Subject("s","Mathematics",courseCode="MA1")),periods=listOf(Period("p","s","09:00",1,"2026-11-02")),curriculumKey="B.Tech/2023/Information Technology/4",semesterDates=SemesterDates("2026-11-02","2026-11-30")))
        }
    }
    @get:Rule val rules: RuleChain=RuleChain.outerRule(seed).around(compose)
    private fun capture(name: String,dialog: Boolean=false) {
        compose.waitForIdle()
        compose.runOnUiThread {
            val view=if(dialog)org.robolectric.shadows.ShadowDialog.getShownDialogs().last{it.isShowing}.window!!.decorView else compose.activity.window.decorView
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            File("build/screen-checks").mkdirs()
            File("build/screen-checks/$name.png").outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
            bitmap.recycle()
        }
    }
    @Test fun importPreviewSavesAndUndoRestoresOriginalTimetable() {
        compose.waitUntil(15000){compose.onAllNodesWithText("Week",substring=false).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("Week",substring=false).performClick()
        compose.onNodeWithText("Import timetable CSV").performScrollTo().performClick()
        compose.onNodeWithText("Paste CSV").performTextInput("day,subject,time,minutes,repeat,start\nTue,MA1,09:00,60,fortnightly,2026-11-02")
        compose.onNodeWithText("Review timetable").performClick()
        compose.onNodeWithText("1 period ready · 0 issues").assertExists()
        assertEquals(1,Store(context).load().periods.size)
        capture("26-import-preview",true)
        compose.onNodeWithText("Import 1 period").performClick()
        compose.waitUntil(10000){Store(context).load().periods.size==2}
        compose.onNodeWithText("Undo",substring=false).performClick()
        compose.waitUntil(10000){Store(context).load().periods.size==1}
        compose.onNodeWithText("Subjects",substring=false).performClick()
        compose.onNodeWithText("Semester overview").performScrollTo().performClick()
        compose.onNodeWithText("Your semester.").assertExists()
        capture("27-semester-overview")
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(semesterDateLabel("2026-11-02")))
        compose.onNodeWithText(semesterDateLabel("2026-11-02")).performClick()
        compose.onNodeWithText("Mon, 2 Nov 2026",substring=true).assertExists()
    }
}
