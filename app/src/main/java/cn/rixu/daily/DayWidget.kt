package cn.rixu.daily
import android.app.*
import android.appwidget.*
import android.content.*
import android.net.Uri
import android.os.Build
import android.util.SizeF
import android.text.Spanned
import android.text.SpannableString
import android.text.style.StrikethroughSpan
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.*
import java.time.LocalDate

class DayWidget:AppWidgetProvider(){
    override fun onReceive(context:Context,intent:Intent){
        if(intent.action==Intent.ACTION_SCREEN_ON&&(lastDate==null||lastDate==dayNow()))return
        val c=context.applicationContext
        val r=c.repo
        val finish=goAsync()
        r.scope.launch{
            try{
                if(intent.action==toggle){
                    val id=intent.getStringExtra("id").orEmpty()
                    val completed=intent.getBooleanExtra("completed",true)
                    r.commit{b->
                        val t=b.task(id)
                        if(t==null||t.day!=dayNow()||t.done==completed||!b.config.widgetTitles||t.source!=""&&b.config.diaryLock)b
                        else b.putTask(t.marked(completed))
                    }
                }
                refresh(c,r.snapshot())
            }catch(_:Exception){r.error.value="桌面小组件暂时未更新"}
            finally{finish.finish()}
        }
    }
    companion object {
        @Volatile private var lastDate:String?=null
        // Manifest DATE_CHANGED may be suppressed for background apps. Refresh active providers on
        // date changes and on the next screen-on, and keep the non-wakeup alarm for a cold process.
        fun observeDate(app:Context){
            val filter=IntentFilter(Intent.ACTION_DATE_CHANGED).apply{addAction(Intent.ACTION_SCREEN_ON)}
            androidx.core.content.ContextCompat.registerReceiver(app,DayWidget(),filter,androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        private const val toggle="cn.rixu.daily.MARK_TASK"
        private const val flags=PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        private val rows=intArrayOf(R.id.wRow0,R.id.wRow1,R.id.wRow2)
        private val boxes=intArrayOf(R.id.wCheck0,R.id.wCheck1,R.id.wCheck2)
        private val labels=intArrayOf(R.id.wName0,R.id.wName1,R.id.wName2)
        private val times=intArrayOf(R.id.wTime0,R.id.wTime1,R.id.wTime2)
        fun component(c:Context)=ComponentName(c,DayWidget::class.java)
        internal fun layouts(c:Context,b:Book):(Int,Int)->RemoteViews {
            val day=LocalDate.now()
            val tasks=b.dayTasks(day)
            val done=tasks.count{it.done}
            val course=requireNotNull(c.repo.course)
            val next=course.next(b)
            val progress=b.progress(next)
            val cfg=b.config
            fun open(page:String="today",id:String=""):PendingIntent {
                val i=Intent(c,MainActivity::class.java).setAction("cn.rixu.daily.OPEN")
                    .setData(Uri.Builder().scheme("rixu").authority("widget").appendPath(page).appendPath(id).build())
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra("id",id).putExtra("type",page)
                return PendingIntent.getActivity(c,0,i,flags)
            }
            fun variant(w:Int,h:Int):RemoteViews{
                val largeText=c.resources.configuration.fontScale>1.3f
                val small=w<if(largeText)262 else 214
                val learn=cfg.study(day,0)&&h>=if(largeText)132 else 116
                val available=h-53-(if(learn)38 else 0)
                val unit=if(largeText)43 else 35
                val want=if(cfg.widgetTitles)tasks.size.coerceIn(1,3) else 1
                val tools=!small&&available>=unit*minOf(want,2)+51
                val spare=available-if(tools)49 else 0
                val maxRows=(spare/unit).coerceIn(1,3)
                val phrase=learn&&!small&&spare-unit*want>=if(largeText)137 else 98
                val views=RemoteViews(c.packageName,R.layout.widget)
                fun show(n:Int,yes:Boolean)=views.setViewVisibility(n,if(yes)View.VISIBLE else View.GONE)
                val speaker=w>=if(largeText)374 else 294
                val date=when{
                    w<if(largeText)252 else 188->day.monthValue.toString()+"/"+day.dayOfMonth
                    !largeText&&w>=348->day.cn()+"  "+day.weekName()
                    else->day.cn()
                }
                views.setTextViewText(R.id.wDay,date)
                views.setTextViewText(R.id.wCount,"$done / ${tasks.size}")
                show(R.id.wCat,cfg.cat&&w>=if(largeText)305 else 242)
                show(R.id.wSpeak,speaker)
                if(speaker)views.setOnClickPendingIntent(R.id.wSpeak,open("spoken"))
                show(R.id.wCount,w>=if(largeText)233 else 186)
                show(R.id.wQuick,tools)
                show(R.id.wPhrase,phrase)
                if(phrase){
                    views.setTextViewText(R.id.wEnglish,next.phrase)
                    views.setTextViewText(R.id.wMeaning,next.gloss)
                    views.setOnClickPendingIntent(R.id.wPhrase,open("continueLesson"))
                }
                if(tools){
                    views.setOnClickPendingIntent(R.id.wMeal,open("meal"))
                    views.setOnClickPendingIntent(R.id.wJournal,open("diary"))
                    views.setOnClickPendingIntent(R.id.wFocus,open("focus"))
                }
                views.setOnClickPendingIntent(R.id.wAll,open())
                views.setOnClickPendingIntent(R.id.wTop,open())
                views.setOnClickPendingIntent(R.id.wDay,open())
                views.setOnClickPendingIntent(R.id.wAdd,open("add"))
                views.setOnClickPendingIntent(R.id.wCat,open("world"))
                views.setOnClickPendingIntent(R.id.wLearn,open("continueLesson"))
                views.setTextViewText(R.id.wTitle,if(small)"听英语" else next.title+" · 第 ${progress.line.coerceAtMost(2)+1} 句")
                show(R.id.wLearn,learn)
                for(j in 0..2){
                    val t=tasks.getOrNull(j)
                    val reveal=cfg.widgetTitles&&t!=null
                    if(j>0&&(!reveal||j>=maxRows)){show(rows[j],false);continue}
                    show(rows[j],true)
                    val secret=cfg.diaryLock&&!t?.source.isNullOrEmpty()
                    val name=when{
                        t==null->if(small)"添加待办"else "今天还没有安排"
                        !cfg.widgetTitles->if(done==tasks.size)"今天都完成了" else "还有 ${tasks.size-done} 件事"
                        secret->"来自日记的待办"
                        t.steps.isNotEmpty()&&!small->t.progressLabel()+"  "+t.title.replace("\n"," ").take(48)
                        else->t.title.replace("\n"," ").take(55)
                    }
                    val intent=when{t==null->open("add");!cfg.widgetTitles->open();else->open("task",t.id)}
                    // Keep the text color resource in the layout so the launcher
                    // resolves it against its own current day/night configuration.
                    val shown=if(reveal&&t?.done==true&& !secret)SpannableString(name).apply{
                        setSpan(StrikethroughSpan(),0,length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }else name
                    views.setTextViewText(labels[j],shown)
                    views.setTextViewText(times[j],if(reveal&&!secret&&!small)t?.minute?.hm().orEmpty()else "")
                    views.setOnClickPendingIntent(labels[j],intent)
                    views.setOnClickPendingIntent(times[j],intent)
                    views.setOnClickPendingIntent(rows[j],intent)
                    show(boxes[j],reveal&&!secret)
                    if(t!=null&&reveal&&!secret){
                        val i=Intent(c,DayWidget::class.java).setAction(toggle)
                            .setData(Uri.Builder().scheme("rixu").authority("widget").appendPath(t.id).appendPath(t.done.toString()).build())
                            .putExtra("id",t.id).putExtra("completed",!t.done)
                        views.setOnClickPendingIntent(boxes[j],PendingIntent.getBroadcast(c,0,i,flags))
                        views.setImageViewResource(boxes[j],if(t.done)R.drawable.ic_square_rounded_check else R.drawable.ic_square_rounded)
                        views.setContentDescription(boxes[j],if(t.done)"撤销完成" else "勾选完成")
                    }
                }
                return views
            }
            return ::variant
        }
        @android.annotation.SuppressLint("ScheduleExactAlarm")
        @Synchronized fun refresh(c:Context,b:Book){
            val host=AppWidgetManager.getInstance(c)?:return
            val ids=host.getAppWidgetIds(component(c))
            val alarm=c.getSystemService(AlarmManager::class.java)
            val midnight=PendingIntent.getBroadcast(c,9433,Intent(c,DayWidget::class.java).setAction("cn.rixu.daily.NEW_DAY"),flags)
            if(ids.isEmpty()){lastDate=null;alarm.cancel(midnight);return}
            val variant=layouts(c,b)
            for(id in ids){
                val opts=host.getAppWidgetOptions(id)
                val w=opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,260)
                val h=opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,132)
                val maxW=opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH,w).coerceAtLeast(w)
                val maxH=opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,h).coerceAtLeast(h)
                val combined=if(Build.VERSION.SDK_INT>=31){
                    @Suppress("DEPRECATION")
                    val sizes=opts.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                        .orEmpty().distinct().filter{it.width>0&&it.height>0}.take(16)
                    if(sizes.isNotEmpty())RemoteViews(sizes.associateWith{variant(it.width.toInt(),it.height.toInt())})
                    else null
                }else null
                host.updateAppWidget(id,combined?:RemoteViews(variant(maxW,h),variant(w,maxH)))
            }
            lastDate=dayNow()
            val at=LocalDate.now().plusDays(1).toString().whenAt(0)+1500L
            if(c.precise())try{alarm.setExact(AlarmManager.RTC,at,midnight);return}catch(_:SecurityException){}
            alarm.setWindow(AlarmManager.RTC,at,600000L,midnight)
        }
    }
}

