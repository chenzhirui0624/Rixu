package cn.rixu.daily

import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.launch
import java.time.LocalDate

data class Ring(val at:Long,val type:String,val title:String,val id:String="")
fun Preferences.study(d:LocalDate,type:Int):Boolean{
    val days=when(type){0->engDays;1->examDays;else->essayDays}
    return d.dayOfWeek.value.toString() in days && d.toString()>=(if(type==0)studyPause else examPause)
}
fun Preferences.quiet(minute:Int)=quietStart!=quietEnd && (if(quietStart<quietEnd)minute in quietStart until quietEnd else minute>=quietStart||minute<quietEnd)
fun Context.notifyOn()=NotificationManagerCompat.from(this).areNotificationsEnabled()
fun Context.precise()= Build.VERSION.SDK_INT<31 || getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
object Reminders {
    private const val channel="daily-v1"
    private const val action="cn.rixu.daily.RING"
    private const val snooze="cn.rixu.daily.SNOOZE"
    private const val wake="cn.rixu.daily.AGAIN"
    fun accepts(value:String?)=value in setOf(action,snooze,wake,Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_MY_PACKAGE_REPLACED)||(Build.VERSION.SDK_INT>=31&&value==AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
    private const val flags=PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    private fun service(c:Context)=c.getSystemService(AlarmManager::class.java)
    private fun sender(c:Context)=PendingIntent.getBroadcast(c,4256,Intent(c,AlarmReceiver::class.java).setAction(action),flags)
    fun events(b:Book,from:Long,to:Long=Long.MAX_VALUE):List<Ring>{
        val pending=mutableListOf<Ring>()
        val today=from.local().toLocalDate()
        val paused=b.goals.filter{it.paused}.map{it.id}.toSet()
        fun add(r:Ring){if(r.at>=from&&r.at<=to)pending+=r}
        b.activeFocus()?.takeIf{it.until>0}?.let{add(Ring(it.until,"focus",if(it.stepKey=="")"专注时间到，休息一下吧"else "这一步时间到了，点开继续下一步"))}
        for(t in b.tasks){
            if(t.project in paused||t.alert<0||t.done)continue
            val title=if(b.config.diaryLock&&t.source!="")"有一件待办到时间了" else t.title
            if(t.repeat.isEmpty()){
                t.reminder()?.let{add(Ring(it,"task",title,t.id))}
            }else{
                val delta=if(t.minute<0&&t.due!="") t.due.asDay().toEpochDay()-t.day.asDay().toEpochDay() else 0
                var d=maxOf(today.minusDays(delta+1),t.day.asDay())
                var left=(47+t.skips.size*7).coerceAtMost(3760)
                while(left-->0 && (t.until==""||d.toString()<=t.until)){
                    if(t.happens(d)){
                        val one=t.forDate(d);val at=one.reminder()
                        if(at!=null&&at>=from){add(Ring(at,"task",title,one.id));break}
                    }
                    d=d.plusDays(1)
                }
            }
        }
        with(b.config){
            for(type in 0..2) {
                val t=when(type){0->engTime;1->examTime;else->diaryTime}
                if(t<0)continue
                val resume=when(type){0->studyPause;1->examPause;else->""}
                val start=if(resume!=""&&resume>today.toString())resume.asDay()else today
                for(i in 0..8){
                    val d=start.plusDays(i.toLong());val at=d.toString().whenAt(t)
                    if(at<from)continue
                    if(type==0&&study(d,0)){add(Ring(at,"english","听一段职场对话"));break}
                    if(type==1&&(study(d,1)||study(d,2))){add(Ring(at,"exam","今天的备考练习"));break}
                    if(type==2){add(Ring(at,"diary","留几分钟，记下今天"));break}
                }
            }
        }
        b.resources.filter{it.review!=""}.forEach{add(Ring(it.review.whenAt(540),"resource","复习「"+it.title+"」",it.id))}
        return pending.sortedBy{it.at}
    }
    @SuppressLint("ScheduleExactAlarm")
    private fun set(c:Context,at:Long,intent:PendingIntent){
        val alarm=service(c)
        if(c.precise()){
            try{alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,intent);return}catch(_:SecurityException){}
        }
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,intent)
    }
    @Synchronized fun schedule(c:Context,b:Book){
        val pi=sender(c)
        if(!c.notifyOn()){service(c).cancel(pi);return}
        val next=events(b,now()+10).firstOrNull()
        // Preserve earlier timestamps on cold start so a delayed system broadcast can still be delivered.
        if(next==null){service(c).cancel(pi);return}
        val send=Intent(c,AlarmReceiver::class.java).setAction(action).putExtra("at",next.at)
        set(c,next.at,PendingIntent.getBroadcast(c,4256,send,flags))
    }
    private fun Ring.extras(i:Intent)=i.putExtra("type",type).putExtra("id",id).putExtra("title",title)
    @SuppressLint("MissingPermission")
    private fun post(c:Context,b:Book,r:Ring){
        if(!c.notifyOn())return
        val l=now().local()
        if(b.config.quiet(l.hour*60+l.minute)&&r.type!="focus")return
        val nm=c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(channel,"日程和学习提醒",NotificationManager.IMPORTANCE_DEFAULT))
        val code=(r.type+r.id).hashCode()
        val tap=PendingIntent.getActivity(c,code,r.extras(Intent(c,MainActivity::class.java)).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),flags)
        val delay=PendingIntent.getBroadcast(c,code,r.extras(Intent(c,AlarmReceiver::class.java)).setAction(snooze),flags)
        val note=NotificationCompat.Builder(c,channel)
            .setSmallIcon(R.drawable.ic_bell).setContentTitle(if(r.type=="focus")"专注结束" else "日序")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentText(r.title.take(128))
            .setAutoCancel(true).setContentIntent(tap)
        if(r.type!="focus")note.addAction(R.drawable.ic_clock,"10 分钟后",delay)
        nm.notify(code,note.build())
    }
    fun dispatch(c:Context,b:Book,intent:Intent) {
        val at=now()
        when(intent.action){
            action->{
                val start=intent.getLongExtra("at",at).coerceAtLeast(at-6*3600000)
                if(start<=at+1000)events(b,start,at+1000).forEach{post(c,b,it)}
            }
            snooze,wake->{
                val r=Ring(at,intent.getStringExtra("type").orEmpty(),intent.getStringExtra("title").orEmpty(),intent.getStringExtra("id").orEmpty())
                val code=(r.type+r.id).hashCode()
                if(intent.action==snooze){
                    c.getSystemService(NotificationManager::class.java).cancel(code)
                    set(c,at+600000,PendingIntent.getBroadcast(c,code,r.extras(Intent(c,AlarmReceiver::class.java)).setAction(wake),flags))
                }else{
                    val message=when(r.type){
                        "task"->b.task(r.id)?.takeIf{!it.done&&it.alert>=0}?.let{t->r.copy(title=if(t.source.isNotEmpty()&&b.config.diaryLock)"有一件待办到时间了"else t.title)}
                        "resource"->b.resources.byId(r.id)?.takeIf{it.review!=""}?.let{r.copy(title="复习「"+it.title+"」")}
                        else->r
                    }
                    if(message!=null)post(c,b,message)
                }
            }
        }
        schedule(c,b)
    }
}
class AlarmReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent) {
        if(!Reminders.accepts(intent.action))return
        val pending=goAsync()
        val c=context.applicationContext;val r=c.repo
        r.scope.launch {
            try{Reminders.dispatch(c,r.snapshot(),intent)}
            catch(_:Throwable){r.error.value="未能设置提醒，请检查系统通知权限"}
            finally{pending.finish()}
        }
    }
}
