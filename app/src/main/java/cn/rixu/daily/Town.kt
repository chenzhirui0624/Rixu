package cn.rixu.daily

import kotlinx.serialization.Serializable
import java.time.LocalDate
import kotlin.math.*

/** Self-contained, bounded state. No network, real names or planner content goes into the town. */
@Serializable data class Town(
    val story:Int=0, val xp:Int=0, val badges:Set<String> = emptySet(), val stamps:Set<Int> = emptySet(),
    val bond:List<Int> = List(6){0}, val side:List<Int> = List(6){0}, val tipped:Map<String,Long> = emptyMap(),
    val day:String="", val daily:Map<String,Int> = emptyMap(), val collected:Set<String> = emptySet(),
    val week:Long=-1, val weekScore:Int=0, val weekPaid:Boolean=false,
    val orders:List<Int> = listOf(0,1,2), val serial:Int=3, val shifts:Int=0,
    val track:String="", val seen:Set<String> = emptySet(), val best:Map<String,Int> = emptyMap(),
    val neck:String="", val tools:Map<String,Int> = emptyMap(), val letters:Set<String> = emptySet(),
    val home:Int=0, val title:String="", val landmark:Int=0,
    val buddy:Int=-1, val answers:Map<String,Int> = emptyMap(),
    val decor:List<String> = listOf("","",""), val favoriteFish:String="",
    // Reserved itinerary fields from earlier 1.2 development snapshots.
    val plan:List<String> = emptyList(),val mix:Int=0,
    val photos:List<TownPhoto> = emptyList(),val walks:Map<String,Int> = emptyMap()
)
fun Town.level()=minOf(50,1+(sqrt(4.0+xp.coerceAtLeast(0)*.5)-2).toInt())
fun levelCost(level:Int)=2*((level+1)*(level+1)-4)
fun Town.rank()=listOf("初来花溪","熟门熟路","邻里帮手","手作达人","小镇管家","风灯守望者","花溪老友")[when(level()){in 1..2->0;in 3..5->1;in 6..9->2;in 10..14->3;in 15..20->4;in 21..29->5;else->6}]
internal fun Pet.sensibleTown():Boolean{
    val t=town
    fun nonNegative(m:Map<String,Int>)=m.size<=3000&&m.all{it.key.length in 1..96&&it.value in 0..500_000_000}
    return coins in 0..500_000_000&&love in 0..500_000_000&&food in 0..100&&energy in 0..100&&
        nonNegative(bag)&&nonNegative(records)&&visited.all{it in places.indices}&&plots.all{it.kind==""||seeds.any{s->s.name==it.kind}}&&
        t.story in 0..festival.size&&t.xp in 0..500_000_000&&t.stamps.all{it in places.indices}&&
        t.bond.size==6&&t.bond.all{it in 0..100}&&t.side.size==6&&t.side.all{it in 0..3}&&
        t.orders.size==3&&t.orders.distinct().size==3&&t.orders.all{it in 0 until t.serial}&&t.serial in 3..100_000_000&&
        t.buddy in -1..5&&t.answers.size<=32&&t.answers.values.all{it in 0..1}&&t.home in 0..3&&t.decor.size==3&&t.decor.all{it.length<=64}&&t.plan.size<=8&&t.holidayValid()&&
        t.tipped.size<=100&&t.badges.size<=200&&t.seen.size<=1024&&t.letters.size<=100&&
        t.track.length<=100&&t.collected.size<=60&&t.weekScore in 0..500_000_000&&
        nonNegative(t.best)&&nonNegative(t.daily)&&t.tools.size<=12&&t.tools.values.all{it in 0..3}&&
        (t.day==""||runCatching{LocalDate.parse(t.day)}.isSuccess)
}

