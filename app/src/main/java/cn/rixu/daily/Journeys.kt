package cn.rixu.daily

import java.time.LocalDate

internal data class Step(val what:String,val goal:Int,val label:String,val spot:String){
    fun amount(p:Pet):Int=when {
        what.startsWith("give:")->p.count(what.substringAfter(':'))
        what.startsWith("day:")->p.town.daily[what.substringAfter(':')]?:0
        what.startsWith("met:")->if("${what.substringAfter(':')}/0" in p.town.answers)1 else 0
        what.startsWith("trust:")->p.affinity(what.substringAfter(':').toInt())
        what.startsWith("stamp:")->if(what.substringAfter(':').toInt() in p.town.stamps)1 else 0
        what=="map"->p.visited.size
        what=="friends"->p.town.bond.count{it>=10}
        what=="neighbors"->p.town.answers.size
        what=="stamps"->p.town.stamps.size
        what=="fish"->species.count{p.stat(it)>0}
        what=="bugs"->butterflies.count{p.has(it)}
        what=="skills"->p.town.tools.values.sum()
        what=="house"->p.unlocked.count{it in furnishings}
        what=="wardrobe"->p.unlocked.count{it in outfits}
        what=="rank"->p.town.level()
        what=="bonds"->p.town.side.sum()
        what=="story"->p.town.story
        else->p.stat(what)
    }
    fun ok(p:Pet)=amount(p)>=goal
    fun countText(p:Pet)="${amount(p).coerceAtMost(goal)} / $goal"
}
internal data class Wish(val title:String,val body:String,val needs:List<Step>,val money:Int,val xp:Int,
    val prize:String="",val owner:Int=-1,val tag:String=""){
    fun goods()=needs.filter{it.what.startsWith("give:")}.associate{it.what.substringAfter(':') to it.goal}
    fun done(p:Pet)=needs.all{it.ok(p)}
    fun next(p:Pet)=needs.firstOrNull{!it.ok(p)}
    fun payment()="铜币 $money  ·  成长 $xp"+if(prize=="")"" else "  ·  $prize"
}
internal fun visitNpc(i:Int)=Step("met:$i",1,"和"+locals[i].name+"聊一聊","local$i")
internal fun deliver(k:String,n:Int=1)=Step("give:$k",n,"交付"+k,sourceOf(k))
internal fun byGame(k:String,site:String,n:Int=1)=Step("完成"+k,n,"完成"+k,site)
internal fun seal(i:Int)=Step("stamp:$i",1,places[i].name+"盖章","stamp$i")
internal fun trust(i:Int,n:Int)=Step("trust:$i",n,"与"+locals[i].name+"的好感","local$i")
internal fun ev(name:String,label:String,spot:String,n:Int=1)=Step(name,n,label,spot)
internal fun festivalStep(name:String,body:String,vararg req:Step,coins:Int=8,xp:Int=7,prize:String="",owner:Int=-1,tag:String="")=
    Wish(name,body,req.toList(),coins,xp,prize,owner,tag)
