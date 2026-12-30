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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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

import android.app.ActivityManager
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

internal class Outing(val s:Desk,val pad:Controls){
    var menu by mutableStateOf("")
    var pending by mutableStateOf<Pair<Int,Site>?>(null)
    var current by pad::board
    var sounds:IsleSounds?=null
    fun effect(c:Cue){sounds?.play(c)}
    var runKey=""
    var taking by mutableStateOf(false)
    var cardId by mutableStateOf("")
    var date by mutableStateOf(java.time.LocalDate.now())
    var viewed by mutableIntStateOf(pad.pet.scene)
    var departing by mutableIntStateOf(-1)
    var focusMission by mutableStateOf("")
    var pausedAt=0L
    val trail=mutableStateListOf<String>()
    var lastSite:Site? by mutableStateOf(null)
    var tip by mutableStateOf("")
    var fx by mutableIntStateOf(0)
    var hint by mutableStateOf(!s.r.local.getBoolean("walked",false))
    var game by mutableStateOf("")
    var round by mutableIntStateOf(0)
    var score by mutableIntStateOf(0)
    var end by mutableLongStateOf(0L)
    var sensor by mutableIntStateOf(0)
    fun pet(change:(Pet)->Pet){
        s.update{b->b.copy(pet=change(b.pet.refreshed().onDate()))}
    }
    fun save(pose:Pose){
        s.update{b->if(b.pet.scene!=pose.area)b else b.copy(pet=b.pet.copy(x=pose.x,z=pose.z,yaw=pose.yaw))}
    }
    fun say(message:String,action:String="",sound:Cue?=null){
        fx++;tip=message
        val cue=sound?:when(action){"love"->Cue.PURR;"jump","food"->Cue.POP;"pose"->Cue.LATCH;else->null}
        if(cue!=null)effect(cue)
        if(action!="")pad.push(action)
    }
    fun show(name:String){
        if(name.startsWith("local")&&menu!=name)tip=""
        pad.joystick(0f,0f);pad.push("halt")
        if(name=="map")viewed=pad.pet.scene
        if(menu!=""&&menu!=name&&menu!="fish"&&menu!="starPlay"&&menu!="round"){
            if(name in trail){while(trail.isNotEmpty()&&trail.removeAt(trail.lastIndex)!=name)Unit}
            else{if(trail.size==12)trail.removeAt(0);trail.add(menu)}
        }
        menu=name
    }
    fun dismiss(){menu="";trail.clear();current=null}
    fun previous(){if(trail.isEmpty())dismiss()else menu=trail.removeAt(trail.lastIndex)}
    fun changeArea(scene:Int){
        pending=null
        if(scene==pad.pet.scene){dismiss();return}
        endGame();pad.joystick(0f,0f);pad.push("halt")
        pad.forecast?.invoke(scene)
        departing=scene;pad.near=null
        val newPlace=scene !in pad.pet.visited
        pet{it.visit(scene)}
        pad.active();dismiss()
        if(newPlace)say("第一次到这里，拾到了 3 枚铜币")
    }
    fun interact(site:Site?){
        if(game!="")return
        sensor++
        if(site==null){
            pet{it.cuddle()};say("呼噜，摸摸下巴也可以。","love")
            return
        }
        pad.push("halt")
        lastSite=site
        if(site.target>=0){changeArea(site.target);return}
        if(site.key in collectables){
            val left=pad.pet.waitCollect(site.key)
            if(left>0)say("再过 $left 秒来看看")else{
                pet{it.gather(site.key)}
                say("找到"+collectables[site.key]+(if(pad.pet.skill("采集篮")==3)" ×2" else "")+"，还有一枚铜币","jump",Cue.LEAVES)
            }
            return
        }
        if(site.key.startsWith("stamp")){
            val area=site.key.drop(5).toInt()
            if(area in pad.pet.town.stamps)show("atlas")else{
                pet{it.takeStamp(area)};say(places[area].name+"的风景章到手了  ·  铜币 +3","jump",Cue.LATCH)
            };return
        }
        if(site.key.startsWith("local")){
            val i=site.key.last().digitToInt()
            pet{it.greet(i)};show(site.key);return
        }
        when(site.key){
            "bed","fire","bench"->{
                val stamp=now()
                pet{if(stamp-it.lastRest<60000L)it.copy(energy=100)else it.copy(energy=100,lastRest=stamp).reward("休息")}
                pad.push("nap",15f);say("打个盹，精力恢复了")
            }
            "seaFish","iceFish"->show("fish")
            "forge"->show("tools")
            "market"->show("orders")
            "boutique","seedBag","inn"->show("shop")
            "kitchen"->show("recipes")
            "signin"->show("map")
            "seeds","magicShop"->show("shop")
            "meal"->show("food")
            else->show(site.key)
        }
    }
    fun endGame(){
        pad.lure=null;pad.play="";game="";pad.floatUp=false
    }
}
@Composable internal fun HudSurface(mod:Modifier=Modifier,shape:androidx.compose.ui.graphics.Shape=RoundedCornerShape(22.dp),
                                    click:(()->Unit)?=null,content:@Composable RowScope.()->Unit){
    val p=pens
    Row(mod.shadow(3.dp,shape,ambientColor=Color(0x403B251B),spotColor=Color(0x503B251B))
        .background(p.paper.copy(.96f),shape).clip(shape)
        .then(if(click==null)Modifier else Modifier.clickable(role=Role.Button,onClick=click)),verticalAlignment=Alignment.CenterVertically,content=content)
}
@Composable internal fun Orb(icon:Int,title:String,color:Color=pens.ink,click:()->Unit){
    HudSurface(shape=CircleShape,click=click){Box(Modifier.size(43.dp),Alignment.Center){Glyph(icon,21,color,title)}}
}
/** Keep the walking pad and the orbit gesture in the same Compose hit-test
 * tree. Sending a native multi-touch stream to the underlying SurfaceView
 * also forwards the stick finger and turns a walk plus pan into a pinch. */