internal fun Town.onDate(today:LocalDate):Town{
    val d=today.toString()
    if(day==d||day>d)return this
    val w=Math.floorDiv(today.toEpochDay()+3L,7L)
    return copy(day=d,daily=emptyMap(),collected=emptySet(),week=w,
        weekScore=if(week==w)weekScore else 0,weekPaid=week==w&&weekPaid,
        track=if(track.startsWith("d:"))"" else track)
}
internal fun Pet.onDate(today:LocalDate=LocalDate.now()):Pet{
    val latest=town.onDate(today)
    return if(latest===town)this else copy(town=latest)
}
internal fun Pet.entryTown():Pet{
    val p=refreshed().onDate()
    val known=p.town.seen+p.bag.keys+species.filter{p.stat(it)>0}
    return p.copy(town=p.town.copy(seen=known))
}
internal fun Pet.stat(k:String)=records[k]?:0
internal fun Pet.has(k:String)=k in town.seen||count(k)>0||stat(k)>0
internal fun Pet.skill(k:String)=town.tools[k]?:0
internal fun Pet.bump(key:String,add:Int=1):Pet=copy(records=records+(key to (stat(key)+add).coerceAtMost(500000000)))
internal fun Pet.activeEvent(key:String,xp:Int,today:LocalDate=LocalDate.now()):Pet{
    val a=town.onDate(today)
    val d=a.daily+(key to ((a.daily[key]?:0)+1))
    val growth=xp.coerceAtLeast(0)
    return bump(key).copy(town=a.copy(daily=d,xp=(a.xp+growth).coerceAtMost(500000000),
        weekScore=(a.weekScore+growth).coerceAtMost(500000000)))
}
internal fun Pet.spend(items:Map<String,Int>):Pet {
    if(items.any{(k,n)->n<0||count(k)<n})return this
    return items.entries.fold(this){p,(k,n)->p.inc(k,-n)}
}
internal fun Pet.gain(items:Map<String,Int>):Pet=items.entries.fold(this){p,(k,n)->p.inc(k,n)}
internal fun Pet.recognise(item:String):Pet=if(item in unlocked)this else copy(unlocked=unlocked+item)
internal fun Pet.withBond(i:Int,points:Int):Pet{
    val b=town.bond.toMutableList()
    b[i]=(b[i]+points).coerceIn(0,100)
    return copy(town=town.copy(bond=b))
}
internal fun Pet.greet(i:Int,today:LocalDate=LocalDate.now()):Pet {
    if(i !in locals.indices)return this
    val me=onDate(today)
    val key="招呼$i"
    return if((me.town.daily[key]?:0)>0)me else me.activeEvent(key,2,today).withBond(i,2)
}
internal fun Pet.waitPresent(i:Int,at:Long=now()):Int{
    val last=town.tipped["$i"]?:return 0
    return ((last+45000L-at+999L)/1000L).coerceIn(0,45).toInt()
}
internal fun Pet.present(i:Int,item:String,at:Long=now()):Pet {
    val n=locals.getOrNull(i)?:return this
    if(count(item)==0||item !in n.gifts||waitPresent(i,at)>0||town.bond[i]>=100)return this
    val p=inc(item,-1).reward("送礼",2).withBond(i,if(n.gifts.first()==item)6 else 4)
    return p.copy(town=p.town.copy(tipped=town.tipped+(i.toString() to at)))
}
internal fun Pet.takeStamp(i:Int):Pet{
    if(scene!=i||i in town.stamps||i !in places.indices)return this
    val p=reward("印章",3,3)
    return p.copy(town=p.town.copy(stamps=p.town.stamps+i))
}
internal fun Pet.memento(i:Int):Pet{
    if(i !in locals.indices||town.bond[i]<16||"friend$i" in town.letters)return this
    val p=recognise(locals[i].gift).reward("回信",4,6)
    return p.copy(town=p.town.copy(letters=town.letters+"friend$i"))
}
internal fun Pet.doGig(id:Int):Pet{
    val slot=town.orders.indexOf(id)
    if(slot<0)return this
    val order=townOrder(id)
    if(order.goods.any{(k,n)->count(k)<n})return this
    val p=spend(order.goods).reward("交货",4,order.price+gigBonus()).withBond(order.person,3)
    return p.replaceSlot(slot)
}
internal fun Pet.skipGig(id:Int):Pet{
    val index=town.orders.indexOf(id)
    return if(index<0)this else replaceSlot(index)
}
private fun Pet.replaceSlot(slot:Int):Pet{
    val ids=town.orders.toMutableList()
    val used=ids.map{townOrder(it).goods}
    var n=town.serial
    while(townOrder(n).goods in used)n++
    ids[slot]=n
    return copy(town=town.copy(orders=ids,serial=n+1))
}
internal data class Order(val person:Int,val goods:Map<String,Int>,val price:Int,val note:String)
internal val marketList=listOf(
    Order(0,mapOf("苹果" to 1),5,"送信路上的点心"),
    Order(2,mapOf("萝卜" to 2),10,"准备花圃的午餐"),
    Order(1,mapOf("贝壳" to 1),6,"给小船做风铃"),
    Order(4,mapOf("蜂蜜" to 1,"花瓣" to 1),14,"一壶清香花茶"),
    Order(3,mapOf("木枝" to 1,"赤铜" to 2),17,"换一只新锤头"),
    Order(5,mapOf("暖汤" to 1),16,"雪夜的暖胃汤"),
    Order(4,mapOf("草莓" to 2),23,"做两杯草莓牛乳"),
    Order(2,mapOf("蘑菇" to 1,"番茄" to 1),13,"给菜地搭棚"),
    Order(0,mapOf("海玻璃" to 1,"星尘" to 1),13,"分拣台的透镜"),
    Order(1,mapOf("玉米" to 2),17,"给码头上的小鸥"),
    Order(5,mapOf("羊毛" to 1,"松果" to 1),14,"给雪人缝件外套"),
    Order(3,mapOf("苹果派" to 1),17,"矿工的下午茶"),
    Order(1,mapOf("灯芯草" to 1,"芦苇" to 1),12,"缝补旧渔篓"),
    Order(2,mapOf("月芽" to 2),25,"夜里会亮的花篱"),
    Order(5,mapOf("南瓜" to 2),22,"驿站的南瓜灯"),
    Order(0,mapOf("萤光" to 1,"花瓣" to 1),15,"给信纸描金")
)
internal fun townOrder(id:Int):Order{
    // Every full cycle visits every offer once. Three visible slips never collide.
    return marketList[(id%marketList.size+(id/marketList.size)%marketList.size*3)%marketList.size]
}

