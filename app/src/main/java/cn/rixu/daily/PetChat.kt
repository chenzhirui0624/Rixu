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


import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.text.selection.SelectionContainer
import kotlin.math.*
import kotlin.random.Random

@Composable fun KittenPose(pose:Int,mod:Modifier){
    val context=LocalContext.current
    val sheet by produceState<Bitmap?>(null){
        value=withContext(Dispatchers.IO){BitmapFactory.decodeResource(context.resources,R.drawable.poses)}
    }
    val cats=sheet
    Box(mod){
        if(cats!=null)Crossfade(targetState=pose.coerceIn(0,8),label="小猫的表情"){i->
            val bitmap=remember(i,cats){
                val side=cats.width/3
                Bitmap.createBitmap(cats,(i%3)*side,(i/3)*side,side,side).asImageBitmap()
            }
            Image(bitmap,null,Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
        }
    }
}
fun welcomeCat(pet:Pet,hour:Int=LocalTime.now().hour):String{
    val ripe=pet.plots.count{it.phase(now())==4}
    return when{
        ripe>0->"你来啦。菜园有 "+ripe+" 块地能收了，一起去看看？"
        pet.food<35->"我听见口袋里有响声。是小鱼干吗？"
        hour in 5..9->"早呀。我已经把窗台上最暖和的位置留给你了。"
        hour in 10..14->"阳光正落在书页上。我帮你把这一页按住。"
        hour in 15..18->"窗外有只鸟，刚才它往左看，我也往左看。你呢，今天过得怎么样？"
        hour in 19..22->"你回来了。今天有什么事想说给我听？"
        else->"我留了一盏小灯。想说两句，还是一起打个盹？"
    }
}
fun localPetReply(pet:Pet,text:String,history:List<Chat>):Pair<String,Int>{
    val q=text.trim().lowercase()
    fun has(vararg pieces:String)=pieces.any{q.contains(it)}
    val last=history.lastOrNull{it.role=="assistant"&&it.mode=="local"}?.text.orEmpty()
    fun choose(vararg replies:String):String=replies.filter{it!=last}.ifEmpty{replies.toList()}.random()
    val place=places.getOrNull(pet.scene)?.name?:"花溪小院"
    return when{
        has("你叫什么","你的名字","叫什么名字","你是谁")->"我叫"+pet.name+"，是只暹罗猫。爪子和耳朵尖是深色的，眼睛是蓝色的。" to 0
        has("摸","抱抱","贴贴","呼噜")->choose("呼噜，呼噜……下巴也想挠挠。","我把额头靠过来，轻轻蹭了一下你的手心。","那我把两只爪子搭在你手上，陪你坐一会儿。") to 1
        has("晚安","困了","睡觉","做梦")->choose("晚安。我会把尾巴绕好，给你留半边枕头。","灯可以关啦，我的耳朵还醒着。") to 2
        has("你好","早安","早上好","回来","在吗","晚上好")->welcomeCat(pet) to 8
        has("不开心","烦","不想","难受","难过","伤心","糟糕","焦虑","压力","孤独","委屈","崩溃")->choose("我趴在这里听。要是愿意，就从最难受的那一小段说起吧。","可以先不想办法。你说，我把爪子放在你旁边。","要不要摸摸我的耳朵？我们在窗边安静地坐一会儿也好。") to 0
        has("累","加班","好忙","疲惫","歇一下","休息")->choose("那我先从键盘上挪开。去喝口水吧，回来我还在。","我刚伸完懒腰。你也试试把肩膀轻轻放下来？") to 2
        has("钓","湖","鱼竿")->"去睡莲湖的木栈桥！等浮漂往水里一沉，再赶快提竿。你掌竿，我替你盯着水面。" to 3
        has("种","花园","菜园","收获")->if(pet.plots.any{it.phase(now())==4})"菜园有收成了，带上小篮子吧。" to 8 else "想种哪一种？萝卜长得快，月芽等得久些，成熟后能带去学院炼药。" to 7
        has("魔法","学院","星星","故事")->choose("昨晚我在学院看见一颗星星掉进茶杯。我刚凑过去，它又轻轻浮回了天上。","萤火林里有个树洞。我把一封信放进去，清早打开，信封里只剩一粒月芽种子。","窗台上的花向左歪了一点。我也把脑袋往左歪，于是我们一起看完了落日。") to 6
        has("吃","小鱼干","饿","投喂")->if(pet.food>=95)"肚子圆滚滚的了，陪我走走吧。" to 7 else "我口袋里有 "+pet.count("小鱼干")+" 条小鱼干。点一下「喂鱼干」就能把它递给我。" to 8
        has("玩","散步","去哪","旅行","探险")->"我们上次在"+place+"。今天去萤火林找藏起来的羊毛，还是到湖边试试手气？" to 5
        has("开心","快乐","通过","完成","成功","太好","搞定","升职")->choose("我把尾巴竖得高高的，绕着你跑了一整圈。今天这件好事要不要记进日记？","那我来负责庆祝。预备，飞扑！") to 5
        has("英语","英文","练习","面试")->"点下面的「练一句」，我陪你听一段职场英语。先听清楚，再试着说一遍。" to 6
        has("日记","秘密","计划","明天","工作","任务")->"挑一件最想做完的事吧。写下第一小步，我在旁边守着。你自己的记录只有你打开时才能看见，我不会去读。" to 6
        has("谢谢","喜欢","想你","爱你")->choose("我慢慢眨了两下眼睛。这是我的回信。","我把最喜欢的那一小块阳光分给你。") to 1
        q.matches(Regex("[a-z ,.?!'’]+"))->choose("Hi there. Want to practice a short line together?","I'm all ears. How was your day?","Let's take a break by the window.") to 0
        else->choose("我把耳朵朝你转了过来。后来呢？","我在听。你说的这件事里，哪一刻最让你在意？","喵。要继续说，还是先陪我玩一局猜爪子？","我往你身边挪了一小步，等你往下说。") to 0
    }
}
private fun Book.pairOfChats(input:String,response:String,mode:String=localMode)=copy(messages=messages+
    listOf(Chat(role="user",text=input,mode=mode),Chat(role="assistant",text=response,mode=mode)))
@Composable fun PetChat(){
    val s=ui;val b=book;val pet=b.pet
    var online by remember{mutableStateOf(false)}
    var config by remember{mutableStateOf<ApiLink?>(null)}
    var missing by remember{mutableStateOf(false)}
    var field by rememberSaveable{mutableStateOf("")}
    var pose by rememberSaveable{mutableIntStateOf(0)}
    var paw by rememberSaveable{mutableIntStateOf(-1)}
    var waiting by remember{mutableStateOf<Job?>(null)}
    var pendingText by remember{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    val list=rememberLazyListState()
    val cfg=config?.takeIf{it.enabled}
    val cloud=online&&cfg!=null
    val focus=LocalFocusManager.current
    LaunchedEffect(Unit){
        s.update{it.copy(pet=it.pet.refreshed())}
        config=withContext(Dispatchers.IO){runCatching{s.r.vault.link(CHAT_SLOT)}.getOrNull()}
        if(config?.enabled!=true)online=false
    }
    val last=b.messages.lastOrNull()?.id
    LaunchedEffect(last,waiting){if(last!=null||waiting!=null)list.scrollToItem(0)}
    fun local(action:String,result:Int,text:String,change:(Pet)->Pet={it}){
        if(waiting!=null)return
        pose=result;error=""
        s.update{it.pairOfChats(action,text).copy(pet=change(it.pet.refreshed()))}
    }
    fun stroke(){
        local("摸摸头",1,"呼噜……我往你的手心里又蹭了一下。"){it.cuddle()}
    }
    fun feed(){
        val p=pet.refreshed()
        val response=when{
            p.food>=100->"吃得好饱，小鱼干留到下次吧。"
            p.count("小鱼干")<=0->"小鱼干吃完啦。我们去睡莲湖钓鱼，或者到小铺补一些吧。"
            else->"咔嚓。还剩 "+(p.count("小鱼干")-1)+" 条，这次我慢慢嚼。"
        }
        local("喂一条小鱼干",7,response){it.feed("小鱼干")}
    }
    fun goTo(area:Int){
        if(waiting!=null)return
        s.work("准备出门"){
            s.r.commit{it.copy(pet=it.pet.visit(area))}
            s.working=""
            if(s.pages.getOrNull(s.pages.lastIndex-1)?.name=="world")s.back()else s.open("world")
        }
    }
    fun send(){
        val q=field.trim()
        if(q.isBlank()||waiting!=null)return
        focus.clearFocus();error="";paw=-1
        if(cloud){
            pendingText=q
            waiting=scope.launch{
                try{
                    withContext(Dispatchers.IO){s.r.vault.matches(CHAT_SLOT,cfg)}
                    val reply=modelWire.chat(cfg,pet.name,b.messages,q)
                    ensureActive()
                    s.r.commit{it.pairOfChats(q,reply,cfg.session)}
                    field="";pose=if(reply.any{it in "!！"})8 else 0
                }catch(e:CancellationException){throw e}
                catch(e:Exception){error=explain(e,"没有收到回复，输入仍保留在这里。")}
                finally{waiting=null;pendingText=""}
            }
        }else{
            val ans=localPetReply(pet.refreshed(),q,b.messages)
            field="";local(q,ans.second,ans.first){p->if(q.contains("摸"))p.cuddle() else p}
        }
    }
    fun toggle(){
        if(waiting!=null)return
        if(cloud){online=false;error="";return}
        if(cfg==null){missing=true;return}
        s.confirm("切换成在线聊天？",cfg.base+"\n模型 "+cfg.model+"\n\n点发送时，此服务会收到你的新消息、宠物名字和角色说明。"+(if(cfg.history)"还会带上最多 8 条连续的同配置在线消息。"else "不会发送历史。")+"调用可能计费。","启用在线"){online=true;error=""}
    }
    if(missing)Question("配置自己的模型","填入兼容聊天接口的 HTTPS 地址、模型名和密钥。也可以继续使用本地互动。","去设置",close={missing=false}){missing=false;s.open("chatApi")}
    val lesson=s.course.next(b)
    Column(Modifier.fillMaxSize()){
        Top(pet.name,actions={
            Tool(R.drawable.ic_settings_2,"聊天 API 设置",enabled=waiting==null){s.open("chatApi")}
            if(b.messages.isNotEmpty())Tool(R.drawable.ic_trash,"清空聊天",color=pens.soft,size=20,enabled=waiting==null){
                s.secureIfLocked{s.confirm("清空这台手机上的聊天？","旧备份和模型服务商已收到的内容不会因此清除。","清空",true){
                    s.update{it.copy(messages=emptyList())};error="";pose=0;paw=-1
                }}
            }
        })
        Row(Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
            KittenPose(pose,Modifier.size(76.dp).clickable(enabled=waiting==null,onClickLabel="摸摸猫咪"){stroke()})
            Space(10)
            Column(Modifier.weight(1f)){
                Txt(if(cloud)"在线 · "+cfg!!.model else "本地陪伴",size=16,bold=true,lines=1)
                Txt(if(cloud)cfg!!.host() else "内置对白 · "+pet.expression(),size=13,color=pens.soft,lines=2)
            }
            Inline(if(cloud)"切回本地" else "用模型",enabled=waiting==null){toggle()}
        }
        Rule()
        if(b.messages.isEmpty()&&waiting==null){
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=27.dp,vertical=6.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                KittenPose(6,Modifier.size(153.dp).clickable{stroke()})
                Gap(14);Txt(welcomeCat(pet),size=20,serif=true,align=TextAlign.Center)
                Gap(10);Hint("可以试着说「我回来了」或「讲个故事」。")
            }
        }else{
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,reverseLayout=true,
                contentPadding=PaddingValues(18.dp,12.dp),verticalArrangement=Arrangement.spacedBy(13.dp,Alignment.Bottom)){
                if(waiting!=null)item{Hint("正在等模型回复…");ChatBubble(Chat(role="user",text=pendingText,mode="online"))}
                items(b.messages.size,key={i->b.messages[b.messages.lastIndex-i].id}){i->
                    ChatBubble(b.messages[b.messages.lastIndex-i])
                }
            }
        }
        if(error!="")Hint(error,Modifier.padding(horizontal=19.dp,vertical=6.dp),pens.rust)
        if(paw>=0){
            SheetNote{
                Txt("我把一颗豆子藏在了哪只爪子里？",bold=true)
                Row{
                    listOf("左爪","右爪").forEachIndexed{i,label->
                        Inline(label){
                            val hit=i==paw
                            local("猜"+label,if(hit)8 else 3,if(hit)"猜对了！送你一枚小铜币。"else "嘿，我把豆子放在了"+(if(i==0)"右"else "左")+"爪下。"){if(hit)it.reward("猜爪子",1,1)else it}
                            paw=-1
                        }
                    }
                    Inline("不猜了",color=pens.soft){paw=-1}
                }
            }
        }else if(waiting==null)Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal=9.dp)){
            Inline("摸摸头",icon=R.drawable.ic_heart){stroke()}
            Inline("喂鱼干",icon=R.drawable.ic_fish){feed()}
            Inline("猜爪子",icon=R.drawable.ic_paw){paw=Random.nextInt(2);pose=8}
            Inline("练一句",icon=R.drawable.ic_headphones){
                val n=b.progress(lesson).line.coerceIn(0,2)
                local("练一句职场英语",6,lesson.lines[n]+"\n"+lesson.translations[n])
                s.audio.play(lesson,n)
            }
            Inline("去钓鱼",icon=R.drawable.ic_fish_hook){goTo(2)}
            Inline("看菜园",icon=R.drawable.ic_plant){goTo(3)}
            Inline("去学院",icon=R.drawable.ic_wand){goTo(4)}
        }
        Row(Modifier.fillMaxWidth().padding(13.dp,4.dp,10.dp,12.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.weight(1f).heightIn(max=116.dp)){
                if(waiting==null)Field(field,if(cloud)"发给 "+cfg!!.host() else "和"+pet.name+"说句话",multi=true,limit=2000){field=it}
                else Hint("取消无法撤回已发送的内容")
            }
            Space(5)
            if(waiting!=null)Inline("取消"){waiting?.cancel()}
            else Tool(R.drawable.ic_send,if(cloud)"发送给模型"else "本地发送",enabled=field.isNotBlank()){send()}
        }
    }
}
@Composable private fun ChatBubble(msg:Chat){
    val human=msg.role=="user"
    Column(Modifier.fillMaxWidth(),horizontalAlignment=if(human)Alignment.End else Alignment.Start){
        Column(Modifier.fillMaxWidth(.87f),horizontalAlignment=if(human)Alignment.End else Alignment.Start){
            val shape=RoundedCornerShape(15.dp,15.dp,if(human)3.dp else 15.dp,if(human)15.dp else 3.dp)
            Column(Modifier.background(if(human)pens.wash else pens.white,shape).border(.75.dp,pens.rule,shape).padding(13.dp,10.dp)){
                SelectionContainer{Txt(msg.text)}
            }
            Gap(3)
            Txt((if(msg.mode==localMode)"本地"else "在线")+"  ·  "+msg.time.stamp().drop(5),size=12,color=pens.soft)
        }
    }
}

