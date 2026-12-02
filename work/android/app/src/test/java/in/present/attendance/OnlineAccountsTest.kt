package `in`.present.attendance

import android.app.NotificationManager
import android.Manifest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class OnlineAccountsTest {
    private val context get()=RuntimeEnvironment.getApplication()
    private val data=AppData(profile=Profile("Alex","CUSAT","IT",year="2023"))
    @Test fun localAccountFilesAndPhotosAreIsolatedFromGuestAndOtherStudents() {
        val a="11111111-1111-4111-8111-111111111111";val b="22222222-2222-4222-8222-222222222222"
        Store(context,"guest").save(data)
        Store(context,a).save(data.copy(target=80))
        Store(context,b).save(data.copy(target=90))
        assertEquals(75,Store(context,"guest").load().target)
        assertEquals(80,Store(context,a).load().target)
        assertEquals(90,Store(context,b).load().target)
        assertNotEquals(AccountFiles.directory(context,a),AccountFiles.directory(context,b))
        assertTrue(runCatching{AccountFiles.directory(context,"../guest")}.isFailure)
        context.getSharedPreferences("online_account",0).edit().putString("active",a).commit()
        assertEquals(80,Store(context).load().target)
        AccountSession.clear(context)
        assertEquals(75,Store(context).load().target)
    }
    @Test fun syncDetectsBothSidedEditsAndNeverTreatsThemAsAnAutomaticOverwrite() {
        val hash=dataHash(data)
        assertEquals(SyncAction.MATCH,syncAction(data,hash,1,CloudCopy(1,data)))
        assertEquals(SyncAction.PUSH,syncAction(data.copy(target=80),hash,1,CloudCopy(1,data)))
        assertEquals(SyncAction.PULL,syncAction(data,hash,1,CloudCopy(2,data.copy(target=90))))
        assertEquals(SyncAction.CONFLICT,syncAction(data.copy(target=80),hash,1,CloudCopy(2,data.copy(target=90))))
        assertEquals(SyncAction.MATCH,syncAction(data,hash,1,CloudCopy(2,data)))
    }
    @Test fun remoteApplyCannotEraseAnEditMadeDuringNetworkRequest() {
        val store=Store(context);store.save(data)
        val localAtRequest=store.load()
        store.update{it.copy(target=85)}
        assertFalse(store.replaceIfUnchanged(localAtRequest,data.copy(target=90)))
        assertEquals(85,store.load().target)
    }
    @Test fun hashIgnoresMapOrderingAndServerRequiresHttps() {
        val a=data.copy(daysOff=linkedMapOf("2026-11-02" to "Strike","2026-11-03" to "Holiday"))
        val b=data.copy(daysOff=linkedMapOf("2026-11-03" to "Holiday","2026-11-02" to "Strike"))
        assertEquals(dataHash(a),dataHash(b))
        assertFalse(AccountApi.validUrl("http://example.com"));assertFalse(AccountApi.validUrl("https://user:password@example.com"))
        assertFalse(AccountApi.validUrl(""));assertTrue(AccountApi.validUrl("https://aware.example.com"))
    }
    @Test fun morningAndAfternoonUseFixedTimesAndSkipMarkedOrOffDays() {
        val monday=LocalDate.of(2026,11,16)
        val scheduled=data.copy(periods=listOf(Period("p","s","17:00",1,"2026-11-01")),subjects=listOf(Subject("s","Math")))
        assertEquals(monday.atTime(8,0),slotReminder(scheduled,monday,"08:00")!!.at)
        assertEquals(monday.atTime(16,0),slotReminder(scheduled,monday,"16:00")!!.at)
        assertNull(slotReminder(scheduled,monday.plusDays(5),"08:00"))
        assertNull(slotReminder(scheduled.copy(daysOff=mapOf(monday.toString() to "Strike")),monday,"16:00"))
        val completed=scheduled.copy(entries=listOf(Entry("$monday/p","s",monday.toString(),"cancelled")))
        assertNull(slotReminder(completed,monday,"16:00"))
        assertEquals(monday.plusWeeks(1),nextSlotReminder(scheduled,monday.atTime(11,0),"08:00")!!.date)
    }
    @Test fun bothNotificationsFireOnceAndAreCancelledWhenAttendanceIsComplete() {
        context.getSharedPreferences("reminders",0).edit().clear().commit()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val manager=context.getSystemService(NotificationManager::class.java);manager.cancelAll()
        val date=LocalDate.of(2026,11,16)
        val scheduled=data.copy(periods=listOf(Period("p","s","09:00",1,"2026-11-01")),subjects=listOf(Subject("s","Math")))
        Store(context).save(scheduled);AttendanceReminders.setEnabled(context,true,scheduled)
        AttendanceReminders.receive(context,true,date.atTime(8,0),ReminderSlot.MORNING)
        AttendanceReminders.receive(context,true,date.atTime(8,5),ReminderSlot.MORNING)
        assertEquals(1,shadowOf(manager).allNotifications.size)
        AttendanceReminders.receive(context,true,date.atTime(16,0),ReminderSlot.AFTERNOON)
        assertEquals(2,shadowOf(manager).allNotifications.size)
        val completed=scheduled.copy(entries=markUnmarkedPresent(scheduled,date))
        Store(context).save(completed);AttendanceReminders.schedule(context,completed,date.atTime(16,1))
        assertEquals(0,shadowOf(manager).allNotifications.size)
    }
}
