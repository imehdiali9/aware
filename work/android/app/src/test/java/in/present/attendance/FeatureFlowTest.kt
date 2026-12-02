package `in`.present.attendance

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import java.io.File
import java.time.LocalDate
import java.time.DayOfWeek

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk=[35],qualifiers="w360dp-h800dp-xhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class FeatureFlowTest {
    private val compose=createAndroidComposeRule<MainActivity>()
    private val today=LocalDate.now()
    private val sample=AppData(
        profile=Profile("Alexandria Elizabeth Thomas","CUSAT","Information Technology","B.Tech","2023","4","2023"),
        curriculumKey="B.Tech/2023/Information Technology/4",
        subjects=listOf(Subject("s","Design and Analysis of Algorithms Laboratory",8,10)),
        periods=listOf(Period("a","s","09:00",today.dayOfWeek.value,today.toString(),once=if(today.dayOfWeek.value>=6)today.toString() else ""),Period("b","s","10:00",today.dayOfWeek.value,today.toString(),once=if(today.dayOfWeek.value>=6)today.toString() else "")),
        entries=listOf(Entry("$today/a","s",today.toString(),"absent","09:00")))
    private val seed=object: ExternalResource() {
        override fun before() {
            val context=InstrumentationRegistry.getInstrumentation().targetContext
            context.getSharedPreferences("appearance",0).edit().putString("mode","Light").commit()
            context.getSharedPreferences("reminders",0).edit().clear().commit()
            Store(context).save(sample)
        }
    }
    @get:Rule val rules: RuleChain=RuleChain.outerRule(seed).around(compose)
    private fun saved(predicate: (AppData)->Boolean) {
        compose.waitUntil(15000){compose.waitForIdle();predicate(Store(compose.activity).load())}
    }
    private fun picture(name: String) {
        compose.waitForIdle()
        compose.runOnUiThread {
            val dialog=org.robolectric.shadows.ShadowDialog.getShownDialogs().lastOrNull{it.isShowing}
            val view=if(dialog?.isShowing==true) dialog.window!!.decorView else compose.activity.window.decorView
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            val folder=File("build/screen-checks").apply{mkdirs()}
            File(folder,"$name.png").outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
            bitmap.recycle()
        }
    }
    @Test fun bulkUndoAndTimetableShortcutsPersist() {
        compose.waitUntil(15000){compose.onAllNodesWithText("Mark all present").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("Mark all present").performClick()
        saved{it.entries.size==2}
        Assert.assertEquals("absent",Store(compose.activity).load().entries.first{it.key=="$today/a"}.status)
        compose.onNodeWithText("Undo",substring=false).performClick()
        saved{it.entries.size==1}
        compose.onNodeWithText("Week",substring=false).performClick()
        if(today.dayOfWeek.value>=6)compose.onNodeWithText("MO",substring=false).performClick()
        compose.onNodeWithText("+  Period").performClick()
        compose.onNodeWithText("Start time").performClick()
        // Keep the default time, then change it using the accessible hour input.
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("13")
        compose.onNodeWithText("Use time").performClick()
        compose.onNodeWithText("Consecutive periods").performScrollTo().performClick()
        compose.onNodeWithText("2",substring=false).performClick()
        picture("15-double-period-editor")
        compose.onNodeWithText("Save period").performClick()
        saved{it.periods.size==4}
        Assert.assertTrue(Store(compose.activity).load().periods.any{it.time=="14:00"})
        compose.onNodeWithText("Copy this day to…").performScrollTo().performClick()
        val destination=if(today.dayOfWeek.value==1 || today.dayOfWeek.value>=6) 2 else 1
        val copied=if(today.dayOfWeek.value>=6)2 else 4
        compose.onNodeWithText(DayOfWeek.of(destination).name.lowercase().replaceFirstChar{it.uppercase()}).performClick()
        picture("16-copy-day")
        compose.onNodeWithText("Copy schedule").performClick()
        saved{it.periods.size==4+copied}
        Assert.assertEquals(copied,Store(compose.activity).load().periods.count{it.weekday==destination})
        Assert.assertEquals(1,Store(compose.activity).load().entries.size)
    }
    @Test fun historicalDateShowsRemovedPeriodAndAllowsCorrections() {
        compose.waitUntil(15000){compose.onAllNodesWithText("Day",substring=false).fetchSemanticsNodes().isNotEmpty()}
        val yesterday=today.minusDays(1)
        Store(compose.activity).save(sample.copy(entries=sample.entries+Entry("$yesterday/removed","s",yesterday.toString(),"present","15:00")))
        compose.activityRule.scenario.recreate()
        compose.waitUntil(15000){compose.onAllNodesWithContentDescription("Previous day").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithContentDescription("Previous day").performClick()
        compose.onNodeWithText("Attendance history").assertExists()
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Absent"))
        compose.onNodeWithText("Absent",substring=false).performClick()
        saved{it.entries.any{entry->entry.key=="$yesterday/removed" && entry.status=="absent"}}
        Assert.assertEquals(Totals(8,12),totals(Store(compose.activity).load()))
        compose.onNodeWithText("Cancelled",substring=false).performClick()
        saved{it.entries.any{entry->entry.key=="$yesterday/removed" && entry.status=="cancelled"}}
        Assert.assertEquals(Totals(8,11),totals(Store(compose.activity).load()))
        picture("21-attendance-history")
    }
    @Test fun largeTextAndLongNamesRemainUsable() {
        compose.waitUntil(15000){compose.onAllNodesWithText("Day",substring=false).fetchSemanticsNodes().isNotEmpty()}
        compose.runOnUiThread { compose.activity.setContent {
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,1.6f)) {
                PresentTheme { DayScreen(sample,{}, {}, {}, {}) }
            }
        } }
        compose.onNodeWithText(sample.profile!!.name).assertIsDisplayed()
        picture("17-large-font-home")
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Cancelled"))
        compose.onAllNodesWithText("Cancelled",substring=false).onFirst().assertIsDisplayed()
        picture("18-large-font-marks")
        compose.runOnUiThread { compose.activity.setContent {
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,1.6f)) {
                PresentTheme { androidx.compose.material3.Surface(color=Paper,contentColor=Ink) { YouScreen(sample,{}, {}, {}, {}) } }
            }
        } }
        compose.onNodeWithText("Semester · 4").assertIsDisplayed()
        picture("19-large-font-profile")
    }
}