internal val chapterTitles=listOf("没有地址的信","海风捎来的消息","花田里的约定","琥珀的光","一座云上的厨房","雪夜点灯人")
internal val festival:List<Wish> by lazy {listOf(
    festivalStep("一封蜡封信","小院门口躺着一封被雨淋湿的信。认得这枚小爪印的人，应该就在钟楼下。",visitNpc(0),prize="花瓣",owner=0),
    festivalStep("邮差的早餐","阿棕一大早就出门了，连早餐都忘带。去院子里的苹果树下看看。",deliver("苹果"),owner=0,prize="萝卜种子"),
    festivalStep("褪色的邮戳","旧信背面有一行看不清的地名。去钟楼西侧的印台拓下第一枚镇章。",seal(6),prize="邮票胸针"),
    festivalStep("试亮第一盏灯","邮局的线路被风吹乱了。旋转铜线，把暖光从灯芯一路送过去。",byGame("风灯连线","wires"),owner=0),
    festivalStep("迟来的集市","铜线另一头连着集市。替摊主送完一笔订单，挂上第一串彩旗。",ev("交货","完成一笔集市订单","@orders"),coins=15,xp=12,prize="麦穗草帽",owner=0,tag="广场挂起节旗"),
    festivalStep("船舷上的脚印","信纸边上沾着盐粒。码头上那只最会看潮水的海獭，也许见过寄信的人。",visitNpc(1),owner=1),
    festivalStep("瓶子里的海","海边的潮池里有被浪磨圆的碎玻璃。捡一片，再找一枚小贝壳。",deliver("海玻璃"),deliver("贝壳"),prize="虾饵",owner=1),
    festivalStep("把风装进帆里","外海的邮袋被冲散了。出一趟海，跟着海鸟飞过的地方把它们捡回来。",byGame("橘帆送信","sail"),owner=1,prize="虾饵"),
    festivalStep("海水的颜色","从橘帆港的栈桥上抛一竿。泡芙说每条鱼背上，都藏着一小片天。",ev("海钓","在海边钓到一条鱼","seaFish"),prize="灯芯草",owner=1),
    festivalStep("归航的坐标","旧灯塔还差一枚透镜。用海玻璃磨出镜面，别忘记盖下海湾的邮戳。",deliver("海玻璃"),seal(7),coins=18,xp=14,owner=1,prize="珊瑚项圈",tag="灯塔重新亮起"),
    festivalStep("会飞的花瓣","船舱里一只小小的蝴蝶停在了湿信纸上。把它带回棉桃的花圃。",visitNpc(2),owner=2,prize="草莓种子"),
    festivalStep("收获的日子","花匠想看你种出的第一份收成。选一块空地播种、浇水，去别处玩也会继续长大。",ev("播种","种下一颗种子","plot"),ev("收获","收一块成熟的菜地","plot"),owner=2),
    festivalStep("跟着翅膀走","顺着小路钻进花田。用网兜轻轻碰一下小蝴蝶，等记下花纹就放走。",byGame("花间寻蝶","net"),Step("bugs",2,"认识两种蝴蝶","net"),prize="蜂蜜",owner=2),
    festivalStep("一罐春天","采一点蜂蜜和两片花瓣，给花房的风铃染上颜色。",deliver("蜂蜜"),deliver("花瓣",2),owner=2),
    festivalStep("花房的邀请","装好一件顺手的工具，盖上花田的章。花房会为它挂一圈暖色的小灯。",Step("skills",1,"升级任意工具","@tools"),seal(8),coins=19,xp=14,owner=2,prize="花田风车",tag="花房绽放"),
    festivalStep("山腹的回声","花房的风铃突然响了三次，那是石榴约好的信号。",visitNpc(3),owner=3),
    festivalStep("水晶的缝隙","成片敲开同色的矿石，找出深处最亮的晶体。",byGame("晶矿工坊","mine"),owner=3,prize="赤铜"),
    festivalStep("旧铁轨换新","矿车差两颗铆钉，轨道也得垫好木头。",deliver("赤铜",2),deliver("木枝"),owner=3),
    festivalStep("林子里的路标","沿着萤火找到林道尽头的印台。学院里存着能让矿石发亮的星尘。",seal(5),deliver("星尘"),owner=3),
    festivalStep("山的心跳","把采来的星石嵌进岩壁。矿车一开动，那些沉睡的晶体也会醒来。",deliver("星石"),seal(9),coins=22,xp=16,owner=3,prize="晶簇盆景",tag="矿道灯轨贯通"),
    festivalStep("穿过云层","矿车送来一箱茶叶和一封请柬。山顶的茶屋只在有云的时候开窗。",visitNpc(4),owner=4,prize="茶叶"),
    festivalStep("茶汤里的山","试着记下客人的偏好。先挑茶底和配料，再看准水位收手。",byGame("云间茶铺","brew"),owner=4,prize="蜂蜜"),
    festivalStep("香甜的伴手礼","阿枫想送一份点心给守站人。蜂蜜和苹果放在一起，刚好可以烤一只派。",deliver("苹果派"),owner=4),
    festivalStep("从湖到天边","去睡莲湖给茶屋带一张鱼的拓印，再回到云上，给信盖个章。",seal(2),seal(10),Step("fish",2,"记录两种不同的鱼","fish"),owner=4),
    festivalStep("记得多摆一双筷子","布置好自己的小屋，再邀一位熟悉的朋友。茶屋会把屋檐下的那张桌子留给你们。",Step("house",2,"拥有两件小屋家具","furnish"),Step("friends",1,"有一位好感达到 10 的邻居","@friends"),coins=24,xp=18,prize="枫叶地垫",owner=4,tag="茶屋亮起晚灯"),
    festivalStep("雪原末班车","旧信上的小爪印通向北面。到初雪驿站去，找围着蓝围巾的白松。",visitNpc(5),owner=5),
    festivalStep("越过薄冰","冰面是最好的练习场。拉住小冰壶，瞄准圆心，把它送到白松手边。",byGame("雪地冰壶","curl"),owner=5),
    festivalStep("风灯的记忆","白松翻出最早的一盏灯。找来林间的萤光和驿站边的松果，它就能再亮一晚。",deliver("萤光"),deliver("松果"),seal(11),owner=5),
    festivalStep("把星空装进口袋","学院星盘里藏着最后一段路。记下亮光的顺序，再收齐几位邻居的回音。",ev("星盘","完成一次星盘练习","star"),Step("neighbors",8,"完成八段邻里对话","@friends"),owner=5,prize="星尘"),
    festivalStep("风灯照着回家的路","六个人把信纸拼在一起，原来那枚爪印是你的。带着新朋友回到广场，替每一个晚归的人点亮风灯。",Step("map",12,"走遍花溪的十二处风景","@map"),Step("friends",3,"结识三位好感达到 10 的朋友","@friends"),ev("返场","在广场钟楼前许愿","wishing"),coins=60,xp=35,owner=5,prize="风灯守望者",tag="广场风灯夜永久开放")
)}
internal val sideStories:List<List<Wish>> by lazy{
    fun s(i:Int,title:String,line:String,goal:Step,step:Int)=festivalStep(title,line,if(step==0)visitNpc(i)else trust(i,if(step==1)10 else 22),goal,
        coins=6+step*6,xp=6+step*3,owner=i,prize=if(step==2)friendDecor[i]else "")
    listOf(
        listOf(s(0,"少一枚邮票","旧邮袋的扣子掉了，贝壳的尺寸正合适。",deliver("贝壳"),0),
            s(0,"一条熟悉的路","我想证明自己的旧地图还管用，帮我拓几枚不同的印章吧。",Step("stamps",5,"收集五枚旅行印章","@atlas"),1),
            s(0,"一车好消息","替我送几次货，我去写一封迟到了很久的信。",ev("交货","累计完成集市订单","@orders",8),2)),
        listOf(s(1,"船尾的小旗","芦苇扎在船尾，风一吹就知道往哪儿走。",deliver("芦苇"),0),
            s(1,"海图外的鱼","帮我画一张新的鱼类图鉴，湖里和海里的都要。",Step("fish",5,"发现五种鱼","@boat"),1),
            s(1,"远航纪念","再去几趟外海，海鸟已经认得我们的帆了。",byGame("橘帆送信","sail",5),2)),
        listOf(s(2,"萝卜印章","听说萝卜也能刻章，能匀给我一份吗？",deliver("萝卜"),0),
            s(2,"翅膀上的画","黄的、紫的、蓝的，真想挨个画下来。",Step("bugs",5,"认识五种蝴蝶","net"),1),
            s(2,"第一场丰收","耕地上长出的东西，总有一股阳光的味道。",ev("收获","累计收获菜地","plot",12),2)),
        listOf(s(3,"一副新把手","带一根结实的树枝来。",deliver("木枝"),0),
            s(3,"矿坑野餐","一碗热汤，在井下也吃得出山林的气息。",deliver("暖汤"),1),
            s(3,"工具就是伙伴","我来给你的工具打个印记。",Step("skills",6,"工具累计升级六次","@tools"),2)),
        listOf(s(4,"一盏新茶","山茶长在门口，掐最嫩的一片。",deliver("茶叶"),0),
            s(4,"下午茶时间","我打算把草莓和牛乳写进新菜单。",deliver("草莓牛乳"),1),
            s(4,"交给你看店","我要下山一小会儿。今天的炉火就交给你了。",byGame("云间茶铺","brew",5),2)),
        listOf(s(5,"炉子边的松果","炉火要灭了，快来帮个忙。",deliver("松果"),0),
            s(5,"一盅夜宵","我给最后一班车的乘客留着一盏灯。",deliver("南瓜浓汤"),1),
            s(5,"一条冬天的小路","把最后几个风景章也盖满，带我去看看雪山外面的路。",Step("stamps",12,"收齐十二枚印章","@atlas"),2))
    )
}
internal val friendDecor=listOf("铜皮邮筒","风帆模型","雏菊花篮","琥珀夜灯","青瓷茶具","雪人摆件")
internal val decorItems=friendDecor+listOf("花田风车","晶簇盆景","枫叶地垫","纸灯笼","贝壳风铃","小喷泉")
internal val hats=listOf("麦穗草帽","雏菊花冠","探矿头灯","雪绒帽","星辰帽","风灯守望者")
internal val scarves=listOf("邮票胸针","邮差挎包","水手领巾","茶染围巾","珊瑚项圈","苔绿领结")
internal val outfits=hats+scarves
internal fun sourceOf(item:String):String=when(item){
    "赤铜","星石"->"mine"
    "芦苇"->"reed"
    "星尘"->"scope"
    "羊毛"->"cache"
    "贝壳"->"shell"
    "灯芯草"->"lily"
    "虾饵","小鱼干"->"@shop"
    "小麦粉"->"@shop"
    in ingredients->if(item=="星辉药水")"cauldron" else "@recipes"
    in species->if(species.indexOf(item)<5)"fish"else if(species.indexOf(item)<10)"seaFish"else"iceFish"
    else->collectables.entries.firstOrNull{it.value==item}?.key?:if(item.endsWith("种子"))"@shop"else if(seeds.any{it.name==item})"plot" else "@bag"
}


