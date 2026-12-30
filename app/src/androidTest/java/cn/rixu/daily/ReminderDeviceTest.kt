package cn.rixu.daily

import android.app.NotificationManager
import android.content.Intent
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderDeviceTest{
    @Test fun actualAlarmAndSystemNotification()=runBlocking{
        val c=InstrumentationRegistry.getInstrumentation().targetContext
        Assume.assumeTrue(c.packageName.endsWith(".testbed")&&c.notifyOn()&&c.precise())
        val nm=c.getSystemService(NotificationManager::class.java)
        val r=c.repo
        val before=r.snapshot()
        val fire=now()+5500
        val whenDone=Focus(name="小休测试",total=6,left=6,until=fire)
        val code="focus".hashCode()
        nm.cancel(code)
        try{
            r.commit{Book(focus=listOf(whenDone))}
            val end=SystemClock.elapsedRealtime()+18000L
            while(SystemClock.elapsedRealtime()<end&&nm.activeNotifications.none{it.id==code})Thread.sleep(120)
            val item=nm.activeNotifications.firstOrNull{it.id==code}
            assertNotNull("System should fire the alarm and publish the notification",item)
            assertTrue(now()>=fire-500)
            assertEquals("专注结束",item!!.notification.extras.getString("android.title"))
            assertNotNull(item.notification.contentIntent)
            android.util.Log.i("RixuQA","Focus alert observed "+(now()-fire)+" ms after target")
        } finally{nm.cancel(code);r.commit{before}}
        Unit
    }

    @Test fun scheduleFollowsDayExceptionsAndPrivacy(){
        val d=LocalDate.of(2027,1,9)
        val day=d.toString()
        val from=day.whenAt(480)
        val upcoming=LocalDate.of(2027,1,11)
        val prefs=Preferences(quietStart=1320,quietEnd=430,diaryLock=true,engDays="1234567",engTime=490,studyPause=upcoming.toString(),examTime=540,examDays="7")
        val tasks=listOf(
            Task("d","私人标题",day,550,alert=10,source="e",repeat="D",skips=setOf(day)),
            Task("f","计划",day,800,alert=0),
            Task("done","已完成",day,800,alert=0,done=true),
            Task("paused","暂停",day,720,alert=0,project="g"),
            Task("next","下周",day,930,alert=0,repeat="12345"))
        val b=Book(config=prefs,tasks=tasks,goals=listOf(Goal("g",paused=true)))
        val e=Reminders.events(b,from)
        assertEquals(5,e.size)
        assertEquals(day.whenAt(800),e.first().at)
        val hidden=e.first{it.id.startsWith("d@")}
        assertEquals(d.plusDays(1).toString().whenAt(540),hidden.at)
        assertFalse(hidden.title.contains("私人"))
        assertEquals(upcoming.toString().whenAt(490),e.first{it.type=="english"}.at)
        assertTrue(prefs.quiet(90))
        assertFalse(prefs.quiet(880))
        assertEquals(1,Reminders.events(b,from,day.whenAt(1320)).size)
        assertFalse(Reminders.accepts(Intent.ACTION_VIEW))
    }
}
