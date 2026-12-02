package `in`.present.attendance

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class AuditFixModelTest {
    private val date=LocalDate.of(2026,11,2)
    private val p=Period("p","s","09:00",1,date.toString())
    private val data=AppData(profile=Profile("Alex","CUSAT","IT",year="2023"),subjects=listOf(Subject("s","Math")),periods=listOf(p))
    @Test fun historicalUnmarkKeepsCorrectionAccess() {
        val marked=mark(data,p,date,"present").copy(semesterDates=SemesterDates("2026-11-03","2026-11-30"))
        assertEquals(1,dayPeriods(marked,date).size)
        val cleared=mark(marked,p,date,"present")
        assertEquals(1,dayPeriods(cleared,date).size)
        assertEquals(Totals(0,0),totals(cleared))
        assertEquals("absent",mark(cleared,p,date,"absent").entries.single().status)
        assertEquals(cleared,decode(encode(cleared)))
    }
    @Test fun malformedEntryKeysAreRejected() {
        val bad=data.copy(entries=listOf(Entry("wrong-key","s",date.toString(),"present","09:00")))
        assertTrue(runCatching{decode(encode(bad))}.isFailure)
    }
    @Test fun bulkUndoPreservesLaterManualPresent() {
        val added=markUnmarkedPresent(data,date)
        val marked=data.copy(entries=added)
        val manual=mark(mark(marked,p,date,"absent"),p,date,"present")
        assertEquals("present",manual.entries.single().status)
        assertEquals(manual,undoBulkMark(manual,added))
    }
    @Test fun invalidSavePreservesPreviousFile() {
        val context=RuntimeEnvironment.getApplication()
        val tooMany=data.copy(periods=(0..2000).map{p.copy(id="p$it")})
        Store(context).save(data)
        assertTrue(runCatching{Store(context).save(tooMany)}.isFailure)
        assertEquals(data,Store(context).load())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w320dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AuditFixUiTest {
    private val compose=createAndroidComposeRule<MainActivity>()
    private val data=AppData(profile=Profile("Alexandria Catherine Montgomery","School of Engineering CUSAT","Information Technology",year="2023"),curriculumKey="B.Tech/2023/Information Technology/1",subjects=listOf(Subject("s","Advanced Computer Networks and Distributed Systems",6,10)),periods=listOf(Period("p","s","09:00",1,"2026-11-02")))
    private val seed=object:ExternalResource(){override fun before(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("appearance",0).edit().putString("mode","Light").commit()
        Store(context).save(data)
    }}
    @get:Rule val rules:RuleChain=RuleChain.outerRule(seed).around(compose)
    private fun ready(){compose.waitUntil(15000){compose.onAllNodesWithText("Week",substring=false).fetchSemanticsNodes().isNotEmpty()}}
    private fun capture(name:String){
        compose.waitForIdle()
        compose.runOnUiThread{
            val view=org.robolectric.shadows.ShadowDialog.getShownDialogs().lastOrNull{it.isShowing}?.window?.decorView ?: compose.activity.window.decorView
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            File("C:/Users/mehdi/Documents/Codex/2026-10-31/i-x20/outputs/verification-0.14.0/$name.png").outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
            bitmap.recycle()
        }
    }
    @Test fun periodEditorSurvivesRecreation(){
        ready();compose.onNodeWithText("Week",substring=false).performClick()
        compose.onNodeWithText("MO",substring=false).performClick()
        compose.onNodeWithText(data.subjects.single().name,substring=false).performScrollTo().performClick()
        compose.onNodeWithText("Weekly",substring=false).performScrollTo().performClick()
        compose.onNodeWithText("Every other week",substring=false).performClick()
        compose.onNodeWithText("Save period").assertExists()
        compose.runOnUiThread{RuntimeEnvironment.setQualifiers("w640dp-h320dp-land-xhdpi")}
        compose.activityRule.scenario.recreate()
        ready();compose.onNodeWithText("Save period").assertExists()
        compose.onNodeWithText("Every other week",substring=false).assertExists()
    }
    @Test fun renderCompactLargeTextHomeAndTimePicker(){
        ready()
        compose.runOnUiThread{RuntimeEnvironment.setFontScale(2f)}
        compose.activityRule.scenario.recreate();ready()
        capture("home-200-percent")
        compose.onNodeWithText("You",substring=false).performClick()
        compose.waitUntil(10000){compose.onAllNodes(hasContentDescription("Change profile picture") and isEnabled()).fetchSemanticsNodes().isNotEmpty()}
        capture("profile-200-percent")
        compose.runOnUiThread{compose.activity.setContent{PresentTheme{PresentTimePicker("09:30",{},{})}}}
        capture("time-picker-200-percent")
    }
    @Test fun dayOffCancelDiscardsDraft(){
        ready()
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Mark day off / Strike"))
        compose.onNodeWithText("Mark day off / Strike").performClick()
        compose.onNodeWithText("Strike",substring=false).performClick()
        compose.onNodeWithText("Holiday",substring=false).performClick()
        compose.onNodeWithText("Cancel",substring=false).performClick()
        compose.onNodeWithText("Mark day off / Strike").performClick()
        compose.onNodeWithText("Strike",substring=false).assertExists()
        compose.onNodeWithText("Holiday",substring=false).assertDoesNotExist()
        assertTrue(Store(compose.activity).load().daysOff.isEmpty())
    }
    @Test fun photoLoadsAfterRecreationAndRemoveUpdatesLocalStorage(){
        ready()
        val bitmap=Bitmap.createBitmap(80,80,Bitmap.Config.ARGB_8888).apply{eraseColor(android.graphics.Color.BLUE)}
        val bytes=java.io.ByteArrayOutputStream().also{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}.toByteArray()
        ProfilePhotoStore(compose.activity).save(bytes)
        compose.activityRule.scenario.recreate();ready()
        compose.onNodeWithText("You",substring=false).performClick()
        compose.waitUntil(10000){compose.onAllNodes(hasContentDescription("Change profile picture") and isEnabled()).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithContentDescription("Change profile picture").performClick()
        compose.onNodeWithContentDescription("Change profile picture").assertExists()
        capture("profile-photo")
        compose.onNodeWithText("Remove photo",substring=false).performClick()
        compose.waitUntil(10000){ProfilePhotoStore(compose.activity).load()==null}
        compose.onNodeWithContentDescription("Change profile picture").performClick()
        compose.onNodeWithText("Choose photo",substring=false).assertExists()
    }
    @Test fun selectedPhotoWaitsForCropAndSurvivesRotation(){
        ready()
        ProfilePhotoStore(compose.activity).remove()
        compose.onNodeWithText("You",substring=false).performClick()
        compose.waitUntil(10000){compose.onAllNodes(hasContentDescription("Change profile picture") and isEnabled()).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithContentDescription("Change profile picture").performClick()
        compose.onNodeWithText("Choose photo",substring=false).performClick()
        val fixture=File(compose.activity.cacheDir,"crop-test.png")
        val bitmap=Bitmap.createBitmap(800,400,Bitmap.Config.ARGB_8888).apply{eraseColor(android.graphics.Color.BLUE)}
        fixture.outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        compose.runOnUiThread{
            val request=org.robolectric.Shadows.shadowOf(compose.activity).nextStartedActivityForResult
            compose.activity.activityResultRegistry.dispatchResult(request.requestCode,android.app.Activity.RESULT_OK,android.content.Intent().setData(android.net.Uri.fromFile(fixture)))
        }
        compose.waitUntil(10000){compose.onAllNodesWithText("Use photo",substring=false).fetchSemanticsNodes().isNotEmpty()}
        assertNull(ProfilePhotoStore(compose.activity).load())
        compose.onNodeWithContentDescription("Photo zoom").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress){it(2f)}
        compose.runOnUiThread{RuntimeEnvironment.setQualifiers("w640dp-h320dp-land-xhdpi")}
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10000){compose.onAllNodesWithText("Use photo",substring=false).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithContentDescription("Photo zoom").assertRangeInfoEquals(androidx.compose.ui.semantics.ProgressBarRangeInfo(2f,1f..4f))
        compose.onNodeWithText("Cancel",substring=false).performClick()
        assertNull(ProfilePhotoStore(compose.activity).load())
        fixture.delete()
    }
    @Test fun renderDarkCompactOverview(){
        ready()
        compose.runOnUiThread{
            compose.activity.getSharedPreferences("appearance",0).edit().putString("mode","Dark").commit()
            Store(compose.activity).save(data.copy(semesterDates=SemesterDates("2026-11-02","2026-11-30")))
        }
        compose.activityRule.scenario.recreate();ready()
        compose.onNodeWithText("Subjects",substring=false).performClick()
        compose.onNodeWithText("Semester overview").performScrollTo().performClick()
        capture("overview-dark")
    }
}
