@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class,androidx.compose.foundation.ExperimentalFoundationApi::class)
package cn.rixu.daily

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.time.*
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.io.File

import android.os.Build
import android.provider.Settings
import android.app.AlarmManager
import android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
import androidx.compose.foundation.text.selection.SelectionContainer

@Composable fun SettingsHome(){
    val s=ui;val b=book;val p=b.config
    val last=remember(s.externalReturn){s.r.local.getLong("lastGood",0)}
    Pad("设置",actions={Tool(R.drawable.ic_search,"全局查找"){s.open("search")}}){
        Line("备份与恢复",if(last==0L)"创建加密备份，或从旧手机恢复"else "上次校验 · "+last.stamp(),R.drawable.ic_database_export){s.open("backup")}
        Line("模型与服务","统一管理 API 和各项功能使用的模型",R.drawable.ic_key){s.open("models")}
        Line("导入与导出","日记、待办、词句、错题、餐食和体重",R.drawable.ic_arrows_exchange){s.open("exchange")}
        Line("餐食与体重","饮食记录、热量、体重趋势与识图",R.drawable.ic_bowl_chopsticks){s.open("meals",day=s.day)}
        Line("桌面小组件","查看清单、快速添加和续听英语",R.drawable.ic_layout_list){s.open("widget")}
        Line("提醒与免打扰",icon=R.drawable.ic_bell,value=if(s.app.notifyOn())"已允许"else"未开通知"){s.open("remind")}
        Line("学习计划",icon=R.drawable.ic_calendar_week){s.open("schedule")}
        Line("语音和听写设置",icon=R.drawable.ic_headphones){s.open("speech")}
        Label("日记和外观")
        Flag("日记锁",p.diaryLock,"用手机的屏幕锁验证。离开应用后重新上锁，隐藏搜索内容，禁用应用截图。"){
            s.verify(true){s.config{a->a.copy(diaryLock=it)};s.notify(if(it)"日记锁已开启"else"日记锁已关闭")}
        }
        Flag("回顾页统计",p.showStats,"显示完成数和专注时长"){x->s.config{it.copy(showStats=x)}}
        Label("纸张颜色")
        Choices(listOf("跟随系统","暖白","深色"),p.display){i->s.config{it.copy(display=i)}}
        Gap(13);Rule();Label("正文字体")
        Choices(listOf("MiSans","跟随系统"),if(p.systemFont)1 else 0){i->s.config{it.copy(systemFont=i==1)}}
        Gap(12)
        SheetNote{
            Txt("这周的例会改到周五上午。",bold=true)
            Gap(4);Txt("Friday at 10:30 works for me.")
            Gap(4);Hint("字号跟随手机的显示设置")
        }
        Gap(17);Rule();Label("暹罗猫")
        Flag("在首页显示小猫",p.cat,"关闭插画后，仍可以从这里进入家园。"){x->s.config{it.copy(cat=x)}}
        Line(petTitle(b.pet),"探索、钓鱼、菜园和布置房间",R.drawable.ic_paw){s.open("world")}
        Line("宠物和画面设置",icon=R.drawable.ic_settings_2,value=qualityNames.getOrNull(p.energyMode).orEmpty()){s.open("petPrefs")}
        Line("和"+b.pet.name+"聊天","本地互动或连接个人模型",R.drawable.ic_message_circle){s.open("chat")}
        Gap(14);Label("本机")
        Line("存储和扩展词库",icon=R.drawable.ic_database){s.open("storage")}
        Line("关于日序",icon=R.drawable.ic_info_circle,value=BuildConfig.VERSION_NAME){s.open("about")}
    }
}
fun petTitle(p:Pet)=p.name+"的家园"
val qualityNames=listOf("自适应","省电","流畅")
@Composable fun PetPrefs(){
    val s=ui;val b=book
    var name by rememberSaveable{mutableStateOf(b.pet.name)}
    Pad("宠物和画面"){
        Label("怎么称呼小猫？")
        Row(verticalAlignment=Alignment.CenterVertically){
            Field(name,"给小猫起个名字",Modifier.weight(1f),limit=8){name=it}
            Inline("保存",enabled=name.isNotBlank()&&name.trim()!=b.pet.name){
                s.update{it.copy(pet=it.pet.copy(name=name.trim()))};s.notify("名字已保存")
            }
        }
        Label("3D 画面")
        Choices(qualityNames,b.config.energyMode){i->s.config{it.copy(energyMode=i)}}
        Gap(10)
        Hint(when(b.config.energyMode){
            1->"走动时最高 24 帧，静止时 12 帧。降低分辨率，关闭边缘平滑。"
            2->"优先保证转向和移动流畅，最高 60 帧，静止时 24 帧。耗电可能增加。"
            else->"走路、转视角时最高 60 帧。设备繁忙时回到 30 帧，静止后降至 15 帧。"
        })
        Gap(12)
        Flag("减少场景特效",b.config.reducedFX,"关闭飘雪、花粉和部分水面与植物动画。"){x->s.config{it.copy(reducedFX=x)}}
        Label("小镇光线")
        Choices(listOf("原景","日光","黄昏","夜色"),b.config.lightMode){i->s.config{it.copy(lightMode=i)}}
        Gap(7);Hint("星灯学院和矿洞会保留各自的夜色。")
        Label("游玩习惯")
        Flag("默认慢游",b.config.calmPlay,"钓鱼更宽松，小游戏也能在开始前单独选难度。"){x->s.config{it.copy(calmPlay=x)}}
        Flag("显示当前任务",b.config.showQuest,"关闭后保留任务入口，散步时不显示目标。"){x->s.config{it.copy(showQuest=x)}}
        Gap(10);Flag("家园音效",b.config.gameSounds,"摸猫、钓鱼和收获时播放短音效，离开家园即停止。"){x->s.config{it.copy(gameSounds=x)}}
        Gap(10);Flag("互动时轻振",b.config.haptic){x->s.config{it.copy(haptic=x)}}
        Line("和"+b.pet.name+"聊天",icon=R.drawable.ic_message_circle){s.open("chat")}
        Line("设置我的模型 API",icon=R.drawable.ic_key){s.open("chatApi")}
        Gap(20);Primary("进入家园",icon=R.drawable.ic_paw){s.open("world")}
    }
}
@Composable fun ReminderPanel(){
    val s=ui;val b=book;val p=b.config;val c=LocalContext.current
    val enabled=remember(s.externalReturn){s.app.notifyOn()}
    val precise=remember(s.externalReturn){s.app.precise()}
    fun ask(on:Boolean){if(on&&!enabled)s.notifications?.invoke()}
    Pad("提醒与免打扰"){
        Line("系统通知",if(enabled)"当前允许提醒" else "未授权，首页仍可查看安排",R.drawable.ic_bell){
            if(!enabled)s.notifications?.invoke()else runCatching{c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName))}
        }
        if(Build.VERSION.SDK_INT>=31)Line("准时提醒",if(precise)"已允许系统闹钟按时触发"else"系统可能合并或推迟提醒。可按需授权。",R.drawable.ic_alarm){
            runCatching{c.startActivity(Intent(ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+c.packageName)))}
                .onFailure{s.notify("请在系统特殊权限中允许闹钟和提醒")}
        }
        Label("每天的安排")
        Hint("职场英语和备考只在练习日提醒。资料复习日默认早上 9 点提醒。")
        TimeChoice("职场英语",p.engTime){v->s.config{it.copy(engTime=v)};ask(v>=0)}
        TimeChoice("考公练习",p.examTime){v->s.config{it.copy(examTime=v)};ask(v>=0)}
        TimeChoice("写日记",p.diaryTime){v->s.config{it.copy(diaryTime=v)};ask(v>=0)}
        Line("编辑练习日",icon=R.drawable.ic_calendar){s.open("schedule")}
        Label("免打扰时段")
        Hint("这段时间不发送日常提醒。你主动开始的专注计时仍会提醒。起止相同即关闭。")
        TimeChoice("开始",p.quietStart,clear=false){v->s.config{it.copy(quietStart=v)}}
        TimeChoice("结束",p.quietEnd,clear=false){v->s.config{it.copy(quietEnd=v)}}
        val rings=remember(b,s.externalReturn){Reminders.events(b,now()).take(6)}
        if(rings.isNotEmpty()){
            Label("接下来的提醒")
            rings.forEach{ring->
                val local=ring.at.local()
                val quiet=p.quiet(local.hour*60+local.minute)&&ring.type!="focus"
                Line(ring.title,ring.at.stamp(),value=when{!enabled->"通知关闭";quiet->"免打扰";else->""})
            }
        }
    }
}
@Composable fun StudySchedule(){
    val b=book;val s=ui;val p=b.config
    var examName by rememberSaveable{mutableStateOf(p.exam)}
    fun resume(x:String)=if(x>dayNow())"暂停到 $x"else "暂停一周"
    Pad("学习计划",actions={Tool(R.drawable.ic_bell,"练习时间"){s.open("remind")}}){
        Hint("点亮练习日，清空一行可暂停该项。更改安排不会丢失进度。")
        Label("职场英语","每天 ${p.engMins} 分钟")
        WeekPick(p.engDays){days->s.config{it.copy(engDays=days)}}
        Gap(10)
        val lengths=listOf(5,10,15,20,30,45,60)
        Choices(lengths.take(5).map{"$it 分"},lengths.indexOf(p.engMins)){n->s.config{it.copy(engMins=lengths[n])}}
        Row{
            Inline(if(p.studyPause>dayNow())"立即恢复"else "暂停一周"){s.config{it.copy(studyPause=if(it.studyPause<=dayNow())LocalDate.now().plusWeeks(1).toString() else "")}}
            if(p.studyPause>dayNow())Hint(resume(p.studyPause),Modifier.align(Alignment.CenterVertically))
        }
        Rule()
        Label("备考方向")
        val names=listOf("国考","省考")
        Choices(names+"自定义",names.indexOf(p.exam).let{if(it==-1||examName !in names)2 else it}){n->
            examName=names.getOrNull(n).orEmpty()
            if(n<2)s.config{it.copy(exam=names[n])}
        }
        if(examName !in names){
            Gap(9)
            Row(verticalAlignment=Alignment.CenterVertically){
                Field(examName,"考试名称",Modifier.weight(1f),limit=32){examName=it}
                Inline("保存",enabled=examName.isNotBlank()){
                    val name=examName.trim();s.config{it.copy(exam=name)};s.notify("考试名称已保存")
                }
            }
        }
        DayChoice("考试日期",p.examDate,"待定"){d->s.config{it.copy(examDate=d)}}
        if(p.examDate!="")Inline("把倒计时放到首页",icon=R.drawable.ic_hourglass){
            val g=b.goals.firstOrNull{it.title==p.exam&&it.period=="考试"}
            s.update{it.updateGoal((g?:Goal(title=p.exam,period="考试")).copy(target=p.examDate,countdown=1))}
            s.notify("已添加到目标，可在计划中调整")
        }
        Label("行测练习");WeekPick(p.examDays){days->s.config{it.copy(examDays=days)}}
        Label("申论练习");WeekPick(p.essayDays){days->s.config{it.copy(essayDays=days)}}
        Label("每个练习日","预留 ${p.examMins} 分钟")
        Choices(lengths.drop(1).map{"$it 分"},lengths.indexOf(p.examMins)-1){n->s.config{it.copy(examMins=lengths[n+1])}}
        Row{
            Inline(if(p.examPause>dayNow())"立即恢复"else "暂停备考一周"){s.config{it.copy(examPause=if(it.examPause<=dayNow())LocalDate.now().plusWeeks(1).toString()else "")}}
            if(p.examPause>dayNow())Hint(resume(p.examPause),Modifier.align(Alignment.CenterVertically))
        }
        val total=p.examMins*(p.examDays+p.essayDays).toSet().size+p.engMins*p.engDays.length
        Gap();SheetNote{Txt("每周约 "+durationText(total),bold=true);Hint("同日的行测和申论共用一段备考时间。")}
    }
}
internal fun Desk.enableFullDictionary(){
    work("正在解压离线词库"){
        withContext(Dispatchers.IO){r.lex.installBundled()}
        update{it.copy(packs=(it.packs+PACK).distinct())}
        externalReturn++
        notify("扩展词典已启用，可离线查询 208,048 条词条")
    }
}
@Composable fun StoragePage(){
    val s=ui;val r=s.r;val b=book
    val extended=remember(s.externalReturn,s.working){r.lex.extended}
    val size by produceState(emptyList<Long>(),s.externalReturn,s.working){
        value=withContext(Dispatchers.IO){
            fun File.usage():Long=if(exists())walkTopDown().filter{it.isFile}.sumOf{it.length()}else 0L
            listOf(File(s.app.applicationInfo.sourceDir).length(),s.app.getDatabasePath("notebook.db").parentFile?.usage()?:0L,
                r.files.folder.usage(),r.lex.size,s.app.cacheDir.usage(),File(s.app.noBackupFilesDir,"spoken-packs").usage())
        }
    }
    val choose=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){u->
        if(u!=null)s.work("正在检查词库版本"){
            try{
                withContext(Dispatchers.IO){r.lex.install(u)}
                s.update{it.copy(packs=(it.packs+PACK).distinct())};s.notify("扩展词典已安装");s.externalReturn++
            }catch(e:Exception){s.notify(explain(e,"文件无法安装，请使用随日序提供的扩展词库"))}
        }
    }
    Pad("存储和扩展词库"){
        val names=listOf("应用安装包","记录数据库","加密附件","查询词库","缓存","扩展语音")
        size.forEachIndexed{i,n->Line(names[i],value=sizeText(n))}
        Label("英汉词典")
        Txt(if(extended)"已启用 208,048 条扩展词库"else "已内置 36,000 条常用词库",bold=true)
        Gap(7)
        Hint("扩展版含常用词库，共 208,048 条。解压后约占 16.8 MiB，查词时才打开。词条基于 ECDICT，采用 MIT 许可。")
        if(PACK in b.packs&&!extended)Hint("上次用过扩展词典，可在这台手机上重新启用。",color=pens.rust)
        Gap()
        if(!extended){
            Primary("离线启用扩展词典",icon=R.drawable.ic_database){s.enableFullDictionary()}
            Gap(6);Inline("从已有词库文件导入",icon=R.drawable.ic_file_import){choose.launch(arrayOf("*/*"))}
        }else Primary("移除扩展版",outline=true){
            s.confirm("切回内置词典？","生词本和学习记录将保留。","移除",true){
                s.work("正在移除"){withContext(Dispatchers.IO){r.lex.uninstall()};s.update{it.copy(packs=it.packs-PACK)};s.externalReturn++}
            }
        }
        Gap(16);Rule()
        Line("句库扩展语音","查看可用语音和导入配套文件",R.drawable.ic_headphones){s.open("voiceShelf")}
        Rule();Line("清理临时文件","保留日记、附件、课程和学习进度",R.drawable.ic_eraser){
            s.work("清理缓存"){
                withContext(Dispatchers.IO){
                    r.lex.close()
                    s.app.cacheDir.listFiles()?.filter{it.name.startsWith("reader-")||it.name.startsWith("stage-")}?.forEach{it.deleteRecursively()}
                    if(!r.undoAvailable.value)r.files.clean(b.media().map{it.sha}.toSet(),now()-3600000L)
                }
                s.externalReturn++;s.notify("临时文件已整理")
            }
        }
    }
}
@Composable fun About(){
    val s=ui;val c=LocalContext.current
    var chosen by rememberSaveable{mutableStateOf("")}
    val licenses=remember{c.assets.list("licenses").orEmpty().toList()}
    Pad("关于日序"){
        Text("日序",fontFamily=inkFont,fontSize=40.sp,color=pens.ink)
        Hint("Android · "+BuildConfig.VERSION_NAME+" · 个人使用版")
        Gap();Txt("安排一天的工作，给学习和自己留些时间。",size=17)
        Label("隐私与数据")
        Hint("无需注册。没有广告和统计 SDK。记录保存在本机。卸载应用或清除数据会移除本机记录，请先导出并验证备份。")
        Gap(8);Hint("点开外部链接、选择云端文件或主动使用自己的模型服务时，内容由对应服务处理。在线聊天会发送你输入的消息、宠物名与角色说明，可选带上最近同配置的对话。识图只发送你逐张确认的缩小图片和识别指令。不会读取其他日记、待办或资料。")
        Gap(8);Hint("接入模型后，工作助手会发送你的消息和最近问答。第一次附上材料或待办时，先让你核对范围。同一对话里可继续追问。移除附件会重置后续对话的上下文。题目追问和英语答疑使用各自确认的练习内容。服务商可能按用量收费。")
        Label("学习内容")
        Hint("英语包含基础课、100 组职场对话和 Tatoeba 拓展例句。示范发音由 Kokoro 合成，未提供口语评分。行测、申论为自编练习，包含同题型变式，报考要求以当年公告为准。")
        Line("双语句库来源",icon=R.drawable.ic_link){s.open("clipCredits")}
        Label("素材与许可")
        Hint("日序使用小米 MiSans 字体，正文为 Regular，重点文字为 Demibold。标题使用思源宋体，字标使用霞鹜文楷。")
        Gap(8)
        Hint("暹罗猫插画由图像工具辅助创作，3D 家园为原创程序建模。点开下列条目查看许可和来源。")
        licenses.forEach{name->
            Line(name.removeSuffix(".txt"),icon=R.drawable.ic_file_text){chosen=if(chosen==name)""else name}
            if(chosen==name)SelectionContainer{Txt(remember(name){c.assets.open("licenses/$name").bufferedReader().use{it.readText()}},size=13)}
        }
    }
}


