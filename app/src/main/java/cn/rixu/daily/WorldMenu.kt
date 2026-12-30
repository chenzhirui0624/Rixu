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

import android.os.SystemClock
import kotlin.math.*
import kotlin.random.Random

internal val areaIcons=listOf(R.drawable.ic_sun,R.drawable.ic_building_cottage,R.drawable.ic_fish,R.drawable.ic_plant,R.drawable.ic_wand,R.drawable.ic_trees,
    R.drawable.ic_clock,R.drawable.ic_fish_hook,R.drawable.ic_leaf,R.drawable.ic_target,R.drawable.ic_bowl_chopsticks,R.drawable.ic_moon)
internal fun Outing.walkTo(key:String){
    if(key.startsWith("@")){show(key.drop(1));return}
    val dest=pad.pet.spot(key)?:return
    travel(dest.first,dest.second)
}
internal fun Outing.travel(area:Int,site:Site){
    endGame()
    if(pad.pet.scene!=area){changeArea(area);pending=area to site}
    else{
        dismiss()
        if(site.arrived(pad.pose.x,pad.pose.z))interact(site)
        else pad.push("walk",site.x,site.z)
    }
    hint=false
}
internal fun Outing.nextLure(){
    val area=pad.pet.scene;val a=pad.pose
    val candidates=if(area==1)listOf(1.22f to -.38f,-1.61f to 1.65f,.56f to -1.98f,2.08f to 2.53f,-1.56f to -1.11f,.46f to 2.56f,1.06f to 1.3f)
        else listOf(1.4f to 1.65f,-3.36f to .81f,3.62f to -1.85f,-1.12f to 5.328f,-5.52f to 1.45f,2.6f to 1.38f,3.62f to 4.11f,.15f to 2.512f,-1.38f to -1.46f)
    val valid=candidates.filter{(x,z)->walkable(area,x,z)&&pad.lure?.x!=x}
    val filtered=valid.filter{(x,z)->hypot(x-a.x,z-a.z)>1.86f}
    val (x,z)=filtered.ifEmpty{valid}.random()
    pad.lure=Site("lure","捉住了",x,z,.91f,.46f)
}
internal fun Outing.beginLure(){
    score=0;round++;pausedAt=0L
    end=SystemClock.elapsedRealtime()+if(pad.pet.scene==1)36000 else 45000
    game=if(pad.pet.scene==1)"寻宝" else "追绒球"
    pad.play="chase";dismiss();nextLure()
}
internal fun Outing.catchLure(lure:Site){
    if(lure!=pad.lure||game==""||SystemClock.elapsedRealtime()>=end)return
    sensor++;score++;effect(Cue.POP);pad.push("jump",.53f)
    val max=if(pad.pet.scene==1)3 else 5
    if(score<max)nextLure()else{
        val name=game;val gift=if(name=="寻宝")"羊毛"else"小鱼干"
        pet{it.reward(name,3,4).inc(gift)}
        endGame();say("找齐了，获得"+gift+"和 4 枚铜币","jump")
    }
}
@Composable internal fun BoxScope.Chase(g:Outing){
    val active=ui.active
    val t by produceState(SystemClock.elapsedRealtime(),g.game,active){
        if(!active){g.pausedAt=SystemClock.elapsedRealtime();return@produceState}
        if(g.pausedAt>0L){g.end+=SystemClock.elapsedRealtime()-g.pausedAt;g.pausedAt=0L}
        while(true){value=SystemClock.elapsedRealtime();delay(85)}
    }
    val seconds=((g.end-t+999)/1000).coerceAtLeast(0)
    val target=g.pad.lure
    LaunchedEffect(seconds,active){if(active&&seconds==0L){g.endGame();g.say("这次找到了 ${g.score} 个，歇一会儿再玩吧")}}
    val a=g.pad.pose
    val angle=if(target==null)0f else 180f-(atan2(target.x-a.x,target.z-a.z)-g.pad.camera)*180f/PI
    HudSurface(Modifier.align(Alignment.TopCenter).padding(top=77.dp)){
        Row(Modifier.padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.rotate(angle)){Glyph(R.drawable.ic_arrow_up,22,pens.rust)}
            Space();Txt(g.game+"  "+g.score+" / "+(if(g.game=="寻宝")3 else 5)+"   "+seconds+" 秒",size=15,bold=true)
            Tool(R.drawable.ic_x,"结束游戏"){g.endGame()}
        }
    }
}
@Composable internal fun BoxScope.GameOverlay(g:Outing){
    val mode=g.menu
    if(g.game!="")Chase(g)
    if(mode=="")return
    if(mode=="round"){Arcade(g);return}
    if(mode=="fish"){Fishing(g);return}
    if(mode=="starPlay"){StarPuzzle(g);return}
    val name=when(mode){
        "map"->"散步地图";"pet"->book.pet.name;"food"->"准备猫饭";"shop"->"小院杂货铺";"bag"->"随身口袋"
        "furnish"->"布置木屋";"boat"->"三水鱼册";"cauldron"->"月芽炼药台";"book"->"星灯手记";"recipes"->"手作与料理"
        "star"->"星盘练习";"play"->"今天玩什么？";"roomPlay"->"屋里寻宝";"toy"->"追逐绒球"
        else->if(mode.startsWith("plot"))"第 "+(mode.last().digitToInt()+1)+" 块菜地"else panelTitle(mode)
    }
    val sheet=rememberModalBottomSheetState(skipPartiallyExpanded=true)
    ModalBottomSheet(onDismissRequest={g.dismiss()},sheetState=sheet,containerColor=pens.paper,
        contentWindowInsets={WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal+WindowInsetsSides.Bottom)},
        contentColor=pens.ink,scrimColor=Color(0x5e261d13),dragHandle={BottomSheetDefaults.DragHandle(color=pens.rule)}){
        // This sheet owns its own Android window. Subscribe here as well, so
        // updates remain visible even when the parent surface is paused.
        val fresh by g.s.r.books.collectAsState()
        val current=fresh?:book
        CompositionLocalProvider(dataLocal provides current){
            val p=current.pet
            Row(Modifier.fillMaxWidth().padding(horizontal=21.dp),verticalAlignment=Alignment.CenterVertically){
                if(g.trail.isNotEmpty())Tool(R.drawable.ic_arrow_left,"返回上一页",Modifier.size(39.dp)){g.previous()}
                Txt(name,Modifier.weight(1f),22,serif=true,lines=1)
                Glyph(R.drawable.ic_coin,20,if(pens.dim)Color(0xffe5af71)else Color(0xff986327));Space(4);Txt(p.coins.toString(),size=16,bold=true)
                Tool(R.drawable.ic_x,"关闭",Modifier.size(40.dp),size=20){g.dismiss()}
            }
            // Expiring trip feedback must never move the map or its travel button under a finger.
            if(g.menu!="map"&&g.tip!="")Hint(g.tip,Modifier.padding(start=22.dp,end=18.dp,top=5.dp),color=pens.rust)
            key(mode){
                Column(Modifier.fillMaxWidth().weight(1f,false).verticalScroll(rememberScrollState()).padding(horizontal=21.dp)){
                    Gap(10)
                    when(mode){
                        "map"->TownMap(g)
                        "pet"->PetSheet(g)
                        "play"->{
                            TownPlayList(g)
                            Line("去湖边钓鱼","等浮漂下沉，控制收线力度",R.drawable.ic_fish_hook){g.walkTo("fish")}
                            val mature=p.plots.count{it.phase(now())==4}
                            Line("种菜与收获",if(mature>0)"$mature 块地可以收获" else "浇过水后离线也会生长",R.drawable.ic_plant){
                                val plot=p.plots.indexOfFirst{it.phase(now())==4}.takeIf{it>=0}?:p.plots.indexOfFirst{it.kind==""}.coerceAtLeast(0)
                                g.walkTo("plot$plot")
                            }
                            Line("小院追逐","45 秒内捉住五次绒球",R.drawable.ic_paw){g.walkTo("toy")}
                            Line("屋里寻宝","在木屋里找三个玩具",R.drawable.ic_search){g.walkTo("roomPlay")}
                            Line("星盘练习","记住发光的星星，收集星尘",R.drawable.ic_stars){g.walkTo("star")}
                            Line("去魔法学院炼药","用月芽和星尘调制星辉药水",R.drawable.ic_wand){g.walkTo("cauldron")}
                            Line("到林间采集","蘑菇、木枝、萤光和宝箱",R.drawable.ic_trees){g.changeArea(5)}
                            Line("手作与料理",icon=R.drawable.ic_feather){g.show("recipes")}
                        }
                        "food"->FeedPanel(g)
                        "furnish"->Furnishing(g)
                        "bag"->Pocket(g)
                        "shop"->{
                            Hint("铜币来自采集、收获、游戏和首次探索。")
                            for(seed in seeds)ShopItem(g,seed.name+"种子",seed.cost,"浇水后约 ${seed.time} 秒成熟")
                            ShopItem(g,"虾饵",3,"抛竿后更容易遇到稀有鱼")
                            ShopItem(g,"小鱼干",2,"增加 20 点饱腹")
                            ShopItem(g,"羊毛",4,"可以织成云朵毯")
                            Gap(10)
                            Buttons("卖出物品","布置木屋",{g.show("bag")},{if(p.scene==1)g.show("furnish")else g.walkTo("furnish")})
                        }
                        "boat"->FishAlbum(g)
                        "cauldron","recipes"->RecipePanel(g,mode=="cauldron")
                        "book"->{
                            Txt("第一课 · 把月光种进土里",size=18,serif=true)
                            Gap(8);Txt("在林道的树洞里找月芽种子，或在风车旁买一颗。种好后给它浇水，等花苞亮起来再摘。")
                            Gap();Txt("走上星盘，记下光的顺序。也可以去望远镜那儿找星尘。月芽和两捧星尘，能熬出一瓶星辉药水。")
                            Gap();Hint("第一次饮下，会学会变出星辰帽和星轨吊灯。")
                            Gap();Primary("前往星盘"){g.walkTo("star")}
                        }
                        "star"->{
                            Hint("看清星星点亮的顺序，再依次触碰它们。每次成功可得 2 份星尘和 3 枚铜币。")
                            Gap();Primary("开始记星星"){g.show("starPlay")}
                        }
                        "roomPlay","toy"->{
                            val inside=mode=="roomPlay"
                            Txt(if(inside)"在 36 秒内找到 3 个小玩具，带回一团羊毛。"else"45 秒内捉住 5 次绒球，就能拿到小鱼干。")
                            Gap();Hint("跟着箭头走到玩具旁边，或直接点画面里的绒球。")
                            Gap(15);Primary("开始"){g.beginLure()}
                        }
                        else->if(mode.startsWith("plot"))PlantPanel(g,mode.last().digitToInt())else VillagePanel(g,mode)
                    }
                    Gap(32)
                }
            }
        }
    }
}
@Composable internal fun Pocket(g:Outing){
    val p=book.pet
    Hint("手作需要用到采来的材料。收成和鱼也能卖给杂货铺。")
    Row{Inline("材料手册"){g.show("library")};Inline("订单"){g.show("orders")};Inline("工具"){g.show("tools")}}
    if(p.bag.isEmpty())Empty("口袋是空的，去林子里走走吧。")
    p.bag.entries.sortedBy{it.key}.forEach{(item,n)->
        val price=sellPrice(item)
        Row(Modifier.fillMaxWidth().heightIn(min=54.dp),verticalAlignment=Alignment.CenterVertically){
            Txt(item,Modifier.weight(1f),bold=true)
            Hint("× $n");Space(9)
            if(item in foodValues)Inline("喂食"){g.show("food")}
            if(item in species||seeds.any{it.name==item}||item in collectables.values||item in ingredients&&item!="星辉药水"){
                Inline("卖 $price 币"){g.pet{it.sell(item,price)};g.say("卖出一份"+item)}
            }
            if(item=="星辉药水")Inline("饮用"){g.drink()}
        }
        Rule()
    }
    Gap(12);Buttons("去杂货铺","手作与料理",{g.show("shop")},{g.show("recipes")})
    Line("渔获图鉴",icon=R.drawable.ic_fish){g.show("boat")}
}
@Composable internal fun ShopItem(g:Outing,item:String,cost:Int,note:String){
    val p=book.pet
    Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){Txt(item,bold=true);Hint(note+" · 已有 "+p.count(item))}
        Inline("$cost 币买入",enabled=p.coins>=cost){
            g.pet{it.buy(item,cost)};g.say(item+"已收进口袋")
        }
    }
    Rule()
}
@Composable internal fun PetSheet(g:Outing){
    val p=book.pet;val s=ui
    Hint(p.expression()+" · 亲密度 ${p.love}")
    Gap(9)
    listOf("饱腹" to p.food,"精力" to p.energy).forEach{(name,n)->
        Row(verticalAlignment=Alignment.CenterVertically){
            Txt(name,size=14);Space(12)
            LinearProgressIndicator(progress={n/100f},modifier=Modifier.weight(1f).height(6.dp).clip(CircleShape),
                color=if(name=="饱腹")pens.olive else pens.rust)
            Space(10);Hint("$n")
        }
        Gap(9)
    }
    Gap(12)
    Buttons("摸摸下巴","喂食",{g.dismiss();g.interact(null)},{g.show("food")})
    Line("聊聊天","可以启用自己的模型 API",R.drawable.ic_message_circle){g.dismiss();s.open("chat")}
    Line("一起玩",icon=R.drawable.ic_paw){g.show("play")}
    Line("回窝睡觉",icon=R.drawable.ic_bed){g.walkTo("bed")}
    if("星辰帽" in p.unlocked)Flag("戴上星辰帽",p.coat=="星辰帽"){on->g.pet{it.copy(coat=if(on)"星辰帽"else "")}}
    Line("名字和画面偏好",icon=R.drawable.ic_settings){g.dismiss();s.open("petPrefs")}
    Gap();Hint("不用每天打卡，也不会因为你忙而生病。")
}
@Composable internal fun FeedPanel(g:Outing){
    val p=book.pet
    Hint("现在饱腹 ${p.food} / 100")
    val food=p.bag.filter{it.key in foodValues}
    food.forEach{(item,n)->
        Line(item,"剩 $n 份 · 增加 ${foodValues[item]} 点饱腹",R.drawable.ic_heart){
            if(p.food>=100)g.say("已经吃饱啦")else{
                g.pet{it.feed(item)};g.dismiss();g.say("喜欢吃"+item+"！","food")
            }
        }
    }
    if(food.isEmpty())Hint("猫碗空了，可以去湖边钓鱼，或者摘点苹果。")
    Gap();Buttons("去钓鱼","买小鱼干",{g.walkTo("fish")},{g.show("shop")})
}


