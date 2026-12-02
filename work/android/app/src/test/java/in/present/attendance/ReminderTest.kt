package `in`.present.attendance

import android.Manifest
import android.app.NotificationManager
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class ReminderTest {
    private val context get()=RuntimeEnvironment.getApplication()
    private val now=LocalDateTime.of(2026,11,2,16,0)
    private val data=AppData(profile=Profile("Alex","CUSAT","IT",year="2023"),subjects=listOf(Subject("s","Math")),periods=listOf(Period("p","s","09:00",1,"2026-01-01",minutes=50)))
    @Before fun reset() {
        context.getSharedPreferences("reminders",0).edit().clear().commit()
        context.getSystemService(NotificationManager::class.java).cancelAll()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Store(context).save(data)
    }
    @Test fun remindersAreOptInAndPostOnlyOnceForUnmarkedDay() {
        val manager=shadowOf(context.getSystemService(NotificationManager::class.java))
        AttendanceReminders.receive(context,true,now)
        assertEquals(0,manager.allNotifications.size)
        AttendanceReminders.setEnabled(context,true,data)
        AttendanceReminders.receive(context,true,now)
        assertEquals(1,manager.allNotifications.size)
        context.getSystemService(NotificationManager::class.java).cancelAll()
        AttendanceReminders.receive(context,true,now)
        assertEquals(0,manager.allNotifications.size)
    }
    @Test fun noNotificationWhenPermissionDeniedOrAttendanceCompleted() {
        AttendanceReminders.setEnabled(context,true,data)
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AttendanceReminders.receive(context,true,now)
        val manager=shadowOf(context.getSystemService(NotificationManager::class.java))
        assertEquals(0,manager.allNotifications.size)
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Store(context).save(data.copy(entries=markUnmarkedPresent(data,now.toLocalDate())))
        AttendanceReminders.receive(context,true,now)
        assertEquals(0,manager.allNotifications.size)
    }
    @Test fun testNotificationDoesNotEnableRemindersOrConsumeDailyReminder() {
        assertTrue(AttendanceReminders.sendTest(context))
        assertFalse(AttendanceReminders.enabled(context))
        assertEquals(1,shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.size)
        AttendanceReminders.setTime(context,"18:00",data)
        AttendanceReminders.setEnabled(context,true,data)
        AttendanceReminders.receive(context,true,now)
        assertEquals(1,shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.size)
        AttendanceReminders.receive(context,true,now.withHour(18))
        assertEquals(2,shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.size)
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(AttendanceReminders.sendTest(context))
    }
    @Test fun backupRetainsDurationsAndHistoricalTimesAndReadsLegacyData() {
        val current=mark(data,data.periods.single(),now.toLocalDate(),"present")
        assertEquals(current,decode(encode(current)))
        val legacy=org.json.JSONObject(encode(current))
        legacy.getJSONArray("periods").getJSONObject(0).remove("minutes")
        legacy.getJSONArray("entries").getJSONObject(0).remove("time")
        val restored=decode(legacy.toString())
        assertEquals(60,restored.periods.single().minutes)
        assertEquals("",restored.entries.single().time)
        assertEquals(totals(current),totals(restored))
    }
}
