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
import java.time.LocalDate

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [35], qualifiers = "w400dp-h850dp-xhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class VisualScreensTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val seed = object : ExternalResource() {
        override fun before() {
            InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("appearance",0).edit().clear().commit()
            val today=LocalDate.now()
            Store(InstrumentationRegistry.getInstrumentation().targetContext).save(AppData(
                profile=Profile("Alex","School of Engineering, CUSAT","Computer Science","B.Tech","2026","1"),
                subjects=listOf(Subject("math","Engineering Mathematics",24,28),Subject("physics","Applied Physics",16,20),Subject("code","Computer Programming",20,22)),
                periods=listOf(Period("p1","math","09:00",today.dayOfWeek.value,today.toString(),once=if(today.dayOfWeek.value>=6)today.toString() else ""),Period("p2","physics","10:00",today.dayOfWeek.value,today.toString(),once=if(today.dayOfWeek.value>=6)today.toString() else ""),Period("p3","code","11:00",today.dayOfWeek.value,today.toString(),once=if(today.dayOfWeek.value>=6)today.toString() else ""))))
        }
    }
    @get:Rule val rules: RuleChain=RuleChain.outerRule(seed).around(compose)
    private fun picture(name: String) {
        compose.waitForIdle()
        val dir=File("build/screen-checks").apply{mkdirs()}
        compose.runOnUiThread {
            val dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog()
            val view=if(dialog?.isShowing==true)dialog.window!!.decorView else compose.activity.window.decorView
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            File(dir,"$name.png").outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
            bitmap.recycle()
        }
    }
    @Test fun renderPhoneScreens() {
        compose.waitUntil(15000){compose.onAllNodesWithText("85.7").fetchSemanticsNodes().isNotEmpty()}
        picture("03-day")
        compose.runOnUiThread {
            val bitmap=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888)
            val drawable=compose.activity.getDrawable(R.drawable.ic_aware)!!
            drawable.setBounds(0,0,512,512);drawable.draw(android.graphics.Canvas(bitmap))
            File("build/screen-checks/aware-logo.png").outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
            bitmap.recycle()
        }
        compose.onNodeWithText("Subjects",substring=false).performClick()
        compose.onNodeWithText("Subjects.").assertExists();picture("04-subjects")
        compose.onNodeWithText("Engineering Mathematics",substring=false).performClick()
        picture("09-light-subject-dialog")
        compose.onNodeWithText("Cancel",substring=false).performClick()
        compose.onNodeWithText("Week",substring=false).performClick()
        if(LocalDate.now().dayOfWeek.value>=6)compose.onNodeWithText("MO",substring=false).performClick()
        compose.onNodeWithText("The week.").assertExists();picture("05-week")
        compose.onNodeWithText("You",substring=false).performClick()
        compose.onNodeWithText("PROFILE").assertExists();picture("06-profile")
        compose.onNodeWithContentDescription("Switch to dark mode").performClick()
        compose.onNodeWithContentDescription("Switch to light mode").assertExists()
        compose.waitForIdle();picture("07-dark-profile")
        compose.onNodeWithText("Subjects",substring=false).performClick()
        compose.onNodeWithText("Engineering Mathematics",substring=false).performClick()
        picture("09-dark-subject-dialog")
        compose.onNodeWithText("Cancel",substring=false).performClick()
        compose.onNodeWithText("Week",substring=false).performClick()
        if(LocalDate.now().dayOfWeek.value>=6)compose.onNodeWithText("MO",substring=false).performClick()
        compose.onNodeWithText("+  Period").performClick()
        picture("10-dark-period-dialog")
        compose.onNodeWithText("Start time",substring=false).performClick()
        picture("11-dark-time-dialog")
        compose.onAllNodesWithText("Cancel",substring=false).onLast().performClick()
        compose.onNodeWithText("Applies from",substring=false).performClick()
        picture("12-dark-date-dialog")
        compose.onAllNodesWithText("Cancel",substring=false).onLast().performClick()
        compose.onNodeWithText("Cancel",substring=false).performClick()
        compose.onNodeWithText("Day",substring=false).performClick()
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasContentDescription("Expand calendar"))
        picture("20-dark-home")
        compose.onNodeWithContentDescription("Expand calendar").performClick()
        compose.onNodeWithContentDescription("Collapse calendar").assertExists()
        picture("08-dark-calendar")
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Mark day off / Strike"))
        compose.onNodeWithText("Mark day off / Strike").performClick()
        compose.onNodeWithText("Save day off").performClick()
        compose.waitUntil(15000){compose.waitForIdle();Store(compose.activity).load().daysOff[LocalDate.now().toString()]=="Strike"}
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Strike · Day off"))
        compose.onNodeWithText("Strike · Day off").assertExists()
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Strike · Edit day off"))
        compose.onNodeWithText("Strike · Edit day off").performClick()
        compose.onNodeWithText("Remove day off").performClick()
        compose.waitUntil(15000){compose.waitForIdle();Store(compose.activity).load().daysOff.isEmpty()}
        compose.activityRule.scenario.recreate()
        compose.waitUntil(15000){compose.onAllNodesWithText("Day",substring=false).fetchSemanticsNodes().isNotEmpty()}
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(0)
        compose.waitUntil(15000){compose.onAllNodesWithText("85.7").fetchSemanticsNodes().isNotEmpty()}
        org.junit.Assert.assertEquals("Dark",compose.activity.getSharedPreferences("appearance",0).getString("mode",""))
    }
}
