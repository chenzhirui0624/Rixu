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

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.DialogProperties

data class Dest(val name:String,val id:String="",val day:String="",val text:String="",val num:Int=0,
                val task:Task?=null,val key:String=uid())
data class Check(val title:String,val details:String,val ok:String,val hot:Boolean,val yes:()->Unit)
val tabs=listOf("home","plans","assistant","study","journal")
class Desk(val app:Application):AndroidViewModel(app){
    val r=app.repo
    val course get()=requireNotNull(r.course)
    val audio=AudioReader(app,r)
    internal var wire=modelWire
    internal val board by lazy{Workbench(this)}
    val pages=mutableStateListOf(Dest("home"))
    val page get()=pages.last()
    var day by mutableStateOf(dayNow())
    var userChangedDay=false
    var unlock by mutableStateOf(false)
    var active by mutableStateOf(false)
    var requestAuth:((()->Unit)->Unit)?=null
    var notifications:(()->Unit)?=null
    var afterAuth:(()->Unit)?=null
    val snacks=SnackbarHostState()
    var check by mutableStateOf<Check?>(null)
    var working by mutableStateOf("")
    var pending by mutableStateOf<Dest?>(null)
    internal var capture by mutableStateOf<WorkCapture?>(null)
    internal var incoming by mutableStateOf<IncomingWork?>(null)
    var externalReturn by mutableIntStateOf(0)
    internal var intake by mutableStateOf<SheetIntake?>(null)
    var homeJump by mutableIntStateOf(0)
    var planDate by mutableStateOf(dayNow())
    var planMode by mutableIntStateOf(0)
    var planProject by mutableStateOf("")
    var planLevel by mutableIntStateOf(-1)
    var authBusy=false
    var draftTask:Task?=null
    val memory=mutableStateMapOf<String,String>()
    private var notifyJob:Job?=null
    fun update(change:(Book)->Book)=r.change(change)
    fun config(change:(Preferences)->Preferences)=update{it.copy(config=change(it.config))}
    fun open(name:String,id:String="",day:String="",text:String="",num:Int=0,task:Task?=null){
        val d=Dest(name,id,day,text,num,task)
        if(d.copy(key=page.key)==page)return
        val before=page.name
        if(before=="home"||snacks.currentSnackbarData?.visuals?.actionLabel==null)notifyJob?.cancel()
        if(!(before=="home"&&name=="lesson"))audio.stop()
        pages.add(d)
    }
    fun swap(name:String,id:String="",day:String="",text:String="",num:Int=0,task:Task?=null){
        audio.stop();pages[pages.lastIndex]=Dest(name,id,day,text,num,task)
    }
    fun tab(name:String){
        audio.stop();check=null;clearSheet();capture=null
        if(name=="home"){day=dayNow();userChangedDay=false;homeJump++}
        pages.clear();pages.add(Dest(name))
    }
    fun back(){
        if(working!="")return
        check=null;audio.stop();if(page.name=="sheetPreview")clearSheet()
        if(page.name=="captureText")capture=null
        if(pages.size>1)pages.removeAt(pages.lastIndex)
        else if(page.name!="home")tab("home")
    }
    fun afterRestore(){incoming=null;board.clear();r.releaseStudy();unlock=false;tab("home");planProject="";planLevel=-1;planDate=dayNow();memory.clear();externalReturn++}
    fun notify(text:String,undoLabel:String="撤销",action:(()->Unit)?=null){
        notifyJob?.cancel()
        notifyJob=viewModelScope.launch{
            if(snacks.showSnackbar(text,if(action==null)null else undoLabel,duration=SnackbarDuration.Short)==SnackbarResult.ActionPerformed)action?.invoke()
        }
    }
    fun confirm(title:String,details:String="",ok:String="确定",hot:Boolean=false,yes:()->Unit){
        check=Check(title,details,ok,hot,yes)
    }
    fun verify(always:Boolean=false,then:()->Unit){
        if(!always&&(r.books.value?.config?.diaryLock!=true||unlock))then()
        else if(!authBusy)requestAuth?.invoke(then)
    }
    fun secureIfLocked(then:()->Unit){if(r.books.value?.config?.diaryLock==true)verify(true,then)else then()}
    fun work(label:String,task:suspend ()->Unit){
        if(working!="")return
        working=label
        viewModelScope.launch{
            try{task()}catch(t:CancellationException){throw t}
            catch(t:Throwable){notify(explain(t))}
            finally{working=""}
        }
    }
    fun status(label:String){viewModelScope.launch{if(working!="")working=label}}
    fun link(url:String){
        val u=Uri.parse(url.trim())
        if(u.scheme !in listOf("http","https")||u.host.isNullOrBlank()){notify("请填写 http 或 https 网页链接");return}
        runCatching{app.startActivity(Intent(Intent.ACTION_VIEW,u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}
            .onFailure{notify("手机上没有可打开此网页的浏览器")}
    }
    fun ring(intent:Intent?){
        if(isWorkShare(intent)){
            incoming=app.readShareIntent(requireNotNull(intent))
            return
        }
        if(intent?.component==null)return
        val id=intent.getStringExtra("id")?.take(128).orEmpty()
        val next=when(intent.getStringExtra("type")){
            "assistant"->Dest("assistant");"flow"->if(id.matches(Regex("[A-Za-z0-9-]{1,96}")))Dest("flowUse",id)else null
            "spoken"->Dest("spoken",day=dayNow())
            "today"->Dest("home");"add"->Dest("edit",day=dayNow());"world"->Dest("world");"continueLesson"->Dest("continueLesson")
            "task"->Dest("task",id);"english"->Dest("english");"exam"->Dest("exam");"resource"->Dest("resource",id,text="review")
            "meal"->Dest("meal",day=dayNow(),num=nowMeal());"focus"->Dest("focus");"diary"->Dest("entry",day=dayNow());else->null
        }
        if(next!=null)pending=next
    }
    override fun onCleared(){clearSheet();board.clear();super.onCleared();audio.shutdown();r.scope.launch{r.lex.close()}}
}
class MainActivity:ComponentActivity(){
    val desk by viewModels<Desk>()
    private val gate=registerForActivityResult(ActivityResultContracts.StartActivityForResult()){out->
        desk.authBusy=false
        val action=desk.afterAuth;desk.afterAuth=null
        if(out.resultCode==RESULT_OK){desk.unlock=true;action?.invoke()}
        else desk.notify("未通过验证，日记仍保持上锁")
    }
    private val notifyPermission=registerForActivityResult(ActivityResultContracts.RequestPermission()){ok->
        if(ok){desk.r.scope.launch{Reminders.schedule(applicationContext,desk.r.snapshot())};desk.notify("系统提醒已开启")}
        else desk.notify("通知未开启，你仍能在首页看到安排")
        desk.externalReturn++
    }
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        desk.requestAuth={then->
            val km=getSystemService(KeyguardManager::class.java)
            val auth=if(km.isDeviceSecure)km.createConfirmDeviceCredentialIntent("日序","请验证手机锁屏密码")else null
            if(auth==null){
                desk.confirm("需要设置手机屏幕锁","请在系统中添加图案、PIN 码或密码，然后返回日序。","打开设置"){
                    runCatching{startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))}
                }
            }else{
                desk.authBusy=true;desk.afterAuth=then
                runCatching{gate.launch(auth)}.onFailure{desk.authBusy=false;desk.afterAuth=null;desk.notify("无法启动系统验证，请检查屏幕锁设置")}
            }
        }
        desk.notifications={
            when {
                notifyOn()->desk.notify("通知已开启")
                Build.VERSION.SDK_INT>=33 && !desk.r.local.getBoolean("asked",false)->{
                    desk.r.local.edit().putBoolean("asked",true).apply()
                    notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                else->runCatching{startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))}
                    .onFailure{desk.notify("请在系统设置中打开日序的通知")}
            }
        }
        if(savedInstanceState==null)desk.ring(intent)
        setContent {Root(this,desk)}
    }
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);desk.ring(intent)}
    override fun onResume(){
        super.onResume()
        desk.active=true;desk.externalReturn++
        if(!desk.userChangedDay)desk.day=dayNow()
        desk.r.scope.launch{runCatching{Reminders.schedule(applicationContext,desk.r.snapshot())}}
    }
    override fun onPause(){desk.audio.stop();desk.active=false;super.onPause()}
    override fun onStop(){
        if(!isChangingConfigurations)desk.unlock=false
        super.onStop()
    }
    override fun onDestroy(){desk.requestAuth=null;desk.notifications=null;super.onDestroy()}
}
@Composable fun Root(a:MainActivity,s:Desk){
    val value by s.r.books.collectAsStateWithLifecycle()
    val failure by s.r.failure.collectAsStateWithLifecycle()
    val b=value
    val dark=when(b?.config?.display){1->false;2->true;else->isSystemInDarkTheme()}
    val p=if(dark)nightPens else dayPens
    val page=s.page
    val secure=s.incoming!=null||b?.config?.diaryLock==true||page.name in listOf("assistant","assistantTools","workTools","workStudio")&&(s.board.agent.chat.dirty||s.board.agent.query.isNotBlank()||s.board.agent.material!=""||s.board.agent.carry!=""||s.board.agent.history.isNotEmpty()||s.board.files.isNotEmpty()||s.board.prompt.isNotBlank()||s.board.cards.isNotEmpty()||s.board.carry!=null)||page.name=="workReport"||page.name in listOf("captureText","mission","missionEdit","assistantRecipes","models","provider","binding","coach","visionApi","chatApi","officeApi","workReview","workRun","workRead","workExport","workOutput","workFiles","workTasks","workFolder","workPatch","backup","backupKey","chat","restore","auto")
    DisposableEffect(secure,dark){
        if(secure)a.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else a.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val style=if(dark)SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT,p.paper.toArgb())
        a.enableEdgeToEdge(statusBarStyle=style,navigationBarStyle=style)
        onDispose{}
    }
    PaperTheme(dark,b?.config?.systemFont==true){
        Box(Modifier.fillMaxSize().background(p.paper).safeDrawingPadding().imePadding(),contentAlignment=Alignment.TopCenter){
            if(b==null){
                Column(Modifier.align(Alignment.Center).padding(28.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Text("日序",fontFamily=inkFont,fontSize=40.sp,color=p.ink)
                    if(failure!=""){Gap(12);Hint(failure);Gap(18);Primary("重新打开"){a.finish()}}
                }
            }else CompositionLocalProvider(appLocal provides s,dataLocal provides b,LocalLayoutDirection provides LayoutDirection.Ltr){
                val holder=rememberSaveableStateHolder()
                val lock=b.config.diaryLock&&!s.unlock&&page.name in setOf("entry","journal","trash","photo","diaryImport")
                LaunchedEffect(s.pending){
                    val d=s.pending
                    if(d!=null){
                        s.pending=null
                        when(d.name){
                            "home"->s.tab("home")
                            "assistant"->if(s.page.name!="assistant")s.open("assistant")
                            "flowUse"->s.open("flowUse",d.id)
                            "continueLesson"->{
                                val next=s.course.next(b)
                                s.open("lesson",next.id)
                                s.audio.play(next,b.progress(next).line,Listen.ALL)
                            }
                            else->s.pages.add(d)
                        }
                    }
                }
                LaunchedEffect(Unit){
                    s.r.error.collect{if(it!=""){s.notify(it);s.r.error.value=""}}
                }
                LaunchedEffect(s.active){
                    if(s.active)while(true){
                        if(!s.userChangedDay)s.day=dayNow()
                        delay(60000-now()%60000+50)
                    }
                }
                BackHandler(s.pages.size>1||page.name!="home"){s.back()}
                Column(Modifier.fillMaxHeight().widthIn(max=if(page.name=="world")1600.dp else 680.dp).fillMaxWidth()){
                    Box(Modifier.weight(1f).then(if(page.name in tabs)Modifier.clipToBounds()else Modifier)){
                        holder.SaveableStateProvider(page.key){
                            DisposableEffect(page.key){
                                onDispose{if(s.pages.none{it.key==page.key})holder.removeState(page.key)}
                            }
                            if(lock)Gate()else PageHost(page)
                        }
                    }
                    // Give the undo action its own row. On short phones an overlay can
                    // otherwise sit directly over the last visible checklist action.
                    if(page.name=="home")SnackbarHost(s.snacks){
                        Snackbar(it,containerColor=p.ink,contentColor=p.paper,actionColor=if(p.dim)dayPens.olive else nightPens.olive)
                    }
                    if(s.pages.size==1&&page.name in tabs&&(page.name!="assistant"||WindowInsets.ime.getBottom(LocalDensity.current)==0))Nav(page.name)
                }
                // A bottom snackbar must never cover the chat editor or its Send button.
                if(page.name!="home")SnackbarHost(s.snacks,if(page.name=="assistant")Modifier.align(Alignment.TopCenter).padding(top=57.dp)
                    else Modifier.align(Alignment.BottomCenter).padding(bottom=if(page.name in tabs)74.dp else if(page.name in setOf("meal","task","edit","move","entry","chat","chatApi","officeApi","workReview","workOutput","workExport","workPatch","workTasks","workFiles","visionApi","mission","flowAdd","flowEdit","flowSave","flowUse","ladder","clip","resource","mistake","essay","goalEdit","word","note","wordEdit","spoken"))86.dp else 8.dp)){
                    Snackbar(it,containerColor=p.ink,contentColor=p.paper,actionColor=if(p.dim)dayPens.olive else nightPens.olive)
                }
                s.incoming?.let{ShareReview(s,it)}
                s.check?.let{q->Question(q.title,q.details,q.ok,negative=q.hot,close={s.check=null}){s.check=null;q.yes()}}
                if(s.working!="")Dialog(onDismissRequest={},properties=DialogProperties(dismissOnBackPress=false,dismissOnClickOutside=false)){
                    Row(Modifier.background(p.paper,corner).padding(20.dp),verticalAlignment=Alignment.CenterVertically){
                        CircularProgressIndicator(Modifier.size(23.dp),strokeWidth=2.dp);Space(15);Txt(s.working)
                    }
                }
            }
        }
    }
}
@Composable private fun Gate(){
    val s=ui
    Column(Modifier.fillMaxSize().padding(32.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
        Glyph(R.drawable.ic_lock,37);Gap(17)
        Txt("日记已上锁",size=23,serif=true);Gap(9);Hint("使用此手机的屏幕锁验证后再查看")
        Gap(30);Primary("验证并打开"){s.verify{}}
        Inline("返回"){s.back()}
    }
}
@Composable fun Nav(current:String){
    val s=ui
    Rule()
    Row(Modifier.fillMaxWidth().background(pens.paper).heightIn(min=69.dp),verticalAlignment=Alignment.CenterVertically){
        val icons=listOf(R.drawable.ic_sunrise,R.drawable.ic_calendar_week,0,R.drawable.ic_book,R.drawable.ic_notebook)
        val labels=listOf("今天","计划","AI","学习","日记")
        tabs.forEachIndexed{i,name->
            if(name=="assistant"){
                val active=name==current
                val fill=if(active)pens.rust else pens.olive
                Box(Modifier.weight(1f).heightIn(min=68.dp).clearAndSetSemantics{
                    contentDescription="AI 工作助手";selected=active;role=Role.Tab;onClick{s.tab(name);true}
                }.clickable(role=Role.Tab){s.tab(name)},contentAlignment=Alignment.Center){
                    Box(Modifier.size(48.dp).background(fill,CircleShape).padding(3.dp)
                        .border(0.8.dp,pens.paper.copy(alpha=.45f),CircleShape),contentAlignment=Alignment.Center){
                        Text("AI",fontFamily=readingFont,fontWeight=FontWeight.SemiBold,color=pens.paper,letterSpacing=.3.sp,
                            fontSize=(20f / LocalDensity.current.fontScale.coerceIn(1f,3f)).sp)
                    }
                }
                return@forEachIndexed
            }
            val col=if(current==name)pens.rust else pens.ink
            Column(Modifier.weight(1f).heightIn(min=68.dp).semantics{selected=current==name}
                .clickable(role=Role.Tab){s.tab(name)}.padding(vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally,
                verticalArrangement=Arrangement.Center){
                Glyph(icons[i],26,col);Gap(1);Txt(labels[i],size=14,color=col,bold=current==name)
            }
        }
    }
}


fun Desk.saveAndBack(notice:String="",mutate:(Book)->Book){
    work("正在保存"){
        r.commit(mutate)
        working="";back()
        if(notice!="")notify(notice)
    }
}
fun Desk.pickTask(t:Task){
    if('@' in t.id&&r.books.value?.tasks?.byId(t.id)==null){
        val parent=r.books.value?.tasks?.byId(t.id.substringBeforeLast("@"))
        if(parent!=null){
            confirm("调整重复待办","可以单独打开今天这一项，或修改本次及以后的安排。","本次及以后"){
                open("edit",t.id,num=1,task=t.copy(repeat=parent.repeat,until=parent.until))
            }
            return
        }
    }
    open("edit",t.id,task=t)
}