internal data class ToolUpgrade(val name:String,val result:List<String>,val cost:List<Pair<String,Int>>)
internal val townTools=listOf(
    ToolUpgrade("花洒",listOf("浇水后快熟 15%","快熟 30%","快熟 45%，收获再多 1 份"),listOf("木枝" to 1,"赤铜" to 2,"星石" to 2)),
    ToolUpgrade("鱼竿",listOf("收线快 12%","快 24%，绿区变宽","快 36%，更常遇见珍稀鱼"),listOf("芦苇" to 1,"海玻璃" to 2,"星石" to 2)),
    ToolUpgrade("采集篮",listOf("采集等待短 20%","等待短 40%","等待短 50%，材料多 1 份"),listOf("花瓣" to 1,"羊毛" to 2,"赤铜" to 4)),
    ToolUpgrade("铜镐",listOf("矿洞多 2 步","多 4 步","多 6 步，奖励多 1 份赤铜"),listOf("赤铜" to 1,"木枝" to 2,"星石" to 3))
)
internal val toolPrice=listOf(8,22,45)
internal fun Pet.upgrade(name:String,from:Int):Pet{
    val t=townTools.find{it.name==name}?:return this
    if(from!=skill(name)||from !in 0..2||coins<toolPrice[from])return this
    val (item,n)=t.cost[from]
    if(count(item)<n)return this
    val p=inc(item,-n).copy(coins=coins-toolPrice[from]).reward("升级工具",5)
    return p.copy(town=p.town.copy(tools=p.town.tools+(name to from+1)))
}
internal fun Pet.lifeGift(day:String):Pet{
    if(giftDay>=day)return this
    return copy(giftDay=day).inc("蜂蜜").reward("小猫带回的礼物",2,4)
}
internal fun Book.lifeDone(date:LocalDate):Boolean{
    val day=date.toString()
    return dayTasks(date).any{it.done}||logs.any{it.day==day}||focus.any{it.completed>0L&&it.completed.local().toLocalDate()==date}||
        dayEntry(day)?.draft==false
}
internal fun Pet.weekGift(week:Long):Pet{
    if(town.onDate(LocalDate.now()).week!=week||town.weekPaid||town.week!=week||town.weekScore<85)return this
    val p=inc("星石",2).inc("月芽种子").reward("周礼",3,28)
    return p.copy(town=p.town.copy(weekPaid=true))
}
internal fun Pet.completeGame(game:String,points:Int,relaxed:Boolean,prizes:Map<String,Int>,won:Boolean=true):Pet{
    if(points<1)return this
    val bp=if(relaxed)"慢游"else"挑战"
    val name=bp+game
    val level=(if(won)if(relaxed)4 else 7 else 1)+if(town.buddy==5&&won)2 else 0
    var p=gain(prizes).reward("玩乐",level,if(won)if(relaxed)4 else 8 else 1)
    if(won)p=p.bump("完成"+game)
    if(!relaxed&&won)p=p.bump("挑战胜场")
    return p.copy(town=p.town.copy(best=p.town.best+(name to max(points,town.best[name]?:0))))
}


internal val stallCosts=listOf(22,58,115)
internal val stallMaterials=listOf(mapOf("木枝" to 2),mapOf("赤铜" to 4,"星石" to 1),mapOf("海玻璃" to 3,"羊毛" to 2,"星石" to 3))
internal val stallNeeds=listOf(3,12,30)
internal fun Pet.enlarge(stage:Int):Pet{
    if(stage!=town.home||stage !in stallNeeds.indices||stat("交货")<stallNeeds[stage]||coins<stallCosts[stage])return this
    val goods=stallMaterials[stage]
    if(goods.any{(k,v)->count(k)<v})return this
    val p=spend(goods).copy(coins=coins-stallCosts[stage]).reward("扩建",8)
    return p.copy(town=p.town.copy(home=stage+1))
}
internal fun Pet.gigBonus()=town.home*2+if(town.buddy==0)3 else 0
internal fun Pet.yieldPerPlot()=2+(if(town.buddy==2)1 else 0)+(if(skill("花洒")==3)1 else 0)
internal fun Pet.sowAll(name:String,at:Long):Pet=plots.indices.fold(this){me,i->me.sow(i,name,at)}
internal fun Pet.waterAll(at:Long):Pet=plots.indices.fold(this){me,i->me.water(i,at)}
internal fun Pet.pickAll(at:Long):Pet=plots.indices.fold(this){me,i->me.pick(i,at)}
internal fun sellPrice(k:String)=seeds.find{it.name==k}?.sale?:when(k){
    in species->4+(species.indexOf(k)%5)*3+species.indexOf(k)/5
    "星辉药水"->14
    "小鱼干","虾饵"->1
    "星石","赤铜"->4
    in ingredients->7
    in collectables.values->2
    else->1
}