internal val butterflies=listOf("柠檬粉蝶","红绢蝶","蓝闪蝶","白斑蝶","翠尾蝶","琥珀蛱蝶","靛青凤蝶","樱色小灰蝶","月纹蝶","金裳蝶","紫翅蝶","星河蝶")
internal val gameSpots=linkedMapOf("风灯连线" to "wires","橘帆送信" to "sail","花间寻蝶" to "net","晶矿工坊" to "mine","云间茶铺" to "brew","雪地冰壶" to "curl")
internal data class Mission(val id:String,val line:Wish,val header:String)
private val dailyPool=listOf(
    Step("day:采集",3,"拎着篮子去采集","apple"),
    Step("day:钓鱼",1,"钓到一条鱼","fish"),
    Step("day:玩乐",2,"玩两局小镇游戏","@play"),
    Step("day:交货",1,"完成一笔订单","@orders"),
    Step("day:收获",2,"打理两块成熟菜地","plot"),
    Step("day:合成",1,"做一份料理或手工","@recipes"),
    Step("day:抚摸",1,"摸一摸小猫","@pet"),
    Step("day:海钓",1,"去栈桥海钓","seaFish"),
    Step("day:播种",2,"埋下两颗种子","plot"),
    Step("day:星盘",1,"在学院练习星盘","star"),
    Step("day:送礼",1,"送一份小礼物","@friends"),
    Step("day:冰钓",1,"看看冰层下的鱼","iceFish")
)
internal fun dailyList(date:LocalDate):List<Mission>{
    val i=Math.floorMod(date.toEpochDay(),dailyPool.size.toLong()).toInt()
    return List(3){n->
        val step=dailyPool[(i*5+n*7)%dailyPool.size]
        Mission("d:$date:$n",Wish(step.label,"今天在小镇散散步，顺手做一件小事。",listOf(step),6+n*2,3+n,listOf("苹果","虾饵","蜂蜜")[(n+i)%3]),"今日小事")
    }
}
internal fun Pet.mainLine():Mission?=festival.getOrNull(town.story)?.let{Mission("story:${town.story}",it,"第 ${town.story/5+1} 章 · ${chapterTitles[town.story/5]}")}
internal fun Pet.errand(i:Int):Mission?{
    val n=town.side.getOrNull(i)?:return null
    val w=sideStories[i].getOrNull(n)?:return null
    return Mission("side:$i:$n",w,locals[i].name+"的心愿  ${n+1}/3")
}
internal fun Pet.mission(key:String,date:LocalDate=LocalDate.now()):Mission?=when{
    key.startsWith("story:")->mainLine()?.takeIf{it.id==key}
    key.startsWith("side:")->key.substringAfter(':').substringBefore(':').toIntOrNull()?.let{errand(it)}?.takeIf{it.id==key}
    key.startsWith("d:")->dailyList(date).find{it.id==key&&key !in town.collected}
    else->null
}
internal fun Pet.following(date:LocalDate=LocalDate.now()):Mission?=mission(town.track,date)?:mainLine()?:
    locals.indices.firstNotNullOfOrNull{errand(it)?.takeIf{m->m.line.done(this)}}?:dailyList(date).firstOrNull{it.id !in town.collected}?:locals.indices.firstNotNullOfOrNull{errand(it)}