@Composable fun WidgetSettings(){
    val s=ui;val b=book
    val host=remember{android.appwidget.AppWidgetManager.getInstance(s.app)}
    val supported=remember(s.externalReturn){host?.isRequestPinAppWidgetSupported==true}
    Pad("桌面小组件"){
        Gap(12)
        SheetNote{
            Row(verticalAlignment=Alignment.CenterVertically){
                Txt(LocalDate.now().cn()+"  "+LocalDate.now().weekName(),Modifier.weight(1f),18,serif=true)
                if(b.config.cat)Image(painterResource(R.drawable.cat),null,Modifier.width(60.dp).height(33.dp))
                Tool(R.drawable.ic_plus,"新建待办"){s.open("edit",day=dayNow())}
            }
            Rule()
            val list=b.dayTasks(LocalDate.now())
            if(b.config.widgetTitles&&list.isNotEmpty()){
                list.take(3).forEach{t->
                    Row(Modifier.padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
                        Glyph(if(t.done)R.drawable.ic_square_check else R.drawable.ic_square_rounded)
                        Space(7);Txt(if(t.source!=""&&b.config.diaryLock)"来自日记的待办" else t.title,Modifier.weight(1f),15,lines=1)
                        Txt(t.minute.hm(),size=14,color=pens.rust)
                    }
                }
            }else Txt(if(list.isEmpty())"今天还没有安排"else"还有 ${list.count{!it.done}} 件事",Modifier.padding(vertical=12.dp),size=15)
            if(b.config.study(LocalDate.now(),0))Inline("续听 · "+s.course.next(b).title,icon=R.drawable.ic_headphones){
                val l=s.course.next(b);s.open("lesson",l.id);s.audio.play(l,b.progress(l).line,Listen.ALL)
            }
        }
        Gap(19)
        if(supported)Primary("添加到桌面",icon=R.drawable.ic_plus){
            val called=runCatching{host.requestPinAppWidget(DayWidget.component(s.app),null,null)}.getOrDefault(false)
            if(!called)s.notify("请长按桌面空白处，在小组件里找到日序")
        }
        Gap();Hint("也可以长按桌面空白处，在「小组件」或「桌面插件」里找到「日序 · 今天」，长按拖到桌面。")
        Gap(10);Flag("桌面显示待办标题",b.config.widgetTitles,"关闭后只显示数量。日记正文始终不展示。"){x->s.config{it.copy(widgetTitles=x)}}
        Gap(16)
        Hint("点方框勾选，点标题查看详情，点加号新建。英语练习日可以直接续听。向下拉高组件，能看到最多三件事、记餐、日记和专注入口。")
    }
}
