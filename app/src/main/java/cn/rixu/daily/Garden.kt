package cn.rixu.daily

import kotlin.math.*
import kotlin.random.Random

data class Place(val name:String,val sub:String,val sky:Int,val fog:Int,val sun:Int,val light:Int,val spawnX:Float,val spawnZ:Float)
val places=listOf(
    Place("花溪小院","木屋、果树和通往各处的小路",0x88c0cf,0xffedcf,0xffe8be,0xfff5de,0f,3.1f),
    Place("窗边木屋","布置小窝、找玩具、歇一会儿",0x96d4df,0xffe0b0,0xffeac8,0xffe6c3,0f,1.5f),
    Place("睡莲湖","在木栈桥钓鱼，收集不同鱼种",0x66c6dc,0xffefd3,0xffddac,0xfff8e6,0f,3.2f),
    Place("风车菜园","播种、浇水，离开后也会生长",0x98c6d9,0xffedce,0xffe7b1,0xfff5da,0f,4.9f),
    Place("星灯魔法学院","星盘、炼药和会飞的烛光",0x121e49,0x424b7e,0xd7defe,0xffddac,0f,3.4f),
    Place("萤火林道","寻宝、采集和魔法石门",0x394778,0xf8af8a,0xffd295,0xffddac,0f,5.6f)
)+otherPlaces()
data class Site(val key:String,val label:String,val x:Float,val z:Float,val reach:Float=1.65f,val h:Float=1f,val target:Int=-1,
                val standZ:Float=z){
    fun distance(px:Float,pz:Float)=hypot(px-x,pz-z)
    // A stall is tapped at the counter but the visitor needs to stand in front.
    internal fun routeFrom(area:Int,sx:Float,sz:Float)=TrailFinder.find(area,sx,sz,x,standZ)
    fun arrived(px:Float,pz:Float,walking:Boolean=false):Boolean{
        if(standZ!=z&&(abs(px-x)>.38f||abs(pz-standZ)>.28f))return false
        return distance(px,pz)<reach*(if(walking&&standZ==z).915f else 1f)
    }
}
data class Solid(val x:Float,val z:Float,val halfX:Float,val halfZ:Float,val round:Boolean=false){
    fun blocks(px:Float,pz:Float)=if(round)((px-x)/halfX).squared()+((pz-z)/halfZ).squared()<1
        else abs(px-x)<halfX&&abs(pz-z)<halfZ
}
fun Float.squared()=this*this
fun plotX(i:Int)=if(i%2==0)-2.18f else 2.18f
fun plotZ(i:Int)=-3.41f+(i/2)*4.061f
private fun exit(key:String,x:Float,z:Float,to:Int)=Site(key,"前往"+places[to].name,x,z,1.88f,1.4f,to)
private val baseSites:List<List<Site>> = listOf(
    listOf(exit("door",-1.7f,-2.25f,1),exit("gate",4.45f,-4.8f,3),exit("pier",5f,3.35f,2),exit("portal",-6.45f,-.3f,4),
        exit("path",.3f,7.4f,5),Site("apple","摘苹果",-4.8f,3.52f,2.25f,2f),
        Site("toy","追绒球",1.8f,.05f,1.92f,.48f),Site("signin","看木牌",1.6f,-2.3f,1.84f,1.3f)),
    listOf(exit("yard",0f,4f,0),Site("bed","窝里小睡",-3.4f,.1f,2.17f,.8f),
        Site("furnish","布置小屋",3.15f,-2.98f,2f,1.6f),Site("meal","准备猫饭",3.3f,1.35f,1.92f,.65f),
        Site("roomPlay","找找藏起来的玩具",-2.06f,-2.76f,1.9f,1.2f)),
    listOf(exit("yard",-.08f,7f,0),Site("fish","抛竿钓鱼",0f,-.98f,2.3f,.58f),
        Site("boat","查看渔获",3.9f,2.15f,2f,1.2f),Site("reed","采芦苇",-4.6f,1.85f,2.1f,1f),
        Site("starfish","捡贝壳",7.42f,4.63f,1.6f,.38f)),
    List(6){Site("plot$it","打理菜地 ${it+1}",plotX(it),plotZ(it),2.34f,.55f)}+
        listOf(exit("yard",0f,7.72f,0),Site("seeds","种子铺",.0f,-6.5f,1.9f,1.35f),Site("shop","卖出收成",5.7f,1.8f,1.92f,1.25f,standZ=3.52f)),
    listOf(exit("yard",0f,6.36f,0),Site("cauldron","调制魔药",3.96f,-1.7f,2.2f,1.6f),
        Site("star","点亮星盘",0f,0f,1.62f,.37f),Site("scope","用望远镜找星星",-3.5f,-2.4f,2f,1.18f),
        Site("book","翻开咒语书",-3.6f,2.3f,1.95f,1.2f),Site("magicShop","兑换魔法装饰",4.4f,2.4f,1.9f,1.2f)),
    listOf(exit("yard",0f,8f,0),exit("portal",.4f,-7f,4),
        Site("mush","采蘑菇",-3.65f,2.5f,1.85f,.6f),Site("twig","捡木枝",3.9f,3.3f,1.8f,.45f),
        Site("cache","开宝箱",-4.85f,-3.9f,1.7f,.8f),Site("spark","接住萤火",3.9f,-3.75f,1.85f,1.25f),
        Site("hollow","寻找种子",1.45f,-.94f,1.6f,.7f))
)
val sites:List<List<Site>> = extraSites().mapIndexed{i,extra->baseSites.getOrElse(i){emptyList()}+extra+stampSite(i)}
private val baseSolids:List<List<Solid>> = listOf(
    listOf(Solid(-3.18f,-4.85f,5.65f,3.56f),Solid(-4.8f,3.52f,1.64f,1.64f,true),Solid(5.25f,-7.6f,4.37f,3.82f),
        Solid(-6.47f,-.98f,2.75f,1.57f),Solid(-4.02f,-1.7f,1.13f,1.49f),Solid(7.55f,4f,3.49f,4.23f,true),Solid(1.6f,-2.3f,1.41f,1.41f,true),
        solidCircle(-7.4f,-4.7f,1.3f),solidCircle(1.21f,-7.6f,1.19f),solidCircle(7.8f,-3.15f,1.27f),Solid(5.73f,7.96f,1.35f,1.19f),Solid(7.91f,-.51f,.71f,1.93f),
        solidCircle(-4.45f,4.68f,1.37f),solidCircle(-5.83f,4.16f,1.37f),solidCircle(6.21f,-1.69f,1.68f),solidCircle(4.5f,5.85f,1.53f),
        Solid(-4.54f,-2.5f,1.8f,1.98f),Solid(.56f,-2.13f,1.79f,1.71f),Solid(4.43f,3.44f,.94f,1.8f),solidCircle(1.8f,.05f,.92f),Solid(-5.17f,7.16f,3.29f,1.36f)),
    listOf(solidCircle(-3.45f,.28f,1.68f),Solid(-2.04f,-3.17f,2.05f,1.43f),Solid(3.41f,-3.54f,2.01f,1.35f),solidCircle(4.06f,-1.713f,.96f),Solid(4.4f,1.4f,1.26f,1.81f),
        Solid(-3.78f,-1.48f,1.74f,1.72f),solidCircle(-4.21f,2.37f,1.32f),Solid(-3.35f,3.02f,1.71f,1.29f),
        Solid(3.75f,-.35f,1.71f,1.41f),solidCircle(3.22f,1.44f,1.09f),solidCircle(2.52f,-1.46f,1.39f),solidCircle(3.954f,3.121f,1.57f)),
    listOf(Solid(-5.25f,3.75f,1.26f,1.26f,true),Solid(3.9f,1.95f,2.32f,1.62f),solidCircle(-2.12f,2.106f,1.164f),solidCircle(.74f,7.9f,1.44f),solidCircle(-1.283f,1.74f,.909f),solidCircle(1.283f,1.74f,.909f)),
    List(6){Solid(plotX(it),plotZ(it),1.78f,1.78f)}+listOf(Solid(0f,-8.5f,2.56f,3.05f),Solid(5.7f,1.8f,2.17f,1.5f),Solid(-6.07f,4.39f,1.12f,1.86f),solidCircle(-1.26f,8.39f,1.08f)),
    listOf(Solid(3.96f,-1.7f,1.78f,1.78f,true),Solid(-3.5f,-2.4f,1.76f,1.76f,true),Solid(-4.83f,-3.71f,.42f,.77f),
        Solid(-3.6f,2.3f,1.81f,1.41f),Solid(4.4f,2.4f,1.85f,1.43f)),
    listOf(Solid(-1.55f,1.1f,1.34f,1.34f,true),Solid(1.5f,-3.55f,1.34f,1.34f,true),Solid(-5.1f,-1.7f,1.36f,1.36f,true),
        Solid(4.6f,.56f,1.32f,1.32f,true),Solid(-2.56f,-4.5f,1.24f,1.24f,true),Solid(.4f,-7.56f,2.96f,1.54f),Solid(3.35f,2.27f,1.52f,1.52f),solidCircle(-4.85f,-3.9f,1.49f),solidCircle(1.45f,-.94f,1.17f))
)
val obstacles=(baseSolids+otherSolids()).mapIndexed{i,solids->
    solids+sites[i].mapNotNull{site->when{
        site.key.startsWith("local")->solidCircle(site.x,site.z,1.58f)
        site.key=="mush"||site.key=="pine"->solidCircle(site.x,site.z,1.28f)
        site.key=="shell"||site.key=="starfish"||site.key=="glass"->solidCircle(site.x,site.z,1.16f)
        site.key.startsWith("stamp")->solidCircle(site.x,site.z,1.23f)
        site.target>=0&&site.key.startsWith("to")&&abs(site.x)>.1f->solidCircle(site.x,site.z,1.5f)
        else->null
    }}+if(i==5)List(12){k->solidCircle(if(k%2==1)1.64f else -1.92f,-5.692f+k*1.007f,1.103f)}else emptyList()
}
fun walkable(scene:Int,x:Float,z:Float):Boolean{
    if(!x.isFinite()||!z.isFinite())return false
    if(when(scene){
        0->abs(x)>8.02f||abs(z)>7.94f
        1->abs(x)>4.07f||z>3.4f||z< -3.01f
        2->abs(x)>7.9f||z>7.8f||z< -1.95f||(abs(x)>.54f&&z<2.28f)
        3->abs(x)>6.73f||z< -6.74f||z>7.7f
        4->abs(x)>5.02f||z>6.45f||z< -3.76f
        5->abs(x)>6.9f||z< -7.33f||z>7.39f
        7->abs(x)>7.52f||z>7.67f||z< -4.32f||(abs(x)>.66f&&z<1.16f)
        6,8,9,10,11->abs(x)>7.24f||z>7.58f||z< -6.54f
        else->true
    })return false
    val blocks=obstacles[scene]
    for(i in blocks.indices)if(blocks[i].blocks(x,z))return false
    return true
}
fun nearestSite(scene:Int,x:Float,z:Float,extra:List<Site> = emptyList()):Site?{
    var best=Float.MAX_VALUE
    var which:Site?=null
    fun scan(entries:List<Site>){
        for(s in entries){
            val v=s.distance(x,z)
            if(v<s.reach&&v<best){which=s;best=v}
        }
    }
    scan(sites[scene]);scan(extra)
    return which
}
data class Seed(val name:String,val time:Int,val cost:Int,val sale:Int,val color:Int)
val seeds=listOf(Seed("萝卜",50,1,3,0xff8b42),Seed("番茄",110,2,6,0xe84c37),Seed("月芽",190,4,9,0xf5cd6b),
    Seed("草莓",155,4,8,0xe8555b),Seed("玉米",95,3,5,0xf8c557),Seed("南瓜",235,6,12,0xe68432))