internal fun Pet.storyReward(name:String):Pet=when(name){
    ""->this
    in outfits,in decorItems->recognise(name)
    else->inc(name)
}
/** Re-evaluate against the committed snapshot. A stale button cannot spend goods twice. */
internal fun Pet.claim(key:String,date:LocalDate=LocalDate.now()):Pet{
    val p=onDate(date)
    val m=p.mission(key,date)?:return this
    val w=m.line
    if(!w.done(p)||p.town.day!=date.toString())return this
    val t=p.town
    val updated=when{
        key.startsWith("story:")->t.copy(story=t.story+1)
        key.startsWith("side:")->t.copy(side=t.side.mapIndexed{i,n->if(i==w.owner)n+1 else n})
        else->t.copy(collected=t.collected+key)
    }
    var r=p.copy(town=updated.copy(track=if(t.track==key)"" else t.track),coins=p.coins+w.money,love=p.love+2)
        .spend(w.goods()).storyReward(w.prize).activeEvent("委托",w.xp,date)
    if(w.owner>=0)r=r.withBond(w.owner,3)
    return r
}
internal data class Badge(val name:String,val goal:Step,val money:Int,val item:String="")
internal val ribbonBook:List<Badge> by lazy{
    fun b(title:String,key:String,n:Int,label:String,spot:String,coin:Int=10,gift:String="")=Badge(title,Step(key,n,label,spot),coin,gift)
    listOf(
        b("第一片风景","map",3,"去过三个地方","@map"),
        b("走遍花溪","map",12,"走遍整张地图","@map",25,"苔绿领结"),
        b("沿途有印","stamps",4,"收集四枚印章","@atlas"),
        b("小小旅行家","stamps",12,"集齐风景章","@atlas",32,"小喷泉"),
        b("破冰时刻","neighbors",3,"聊三段不同的话题","@friends"),
        b("说不完的话","neighbors",18,"完成全部邻里对话","@friends",40),
        b("好邻居","friends",6,"六位邻居好感达到 10","@friends",30),
        b("心愿邮筒","bonds",18,"完成全部邻里心愿","@friends",60),
        b("第一盏灯","story",5,"完成风灯节第一章","@quests"),
        b("半程风光","story",15,"完成风灯节第三章","@quests",18),
        b("花溪点灯人","story",30,"完成全部六章","@quests",60,"纸灯笼"),
        b("一篮春天","收获",6,"收获六块菜地","plot"),
        b("大丰收","收获",60,"累计收获六十块菜地","plot",35),
        b("挥竿入门","fish",3,"钓到三种鱼","@boat"),
        b("三水钓客","fish",15,"钓遍三处水域的鱼","@boat",65,"贝壳风铃"),
        b("花丛来客","bugs",4,"观察四种蝴蝶","net"),
        b("翅上的星空","bugs",12,"集齐蝴蝶图鉴","net",45),
        b("开张大吉","交货",3,"替居民送三笔货","@orders"),
        b("四季集市","交货",40,"累计完成四十笔订单","@orders",50),
        b("手作时光","合成",12,"合成十二份物品","@recipes",18),
        b("趁手的工具","skills",12,"四件工具升至满级","@tools",48),
        b("收藏衣柜","wardrobe",8,"拥有八件装扮","@dress",35),
        b("满屋阳光","house",8,"收齐木屋家具","furnish",30),
        b("闲来一局","玩乐",6,"完成六局游戏","@play",16),
        b("好身手","挑战胜场",12,"在挑战中赢十二局","@play",42),
        b("老朋友","rank",20,"成长达到 20 级","@play",38),
        b("岁月常新","rank",50,"成长达到 50 级","@play",100)
    )+gameSpots.map{(name,spot)->b("${name}达人","完成"+name,10,"累计完成十次"+name,spot,22)}
}
internal fun Pet.claimBadge(name:String):Pet{
    val b=ribbonBook.firstOrNull{it.name==name}?:return this
    if(name in town.badges||!b.goal.ok(this))return this
    val r=reward("勋章",5,b.money).storyReward(b.item)
    return r.copy(town=r.town.copy(badges=town.badges+name,title=name))
}
internal fun Pet.wishFor(n:Int):Pet{
    if(scene!=6||town.story<29||n !in 1..3)return this
    val r=if(stat("返场")==0)reward("返场",6,5)else this
    return r.copy(town=r.town.copy(landmark=n))
}
internal fun Pet.placeDecor(slot:Int,item:String):Pet{
    if(slot !in 0..2||item!=""&&(item !in decorItems||item !in unlocked))return this
    return copy(town=town.copy(decor=town.decor.mapIndexed{i,d->when{i==slot->item;d==item->"";else->d}}))
}

