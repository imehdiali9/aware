package `in`.present.attendance

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.robolectric.Shadows.shadowOf
import java.io.File

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk=[35],qualifiers="w360dp-h800dp-xhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class AccountReminderUiTest {
    private val compose=createAndroidComposeRule<MainActivity>()
    private val seed=object:ExternalResource(){override fun before(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("online_account",0).edit().clear().commit()
        context.getSharedPreferences("reminders",0).edit().clear().putBoolean("enabled",true).commit()
        context.getSharedPreferences("appearance",0).edit().putString("mode","Light").commit()
        shadowOf(context.applicationContext as android.app.Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val profile=Profile("Alex","CUSAT","Information Technology",year="2023",scheme="2023")
        Store(context).save(AppData(profile=profile,curriculumKey=profile.curriculumKey()))
    }}
    @get:Rule val rules:RuleChain=RuleChain.outerRule(seed).around(compose)
    private fun ready(){compose.waitUntil(15000){compose.onAllNodesWithText("You",substring=false).fetchSemanticsNodes().isNotEmpty()};compose.onNodeWithText("You",substring=false).performClick()}
    private fun capture(name:String){compose.waitForIdle();compose.runOnUiThread{
        val view=org.robolectric.shadows.ShadowDialog.getShownDialogs().lastOrNull{it.isShowing}?.window?.decorView?:compose.activity.window.decorView
        val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888);view.draw(android.graphics.Canvas(bitmap))
        File("build/screen-checks").mkdirs();File("build/screen-checks/$name.png").outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
    }}
    @Test fun morningAndAfternoonTimesAreVisibleAndEditable(){
        ready()
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Attendance reminders"))
        compose.onNodeWithText("Morning · 8:00 AM").assertExists()
        compose.onNodeWithText("Afternoon · 4:00 PM").assertExists()
        capture("29-morning-afternoon-reminders")
        compose.onNodeWithText("Morning · 8:00 AM").performClick()
        compose.onNodeWithText("Morning reminder").assertExists()
        compose.onNodeWithText("Use time").performClick()
        compose.onNodeWithText("Morning · 8:00 AM").assertExists()
    }
    @Test fun accountScreenExplainsUnconfiguredHostingAndDoesNotPretendToSignIn(){
        ready()
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Account & sync"))
        compose.onNodeWithText("Account & sync").performClick()
        compose.onNodeWithText("Online accounts are not available in this build yet. Your records remain on this device.").assertExists()
        compose.onNodeWithText("Sign in",substring=false).assertIsNotEnabled()
        capture("30-account-sign-in")
        compose.onNodeWithText("Create an account",substring=false).performScrollTo().performClick()
        compose.onNodeWithText("Confirm password").assertExists()
        compose.onNodeWithText("Create account",substring=false).assertIsNotEnabled()
    }
}