@Composable internal fun PlantPanel(g:Outing,index:Int){
    val p=book.pet
    val plot=p.plots[index]
    val moment=liveClock()
    val stage=plot.phase(moment)
    Choices((1..6).map{"$it 号"},index){k->
        if(index!=k){g.dismiss();g.walkTo("plot$k")}
    }
    Line("批量打理六块菜地",icon=R.drawable.ic_plant){g.show("batch")}
    if(stage==0){
        Txt("选一种种子",bold=true)
        for(seed in seeds){
            val food=seed.name;val n=p.count(food+"种子")
            Row(Modifier.fillMaxWidth().padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
                Glyph(if(food=="月芽")R.drawable.ic_moon else R.drawable.ic_plant,24,Color(seed.color or -0x1000000))
                Space(12)
                Column(Modifier.weight(1f)){
                    Txt(food+" × "+n,bold=true)
                    Hint("浇水后 ${ceil(seed.time*(1-.15*p.skill("花洒"))).toInt()} 秒 · 收 ${p.yieldPerPlot()} 份")
                }
                Inline(if(n>0)"播种"else"去买种子"){
                    if(n>0){g.pet{it.sow(index,food)};g.say(food+"已种下，别忘了浇水")}
                    else g.show("shop")
                }
            }
            Rule()
        }
    }else{
        SheetNote{
            Txt(plot.kind+" · "+when(stage){1->"刚播种";2->"刚发芽";3->"快长大了";else->"成熟啦"},size=19,serif=true)
            Gap(9)
            LinearProgressIndicator(progress={1f-plot.left(moment).toFloat()/plot.seed().time},modifier=Modifier.fillMaxWidth())
            Gap(7);Hint(when(stage){1->"浇一次水就会生长。";4->"收获 ${p.yieldPerPlot()} 份果实，再留下一颗种子。";else->"还要 ${plot.left(moment)} 秒，离开后也会继续生长。"})
        }
        Gap(18)
        when(stage){
            1->Primary("浇水",icon=R.drawable.ic_droplet){g.pet{it.water(index)};g.dismiss();g.say("浇好水了，等它长大吧","jump",Cue.SPLASH)}
            4->Primary("收获"+plot.kind,icon=R.drawable.ic_leaf){
                g.pet{it.pick(index)};g.dismiss();g.say(plot.kind+" × 2，还有一颗种子","jump",Cue.LEAVES)
            }
            else->Primary("去其他地方逛逛"){g.show("map")}
        }
    }
    Gap(10)
    Row{Inline("杂货铺",icon=R.drawable.ic_shopping_bag){g.show("shop")};Inline("口袋",icon=R.drawable.ic_backpack){g.show("bag")}}
}
@Composable internal fun Furnishing(g:Outing){
    val p=book.pet
    Hint("选购或手作家具，再决定摆出哪些。再次轻点可以收起。")
    Gap(8)
    furnishings.forEach{(name,price)->
        val owned=name in p.unlocked;val visible=name in p.active
        Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
            Glyph(if(visible)R.drawable.ic_circle_check else R.drawable.ic_sofa,22)
            Space();Column(Modifier.weight(1f)){
                Txt(name,bold=true);Hint(when{visible->"已布置";owned->"已收好";price>0->"$price 枚铜币";name=="星轨吊灯"->"饮用星辉药水解锁";else->"可在手作台制作"})
            }
            when{
                owned->Inline(if(visible)"收起"else"摆上"){g.pet{it.copy(active=if(visible)it.active-name else it.active+name)}}
                price>0->Inline("买下摆好",enabled=p.coins>=price){g.pet{it.buy(name,price)};g.say("已摆好"+name)}
                name=="星轨吊灯"->Inline("去炼药"){g.walkTo("cauldron")}
                else->Inline("去手作"){g.show("recipes")}
            }
        }
        Rule()
    }
}
internal fun Outing.drink(){
    pet{if(it.count("星辉药水")==0)it else it.inc("星辉药水",-1).copy(unlocked=it.unlocked+"星辰帽"+"星轨吊灯",
        active=it.active+"星轨吊灯",coat="星辰帽",energy=100).reward("星辉",5,4)}
    dismiss();say("变出了一顶星辰帽，木屋也挂起了吊灯！","jump")
}
@Composable internal fun RecipePanel(g:Outing,magic:Boolean){
    val p=book.pet
    if(magic){
        Hint("月芽在菜地里长出来。去望远镜或星盘收集星尘。")
        Gap(9)
    }else Hint("缺少材料时可以去萤火林道、小院和湖边采集。")
    ingredients.forEach{(name,list)->
        if((name=="星辉药水")!=magic)return@forEach
        val owns=name in p.unlocked
        Label(name,if(owns)"已拥有"else "")
        Hint(list.entries.joinToString(" · "){(key,n)->"$key ${p.count(key)}/$n"})
        if(!owns)FlowRow(horizontalArrangement=Arrangement.spacedBy(5.dp)){
            list.filter{p.count(it.key)<it.value}.forEach{(k,_)->Inline("找"+k){g.walkTo(sourceOf(k))}}
        }
        Gap(9)
        Primary(if(owns)"已拥有"else if(magic)"调制星辉药水"else"制作"+name,outline=!magic,enabled=!owns&&p.canMake(name)){
            g.pet{it.make(name)};g.say("做好了"+name)
        }
    }
    if(magic){
        if(p.count("星辉药水")>0)Inline("喝下药水（还剩 ${p.count("星辉药水")} 瓶）",icon=R.drawable.ic_wand){g.drink()}
        Inline("去收集星尘",icon=R.drawable.ic_stars){g.walkTo("star")}
        Inline("去种月芽",icon=R.drawable.ic_leaf){g.walkTo("plot0")}
    }else{
        Inline("去林道找材料",icon=R.drawable.ic_trees){g.changeArea(5)}
        Inline("其他魔法配方",icon=R.drawable.ic_wand){g.walkTo("cauldron")}
    }
}
@Composable internal fun BoxScope.StarPuzzle(g:Outing){
    var trial by remember{mutableIntStateOf(0)}
    val length=4+((book.pet.records["星盘"]?:0)/3).coerceAtMost(3)
    val sequence=remember(trial){List(length){Random.nextInt(4)}}
    var status by remember(trial){mutableIntStateOf(0)}
    var flash by remember(trial){mutableIntStateOf(-1)}
    var position by remember(trial){mutableIntStateOf(0)}
    val active=ui.active
    LaunchedEffect(trial,active){
        if(!active||status!=0)return@LaunchedEffect
        flash=-1;delay(540)
        sequence.forEach{n->flash=n;delay(620);flash=-1;delay(205)}
        status=1
    }
    Box(Modifier.fillMaxSize().background(Color(0x660d1029)),Alignment.Center){
        Column(Modifier.padding(20.dp).widthIn(max=388.dp).background(Color(0xf51c243d),RoundedCornerShape(24.dp)).padding(20.dp),
            horizontalAlignment=Alignment.CenterHorizontally){
            Txt("星盘练习",size=23,color=Color(0xffffde9e),serif=true)
            Gap(10);Txt(when(status){0->"记住 ${sequence.size} 颗星亮起的顺序";1->"轮到你了  ·  $position / ${sequence.size}";else->"这颗星走错位置了"},color=Color(0xffeee4ce))
            Gap()
            for(r in 0..1)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(13.dp)){
                for(j in 0..1){
                    val i=r*2+j;val glow=flash==i
                    Box(Modifier.weight(1f).aspectRatio(1.41f).clip(corner).background(if(glow)Color(0xfff7da95)else Color(0xff374361))
                        .clickable(enabled=status==1,role=Role.Button){
                            g.sensor++
                            if(sequence[position]!=i){status=2}
                            else{
                                position++
                                if(position==sequence.size){
                                    g.pet{it.inc("星尘",2).reward("星盘",2,3)}
                                    g.dismiss();g.say("星盘亮了，获得 2 份星尘和 3 枚铜币","jump")
                                }
                            }
                        },Alignment.Center){
                        Glyph(listOf(R.drawable.ic_star,R.drawable.ic_moon,R.drawable.ic_sun,R.drawable.ic_stars)[i],
                            if(glow)45 else 33,if(glow)Color(0xff5b4661)else Color(0xffedd4a2),"星位 ${i+1}")
                    }
                }
            }.also{}
            Gap(12)
            if(status==2)Inline("换一组再试",color=Color(0xffffdb95)){trial++}
            Inline("离开星盘",color=Color(0xffdcd9d3)){g.dismiss()}
        }
    }
}