@Composable private fun LookPad(pad:Controls,mod:Modifier){
    Box(mod.pointerInput(pad){
        awaitEachGesture{
            val down=awaitFirstDown(requireUnconsumed=false)
            if(pad.paused||down.isConsumed)return@awaitEachGesture
            var primary=down.id
            var prev=down.position
            val origin=prev
            val width=size.width.coerceAtLeast(1).toFloat()
            val height=size.height.coerceAtLeast(1).toFloat()
            val slop=kotlin.math.min(viewConfiguration.touchSlop,width*.022f)
            val limit=slop*slop
            var tapping=true
            var oldSpan=0f
            var second:androidx.compose.ui.input.pointer.PointerId?=null
            down.consume()
            while(true){
                val event=awaitPointerEvent()
                if(pad.paused)break
                val changes=event.changes
                var active=changes.firstOrNull{it.id==primary&&it.pressed}
                if(active==null){
                    val replacement=changes.firstOrNull{it.pressed}
                    if(replacement==null){
                        val up=changes.firstOrNull{it.id==primary}
                        if(tapping&&up!=null&&!up.isConsumed&&pad.stick==0L&&
                            (up.position-origin).getDistanceSquared()<=limit){
                            pad.push("click",up.position.x/width,up.position.y/height)
                            up.consume()
                        }
                        break
                    }
                    active=replacement;primary=active.id;prev=active.position
                    tapping=false;oldSpan=0f;second=null
                }
                val other=changes.firstOrNull{it.id!=primary&&it.pressed}
                val point=active.position
                if(other!=null){
                    val span=(point-other.position).getDistance()
                    if(second==other.id&&span>2f&&oldSpan>2f)pad.push("zoom",oldSpan/span)
                    oldSpan=span;second=other.id;tapping=false
                    other.consume()
                }else if(second!=null){
                    second=null;oldSpan=0f;tapping=false
                }else{
                    if(tapping&&(point-origin).getDistanceSquared()>limit)tapping=false
                    val delta=point-prev
                    if(!tapping&&delta!=Offset.Zero)pad.push("look",delta.x/width,delta.y/height)
                }
                active.consume();prev=point
            }
        }
    })
}