val species=listOf("银鳞鲫","红尾鲤","金翅鳟","蓝月鱼","星斑鳢","小黄鱼","花鲈","银鲳","红海鲷","月光鳐","雪绒鲦","冰川鳟","白斑狗鱼","北极红点鲑","极光鱼")
val fishHues=listOf(0x9ab8b4,0xe1774f,0xeab556,0x5d8cc4,0x9164aa,0xd9ae46,0x668772,0x81a5bb,0xea7c79,0x47509a,0x6d9ab9,0x57a8ab,0x6c8a6d,0xe1834c,0x8063ac)
val foodValues=mapOf("小鱼干" to 20,"苹果" to 14,"萝卜" to 9,"番茄" to 12,"暖汤" to 36,"苹果派" to 26,"草莓牛乳" to 28,"南瓜浓汤" to 42,"玉米饼" to 24,"蜂蜜茶" to 18,"草莓" to 12)+species.associateWith{25}
val ingredients=mapOf("暖汤" to mapOf("番茄" to 1,"蘑菇" to 1),"星辉药水" to mapOf("月芽" to 1,"星尘" to 2),
    "流萤灯" to mapOf("萤光" to 2,"芦苇" to 1),"云朵毯" to mapOf("羊毛" to 2,"苹果" to 1),
    "木格花架" to mapOf("木枝" to 3,"萝卜" to 1),
    "苹果派" to mapOf("苹果" to 1,"蜂蜜" to 1),"草莓牛乳" to mapOf("草莓" to 2,"蜂蜜" to 1),
    "南瓜浓汤" to mapOf("南瓜" to 1,"蘑菇" to 1),"玉米饼" to mapOf("玉米" to 2),
    "蜂蜜茶" to mapOf("茶叶" to 1,"蜂蜜" to 1),"虾饵" to mapOf("芦苇" to 1,"贝壳" to 1))
