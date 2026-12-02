package `in`.present.attendance

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import java.io.File
import java.time.LocalDate

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk=[35],qualifiers="w360dp-h800dp-xhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class SubjectDatesUiTest {
    private val compose=createAndroidComposeRule<MainActivity>()
    private val profile=Profile("Alex","CUSAT","Information Technology","B.Tech","2023","3","2023")
    private val seed=object: ExternalResource() {
        override fun before() {
            val context=InstrumentationRegistry.getInstrumentation().targetContext
            context.getSharedPreferences("appearance",0).edit().putString("mode","Light").commit()
            Store(context).save(AppData(profile=profile,curriculumKey=profile.curriculumKey(),subjects=listOf(Subject("db","Database Management Systems",8,10,source="legacy"),Subject("custom","Seminar"))))
        }
    }
    @get:Rule val rules: RuleChain=RuleChain.outerRule(seed).around(compose)
    private fun ready()=compose.waitUntil(15000){compose.onAllNodesWithText("Subjects",substring=false).fetchSemanticsNodes().isNotEmpty()}
    private fun saved(predicate: (AppData)->Boolean)=compose.waitUntil(15000){compose.waitForIdle();predicate(Store(compose.activity).load())}
    private fun picture(name: String) {
        compose.waitForIdle()
        compose.runOnUiThread {
            val dialog=org.robolectric.shadows.ShadowDialog.getShownDialogs().lastOrNull{it.isShowing}
            val view=dialog?.window?.decorView ?: compose.activity.window.decorView
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            val folder=File("build/screen-checks").apply{mkdirs()}
            File(folder,"$name.png").outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
            bitmap.recycle()
        }
    }
    @Test fun syllabusNamesAreLockedButCountsAndCustomNamesRemainEditable() {
        ready()
        compose.onNodeWithText("Subjects",substring=false).performClick()
        compose.onNodeWithText("Database Management Systems",substring=false).performClick()
        compose.onNodeWithText("Subject name",substring=false).assertDoesNotExist()
        compose.onNodeWithText("SYLLABUS SUBJECT").assertIsDisplayed()
        compose.onNodeWithText("Attended",substring=false).performTextReplacement("9")
        picture("22-locked-syllabus-subject")
        compose.onNodeWithText("Save subject").performClick()
        saved{it.subjects.first().attended==9}
        Assert.assertEquals("Database Management Systems",Store(compose.activity).load().subjects.first().name)
        Assert.assertEquals("syllabus",Store(compose.activity).load().subjects.first().source)
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Seminar"))
        compose.onNodeWithText("Seminar",substring=false).performClick()
        compose.onNodeWithText("Subject name",substring=false).performTextReplacement("Project seminar")
        compose.onNodeWithText("Save subject").performClick()
        saved{it.subjects.any{s->s.id=="custom" && s.name=="Project seminar"}}
    }
    @Test fun cancellingTargetDraftRestoresSavedValueOnReopen() {
        ready()
        compose.onNodeWithText("You",substring=false).performClick()
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Attendance target"))
        compose.onNodeWithText("Attendance target",substring=false).performClick()
        compose.onNodeWithText("Target (%)").performTextReplacement("99")
        compose.onNodeWithText("Save target").performClick()
        saved{it.target==99}
        compose.onNodeWithText("Attendance target",substring=false).performClick()
        compose.onNodeWithText("Target (%)").performTextReplacement("75")
        compose.onNodeWithText("Cancel",substring=false).performClick()
        compose.onNodeWithText("Attendance target",substring=false).performClick()
        compose.onNodeWithText("Target (%)").assertTextContains("99")
        Assert.assertEquals(99,Store(compose.activity).load().target)
    }
    @Test fun subjectEditorDraftSurvivesActivityRecreation() {
        ready()
        compose.runOnUiThread { org.robolectric.RuntimeEnvironment.setFontScale(1.5f) }
        compose.activityRule.scenario.recreate()
        ready()
        compose.onNodeWithText("Subjects",substring=false).performClick()
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Seminar"))
        compose.onNodeWithText("Seminar",substring=false).performClick()
        compose.onNodeWithText("Subject name",substring=false).performTextReplacement("Seminar Draft")
        compose.onNodeWithText("Attended",substring=false).performTextReplacement("1")
        compose.onNodeWithText("Held",substring=false).performTextReplacement("2")
        compose.runOnUiThread { org.robolectric.RuntimeEnvironment.setQualifiers("w800dp-h360dp-land-xhdpi"); org.robolectric.RuntimeEnvironment.setFontScale(1.5f) }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(15000){compose.onAllNodesWithText("Save subject").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("Subject name",substring=false).assertTextContains("Seminar Draft")
        compose.onNodeWithText("Attended",substring=false).assertTextContains("1")
        compose.onNodeWithText("Held",substring=false).assertTextContains("2")
        compose.onNodeWithText("Save subject").assertIsDisplayed()
        compose.onNodeWithText("Held",substring=false).performScrollTo().assertIsDisplayed()
        picture("24-landscape-subject-draft")
        compose.runOnUiThread { org.robolectric.RuntimeEnvironment.setQualifiers("w360dp-h800dp-port-xhdpi"); org.robolectric.RuntimeEnvironment.setFontScale(1.5f) }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(15000){compose.onAllNodesWithText("Save subject").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("Subject name",substring=false).assertTextContains("Seminar Draft")
        compose.onNodeWithText("Save subject").assertIsDisplayed().performClick()
        saved{it.subjects.any{s->s.id=="custom" && s.name=="Seminar Draft" && s.attended==1 && s.held==2}}
        compose.onNodeWithText("Day",substring=false).performClick()
        compose.onNodeWithContentDescription("Expand calendar").performClick()
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasContentDescription("Previous month"))
        picture("25-calendar-large-font")
    }
    @Test fun workingDayRangeValidatesAndPersists() {
        ready()
        val today=LocalDate.now()
        compose.onNodeWithText("You",substring=false).performClick()
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Semester working days"))
        compose.onNodeWithText("Semester working days",substring=false).performClick()
        compose.onNodeWithText("Save working days").assertIsNotEnabled()
        compose.onNodeWithText("First working day",substring=false).performClick()
        compose.onAllNodesWithText(today.dayOfMonth.toString(),substring=false).onLast().performClick()
        compose.onNodeWithText("Use date").performClick()
        compose.onNodeWithText("Last working day",substring=false).performClick()
        if(today.minusDays(1).month!=today.month)compose.onAllNodesWithText("‹",substring=false).onLast().performClick()
        compose.onAllNodesWithText(today.minusDays(1).dayOfMonth.toString(),substring=false).onLast().performClick()
        compose.onNodeWithText("Use date").performClick()
        compose.onNodeWithText("Save working days").assertIsNotEnabled()
        compose.onNodeWithText("Last working day must be on or after the first working day.").assertExists()
        compose.onNodeWithText("Last working day",substring=false).performClick()
        if(today.minusDays(1).month!=today.month)compose.onAllNodesWithText("›",substring=false).onLast().performClick()
        compose.onAllNodesWithText(today.dayOfMonth.toString(),substring=false).onLast().performClick()
        compose.onNodeWithText("Use date").performClick()
        picture("23-semester-working-days")
        compose.onNodeWithText("Save working days").performClick()
        saved{it.semesterDates==SemesterDates(today.toString(),today.toString())}
        compose.activityRule.scenario.recreate()
        ready()
        Assert.assertEquals(SemesterDates(today.toString(),today.toString()),Store(compose.activity).load().semesterDates)
        compose.onNodeWithText("Day",substring=false).performClick()
        compose.onNodeWithContentDescription("Next day").performClick()
        compose.onNodeWithText("Outside semester",substring=false).assertExists()
    }
}
