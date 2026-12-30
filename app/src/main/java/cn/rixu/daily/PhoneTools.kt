package cn.rixu.daily

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.speech.RecognizerIntent
import java.util.Locale

internal data class LocalTarget(val label:String,val component:ComponentName){
    fun launch():Intent=Intent.makeMainActivity(component)
}
/** Package names stay local. A model may suggest a label but never a component,
 * arbitrary URI, intent string, file path, permission or executable. */
@Suppress("DEPRECATION")
internal fun Context.appTargets():List<LocalTarget>{
    val pm=packageManager
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
        .mapNotNull{resolve->
            val info=resolve.activityInfo
            if(info==null||!info.enabled||!info.exported||info.packageName==packageName)null
            else LocalTarget(resolve.loadLabel(pm).toString(),ComponentName(info.packageName,info.name))
        }.distinctBy{it.component}.sortedBy{it.label.lowercase(Locale.ROOT)}
}
internal fun voiceRequest()=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply{
    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    putExtra(RecognizerIntent.EXTRA_PROMPT,"说说你想完成什么")
    putExtra(RecognizerIntent.EXTRA_LANGUAGE,"zh-CN")
    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true)
    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,2)
}
internal fun ActionSpec.phoneIntent(packageName:String):Intent=when(move){
    Move.ALARM->Intent(AlarmClock.ACTION_SET_ALARM)
        .putExtra(AlarmClock.EXTRA_HOUR,minute/60).putExtra(AlarmClock.EXTRA_MINUTES,minute%60)
        .putExtra(AlarmClock.EXTRA_MESSAGE,title).putExtra(AlarmClock.EXTRA_SKIP_UI,false)
    Move.TIMER->Intent(AlarmClock.ACTION_SET_TIMER)
        .putExtra(AlarmClock.EXTRA_LENGTH,minutes*60).putExtra(AlarmClock.EXTRA_MESSAGE,title)
        .putExtra(AlarmClock.EXTRA_SKIP_UI,false)
    Move.CALENDAR->Intent(Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI).apply{
        val begin=date.whenAt(minute)
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,begin)
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME,begin+(if(minutes==0)60 else minutes)*60000L)
        putExtra(CalendarContract.Events.TITLE,title)
        putExtra(CalendarContract.Events.DESCRIPTION,body)
        if(target.isNotBlank())putExtra(CalendarContract.Events.EVENT_LOCATION,target)
    }
    Move.MAIL->Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:"+Uri.encode(target,"@"))).apply{
        if(target!="")putExtra(Intent.EXTRA_EMAIL,arrayOf(target))
        putExtra(Intent.EXTRA_SUBJECT,title);putExtra(Intent.EXTRA_TEXT,body)
    }
    Move.DIAL->Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",target,null))
    Move.SHARE->Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT,body).putExtra(Intent.EXTRA_SUBJECT,title),"选择分享位置")
    Move.MAP->Intent(Intent.ACTION_VIEW,Uri.parse("geo:0,0?q="+Uri.encode(title)))
    Move.WEB->Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY,title)
    Move.SETTINGS->when(title){
        "无线网络"->Intent(Settings.ACTION_WIFI_SETTINGS)
        "蓝牙"->Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        "通知"->Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName)
        "显示"->Intent(Settings.ACTION_DISPLAY_SETTINGS)
        "声音"->Intent(Settings.ACTION_SOUND_SETTINGS)
        "存储空间"->Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
        "省电"->Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        "应用"->Intent(Settings.ACTION_APPLICATION_SETTINGS)
        "日期和时间"->Intent(Settings.ACTION_DATE_SETTINGS)
        "定位"->Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        "系统设置"->Intent(Settings.ACTION_SETTINGS)
        else->throw UserIssue("没有此设置面板")
    }
    else->throw UserIssue("该操作需要先选择应用或日序页面")
}

internal fun ProducedFile.showIntent(share:Boolean):Intent{
    val item=if(share)Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri)
        else Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime)
    item.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(item,if(share)"分享本次产物"else "用其他应用查看")
}
internal fun Context.startChecked(action:Intent){
    try{startActivity(action)}
    catch(e:SecurityException){throw UserIssue("当前应用无法接收这个操作，请检查授权")}
    catch(e:Exception){throw UserIssue("手机上没有可用的应用来处理，未执行")}
}
