package cn.rixu.daily

import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi

internal fun Context.workIntent()=Intent(this,MainActivity::class.java)
    .putExtra("type","assistant")
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)

/** The tile never accepts commands or opens content on top of a locked phone. */
class QuickWork:TileService(){
    override fun onStartListening(){
        super.onStartListening()
        qsTile?.apply{
            label="日序助手"
            state=Tile.STATE_INACTIVE
            if(Build.VERSION.SDK_INT>=29)subtitle="处理工作"
            updateTile()
        }
    }
    override fun onClick(){
        super.onClick()
        if(isLocked)unlockAndRun{show()}else show()
    }
    private fun show(){
        runCatching{
            val launch=workIntent()
            if(Build.VERSION.SDK_INT>=34)startActivityAndCollapse(
                PendingIntent.getActivity(this,401,launch,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            else launchOnOlderDevice(launch)
        }.onFailure{
            android.widget.Toast.makeText(this,"暂时不能打开助手，请从日序中进入",android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    // The PendingIntent overload is absent before Android 14. Keep the legacy API
    // isolated here and never call it on a device that supports the new overload.
    @Suppress("DEPRECATION")
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchOnOlderDevice(launch:Intent){
        check(Build.VERSION.SDK_INT < 34)
        startActivityAndCollapse(launch)
    }
}
@RequiresApi(33)
internal fun Context.installQuickWork(report:(String)->Unit){
    val help="请在手机下拉面板的编辑菜单里添加「日序助手」"
    runCatching{
        getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(this,QuickWork::class.java),"日序助手",Icon.createWithResource(this,R.drawable.ic_wand),mainExecutor
        ){code->
            report(when(code){
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED->"已加到下拉快捷开关"
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED->"日序助手已在下拉面板"
                else->help
            })
        }
    }.onFailure{report(help)}
}

/** A pinned intent contains only the durable flow ID. Opening it always starts
 * at the preparation screen even after a previous successful run. */
internal fun Context.flowIntent(id:String):Intent=workIntent().apply{
    action=Intent.ACTION_VIEW
    putExtra("type","flow")
    putExtra("id",id)
}
internal fun Context.flowShortcut(flow:WorkFlow):android.content.pm.ShortcutInfo{
    need(flow.id.matches(Regex("[A-Za-z0-9-]{1,96}")),"流程标识无效")
    return android.content.pm.ShortcutInfo.Builder(this,"desk-flow-"+flow.id)
        .setShortLabel(flow.name.officeCut(15))
        .setLongLabel(flow.name.officeCut(42))
        .setIcon(Icon.createWithResource(this,applicationInfo.icon))
        .setIntent(flowIntent(flow.id)).build()
}
internal fun Context.pinFlow(flow:WorkFlow):Boolean{
    val manager=getSystemService(android.content.pm.ShortcutManager::class.java)?:return false
    return manager.isRequestPinShortcutSupported&&manager.requestPinShortcut(flowShortcut(flow),null)
}