val furnishings=mapOf("格子靠垫" to 5,"花窗台灯" to 8,"小鱼缸" to 14,"落地绿植" to 10,
    "流萤灯" to 0,"云朵毯" to 0,"木格花架" to 0,"星轨吊灯" to 0)
val collectables=mapOf("apple" to "苹果","reed" to "芦苇","starfish" to "贝壳","twig" to "木枝","mush" to "蘑菇",
    "spark" to "萤光","cache" to "羊毛","hollow" to "月芽种子","scope" to "星尘","lily" to "灯芯草","shell" to "贝壳",
    "glass" to "海玻璃","honey" to "蜂蜜","petal" to "花瓣","ore" to "赤铜","crystal" to "星石","tea" to "茶叶","pine" to "松果")
fun Crop.seed()=seeds.firstOrNull{it.name==kind}?:seeds.first()
fun Crop.left(at:Long)=if(water<=0)seed().time else ((water+seed().time*1000L-at+999)/1000).toInt().coerceIn(0,seed().time)
fun Crop.phase(at:Long)=when{kind==""->0;water<=0->1;left(at)==0->4;left(at)*2<=seed().time->3;else->2}
fun Pet.refreshed(at:Long=now()):Pet {
    val periods=((at-touched)/1800000L).coerceIn(0,24*7).toInt()
    if(periods<=0)return this
    return copy(food=(food-periods*2).coerceAtLeast(15),energy=(energy+periods).coerceAtMost(100),touched=at)
}
fun Pet.count(name:String)=bag[name]?:0
fun Pet.inc(name:String,amount:Int=1):Pet{
    val n=count(name)+amount
    require(n>=0)
    return copy(bag=if(n==0)bag-name else bag+(name to n),town=if(amount<=0||name in town.seen)town else town.copy(seen=town.seen+name))
}
fun Pet.reward(activity:String,points:Int=1,money:Int=0):Pet=copy(love=love+points,coins=coins+money).activeEvent(activity,points)
fun Pet.canMake(item:String)=ingredients[item]?.all{(k,n)->count(k)>=n}==true
fun Pet.make(item:String):Pet{
    if(!canMake(item)||item in furnishings&&item in unlocked)return this
    val made=ingredients.getValue(item).toList().fold(this){p,(k,n)->p.inc(k,-n)}.reward("合成",2)
    return if(item in furnishings)made.copy(unlocked=made.unlocked+item,active=made.active+item)else made.inc(item)
}
fun Pet.feed(item:String):Pet{
    val value=foodValues[item]?:return this
    return if(count(item)==0 || food>=100)this else inc(item,-1).copy(food=(food+value).coerceAtMost(100),energy=(energy+5).coerceAtMost(100)).reward("喂食",2)
}
fun Pet.visit(target:Int):Pet{
    val where=places.getOrNull(target)?:return this
    return copy(scene=target,x=where.spawnX,z=where.spawnZ,yaw=0f,visited=visited+target,
        coins=coins+if(target in visited)0 else 3)
}
fun Pet.plot(i:Int,c:Crop):Pet=copy(plots=plots.toMutableList().apply{set(i,c)})
fun Pet.sow(i:Int,name:String,at:Long=now()):Pet{
    val seed=name+"种子"
    if(plots[i].kind!=""||count(seed)<=0||seeds.none{it.name==name})return this
    return inc(seed,-1).plot(i,Crop(name,at)).reward("播种")
}
fun Pet.water(i:Int,at:Long=now()):Pet=if(plots[i].kind==""||plots[i].water>0)this else plot(i,plots[i].copy(water=max(1L,at-plots[i].seed().time*150L*skill("花洒"))))
fun Pet.pick(i:Int,at:Long=now()):Pet {
    val crop=plots[i]
    if(crop.phase(at)!=4)return this
    return plot(i,Crop()).inc(crop.kind,yieldPerPlot()).inc(crop.kind+"种子").reward("收获",2,1)
}
fun Pet.waitCollect(key:String,at:Long=now())=((picked.getOrDefault(key,0L)+(if(key=="cache")90000L else 35000L)*when(skill("采集篮")){1->80;2->60;3->50;else->100}/100)-at+999L).coerceIn(0,999999).toInt()/1000
fun Pet.gather(key:String,at:Long=now()):Pet{
    val name=collectables[key]?:return this
    if(waitCollect(key,at)>0)return this
    return inc(name,if(skill("采集篮")==3)2 else 1).copy(picked=picked+(key to at)).reward("采集",1,1)
}
fun Pet.buy(key:String,cost:Int):Pet{
    if(coins<cost||cost<=0)return this
    return if(key in furnishings){
        if(key in unlocked)this else copy(coins=coins-cost,unlocked=unlocked+key,active=active+key)
    }else inc(key).copy(coins=coins-cost)
}
fun Pet.sell(key:String,price:Int):Pet=if(count(key)<1||price<1)this else inc(key,-1).copy(coins=coins+price)
fun Pet.recordFish(n:Int,size:Int):Pet {
    val k=species[n];var next=inc(k).reward(k,2,2).reward("钓鱼",0)
    if(n>=5)next=next.activeEvent(if(n>=10)"冰钓" else "海钓",1)
    return next.copy(records=next.records+(("最长"+k) to max(size,records["最长"+k]?:0)))
}
fun Pet.cuddle(at:Long=now())=if(at-lastPet<5000L)this else copy(lastPet=at).reward("抚摸",1)
fun Pet.expression()=when{food<=34->"想吃点东西";energy<=30->"有点困";love>90->"听到脚步就跑过来";love>35->"正在打呼噜";else->"在等你"}