@Composable internal fun MoveStick(pad:Controls,mod:Modifier,enabled:Boolean){
    var dragging by remember(pad){mutableStateOf(false)}
    var delta by remember(pad){mutableStateOf(Offset.Zero)}
    DisposableEffect(pad){onDispose{pad.thumb.stop();pad.thumb.target=null}}
    val ivory=Color(0xfffcf4df)
    val umber=Color(0xff49362c)
    Box(mod.size(112.dp).semantics{contentDescription="拖动摇杆走路"}
        .pointerInput(pad,enabled){
            awaitEachGesture{
                val down=awaitFirstDown(requireUnconsumed=false)
                if(!enabled||pad.paused)return@awaitEachGesture
                down.consume()
                val direct=pad.drawStickInScene()
                val mid=Offset(size.width*.5f,size.height*.5f)
                fun move(mouse:Offset){
                    var d=mouse-mid
                    val rad=size.width*.34f
                    if(d.getDistance()>rad)d*=rad/d.getDistance()
                    if(direct){
                        if(!dragging&&d.getDistanceSquared()>2f){dragging=true;pad.active()}
                        if(dragging)pad.thumb.move(d.x,d.y)
                    }else delta=d
                    if(d.getDistance()<rad*.09f)pad.joystick(0f,0f)else pad.joystick(d.x/rad,d.y/rad)
                }
                try{
                    move(down.position)
                    while(true){
                        val finger=awaitPointerEvent().changes.firstOrNull{it.id==down.id}?:break
                        if(!finger.pressed||pad.paused)break
                        finger.consume();move(finger.position)
                    }
                }finally{
                    pad.thumb.stop();dragging=false;delta=Offset.Zero;pad.joystick(0f,0f)
                }
            }
        },contentAlignment=Alignment.Center){
        // The idle control stays at display resolution. Only visibility changes
        // on the main thread during a direct drag, without rebuilding the HUD.
        Box(Modifier.fillMaxSize().onGloballyPositioned{
            val o=it.positionInRoot()
            pad.thumb.target=ThumbControl.Bounds(o.x,o.y,it.size.width,it.size.height)
        }.drawWithContent{if(!dragging)drawContent()},contentAlignment=Alignment.Center){
            Canvas(Modifier.fillMaxSize()){
                val r=size.minDimension*.465f
                drawCircle(umber.copy(.25f),r)
                drawCircle(ivory.copy(.77f),r,style=androidx.compose.ui.graphics.drawscope.Stroke(1.3.dp.toPx()))
                for(i in 0..3){
                    val a=i*1.5707963f
                    drawCircle(ivory.copy(.75f),2.dp.toPx(),center+Offset(kotlin.math.sin(a),kotlin.math.cos(a))*(r*.81f))
                }
                drawCircle(umber.copy(.29f),r*.449f,center+delta+Offset(0f,3.dp.toPx()))
                drawCircle(ivory.copy(.91f),r*.44f,center+delta)
            }
            Box(Modifier.offset{IntOffset(delta.x.toInt(),delta.y.toInt())}){Glyph(R.drawable.ic_paw,21,umber.copy(.69f))}
        }
    }
}
@Composable fun World(){
    // A bottom sheet has its own window. A scene commit may reach the GL
    // thread while the parent screen still provides the previous Book. Keep
    // the whole game (including the HUD and the pending auto-route) subscribed
    // to the same committed stream as Controls for its composition lifetime.
    val current by ui.r.books.collectAsState()
    CompositionLocalProvider(dataLocal provides (current?:book)){WorldContent()}
}
@Composable private fun WorldContent(){
    val s=ui;val b=book;val p=b.pet;val mode=b.config.energyMode
    val pad=remember(s.r){Controls(p,s.r.books)}
    val g=remember{Outing(s,pad)}
    val v=LocalView.current
    var instance by remember{mutableIntStateOf(0)}
    val supported=remember{s.app.getSystemService(ActivityManager::class.java).deviceConfigurationInfo.reqGlEsVersion>=0x30000}
    var surface by remember{mutableStateOf<GardenSurface?>(null)}
    val interact=pad.near
    val inTalk=g.menu.startsWith("local")
    val hud=!inTalk&&g.menu!="lens"&&g.menu!="fish"&&g.menu!="starPlay"&&g.menu!="round"
    val mission=remember(p,g.date){p.following(g.date)}
    val target=remember(p,mission){mission?.line?.next(p)?.spot?.let{p.spot(it)}}
    val playing=g.game!=""
    val visible=s.active
    val ready=pad.ready==p.scene&&(g.departing<0||g.departing==p.scene)
    var delayHint by remember{mutableStateOf(false)}
    LaunchedEffect(g.departing,p.scene){
        if(g.departing<0)return@LaunchedEffect
        if(g.departing!=p.scene)delay(1600) // Return control if a storage write failed.
        g.departing=-1
    }
    LaunchedEffect(ready){
        delayHint=false
        if(!ready&&pad.entered){delay(170);delayHint=true}
    }
    LaunchedEffect(g.menu,g.viewed,surface,visible){
        val view=surface?:return@LaunchedEffect
        val targetArea=g.viewed
        if(visible&&g.menu=="map"&&targetArea!=pad.pet.scene)view.prepareTrip(targetArea)
        else view.preview=-1
    }
    val shown=inTalk||g.menu==""||g.menu=="fish"||g.menu=="lens"
    val location=places.getOrElse(p.scene){places[0]}
    SideEffect{
        if(g.menu=="lens"&&!pad.photograph){
            pad.photoScene=-1;pad.inFrame=-1;pad.lensLight=b.config.lightMode
        }
        pad.photograph=g.menu=="lens"
        pad.pointer=if(!pad.photograph&&b.config.showQuest&&target?.first==p.scene)target.second.key else ""
        pad.lightMode=b.config.lightMode;pad.reduced=b.config.reducedFX
        pad.mode=mode;pad.conversation=if(inTalk)g.menu.last().digitToInt()else -1
        pad.paused=inTalk||!shown||!visible||!ready
        pad.forecast={surface?.landscapes?.predict(it)}
        pad.touch=g::interact;pad.persist=g::save
        pad.stepped={g.catchLure(it)}
        surface?.runGame(visible,visible&&shown)
    }
    DisposableEffect(visible,b.config.gameSounds){
        if(visible&&b.config.gameSounds)g.sounds=runCatching{IsleSounds(s.app)}.getOrNull()
        onDispose{g.sounds?.close();g.sounds=null}
    }
    DisposableEffect(Unit){
        s.audio.stop()
        s.r.closeDictionaryIfOpen()
        g.pet{it.entryTown()}
        onDispose{
            surface?.runGame(false,false)
            pad.touch=null;pad.persist=null;pad.stepped=null;pad.forecast=null
        }
    }
    LaunchedEffect(ready,p.scene,g.pending,visible,g.menu){
        val route=g.pending
        if(visible&&ready&&route!=null&&route.first==p.scene&&g.menu==""){
            g.pending=null
            pad.push("walk",route.second.x,route.second.z)
        }
    }
    LaunchedEffect(visible){
        if(!visible){pad.joystick(0f,0f);return@LaunchedEffect}
        while(true){
            val today=java.time.LocalDate.now()
            if(today!=g.date){g.date=today;g.pet{it.onDate(today)}}
            delay(25_000)
        }
    }
    LaunchedEffect(pad.bubble){if(pad.bubble!=""){g.say(pad.bubble);pad.bubble=""}}
    LaunchedEffect(g.sensor){
        if(g.sensor>0&&b.config.haptic)v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
    LaunchedEffect(g.fx){if(g.tip!=""){delay(2800);g.tip=""}}
    LaunchedEffect(ready,g.hint){if(ready&&g.hint){delay(7500);g.hint=false;s.r.local.edit().putBoolean("walked",true).apply()}}
    fun leave(){
        g.save(pad.pose);s.back()
    }
    BackHandler{if(g.menu!="")g.previous()else if(playing)g.endGame()else leave()}
    if(!supported||pad.issue!=""){
        Pad("猫咪家园"){
            Glyph(R.drawable.ic_paw,37);Gap(16)
            Txt(if(!supported)"此设备不支持 OpenGL ES 3.0" else pad.issue)
            Gap(20)
            if(supported)Primary("省电模式重试"){
                s.config{it.copy(energyMode=1)};instance++;pad.issue="";pad.ready=-1;pad.entered=false
            }
            Inline("和猫咪聊聊"){s.open("chat")}
        }
        return
    }
    Box(Modifier.fillMaxSize().background(pens.wash)){
        key(instance){
            AndroidView(factory={c->GardenSurface(c,pad).also{surface=it;it.runGame(visible,visible&&shown)}},
                modifier=Modifier.fillMaxSize().onGloballyPositioned{
                    val o=it.positionInRoot()
                    pad.thumb.window=ThumbControl.Bounds(o.x,o.y,it.size.width,it.size.height)
                },onRelease={it.runGame(false,false);if(surface===it)surface=null})
        }
        LookPad(pad,Modifier.matchParentSize())
        if(!pad.entered)Box(Modifier.fillMaxSize().background(pens.paper),Alignment.Center){
            Column(horizontalAlignment=Alignment.CenterHorizontally){
                Image(painterResource(R.drawable.cat),null,Modifier.width(148.dp))
                Gap(18);Txt("走进"+location.name,size=20,serif=true)
                Gap(15);LinearProgressIndicator(Modifier.width(94.dp).height(3.dp))
            }
        }
        if(hud){
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal=13.dp,vertical=14.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Orb(R.drawable.ic_arrow_left,"退出 3D 家园"){leave()}
                HudSurface(Modifier.widthIn(max=181.dp),click={g.show("map")}){
                    Row(Modifier.padding(horizontal=13.dp).heightIn(min=43.dp),verticalAlignment=Alignment.CenterVertically){
                        Glyph(R.drawable.ic_map,18);Space(6)
                        Txt(location.name,Modifier.weight(1f,false),16,serif=true,lines=1);Space(5);Glyph(R.drawable.ic_chevron_down,14)
                    }
                }
                Spacer(Modifier.weight(1f))
                Orb(R.drawable.ic_backpack,"背包"){g.show("bag")}
                Orb(R.drawable.ic_settings,"宠物设置"){s.open("petPrefs")}
            }
            if(ready&&(g.tip!=""||g.hint)&&!playing&&g.menu==""){
                Box(Modifier.align(Alignment.TopCenter).padding(top=if(LocalConfiguration.current.screenHeightDp<484)66.dp else 134.dp,start=if(LocalConfiguration.current.screenHeightDp<484)76.dp else 18.dp,end=18.dp).clip(RoundedCornerShape(16.dp))
                    .background(Color(0xBE392D25)).clickable{g.hint=false;g.tip=""}.padding(14.dp,8.dp)){
                    Txt(g.tip.ifBlank{"左手拖摇杆，右手滑动画面转向。也能点地面走路，双指缩放。"},size=14,color=Color(0xfffff7e5),align=TextAlign.Center)
                }
            }
            if(pad.entered&&!playing&&g.menu==""){
                QuestStrip(g,p,mission,Modifier.align(Alignment.TopStart).padding(start=14.dp,top=69.dp))
            }
            if(pad.entered){
                MoveStick(pad,Modifier.align(Alignment.BottomStart).padding(start=15.dp,bottom=if(playing)26.dp else 78.dp),
                    enabled=visible&&shown&&ready)
                Column(Modifier.align(Alignment.BottomEnd).padding(end=17.dp,bottom=if(playing)26.dp else 86.dp),
                    horizontalAlignment=Alignment.End,verticalArrangement=Arrangement.spacedBy(12.dp)){
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        if(!playing)Orb(R.drawable.ic_camera,"家园相机"){g.camera()}
                        Orb(R.drawable.ic_compass,"回正视角"){pad.push("reset")}
                    }
                    val act=interact
                    if(!playing)HudSurface(Modifier.widthIn(max=207.dp),click={if(act==null)g.interact(null)else g.interact(act)}){
                        Row(Modifier.padding(horizontal=15.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically){
                            Glyph(if(act==null)R.drawable.ic_heart else if(act.target>=0)R.drawable.ic_direction_sign else R.drawable.ic_paw,21,pens.rust)
                            Space(7);Txt(act?.label?:"摸一摸",size=15,bold=true,lines=2)
                        }
                    }
                }
                if(!playing)HudSurface(Modifier.align(Alignment.BottomCenter).padding(bottom=14.dp,start=16.dp,end=16.dp),
                    shape=RoundedCornerShape(25.dp)){
                    Row(Modifier.widthIn(max=460.dp).padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically){
                        val buttons=listOf("陪伴" to R.drawable.ic_cat,"聊天" to R.drawable.ic_message_circle,"去玩" to R.drawable.ic_direction_sign,"小屋" to R.drawable.ic_building_cottage)
                        buttons.forEachIndexed{i,pair->
                            Row(Modifier.weight(1f).heightIn(min=48.dp).clickable{
                                when(i){0->g.show("pet");1->s.open("chat");2->g.show("play");else->g.show("homestead")}
                            },horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
                                Glyph(pair.second,19);Space(5);Txt(pair.first,size=14,bold=true)
                            }
                        }
                    }
                }
            }
        }
        if(!ready&&pad.entered){
            Box(Modifier.fillMaxSize().pointerInput(Unit){
                awaitPointerEventScope{while(true)awaitPointerEvent().changes.forEach{it.consume()}}
            },Alignment.Center){
                if(delayHint)HudSurface{
                    Row(Modifier.padding(horizontal=15.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
                        CircularProgressIndicator(Modifier.size(15.dp),strokeWidth=2.dp,color=pens.rust)
                        Space(9);Txt("走进"+places.getOrElse(g.departing){location}.name,size=15)
                    }
                }
            }
        }
        if(g.menu=="lens")Lens(g,surface)else if(inTalk)Conversation(g,g.menu.last().digitToInt())else GameOverlay(g)
    }
}

