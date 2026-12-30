package cn.rixu.daily

import kotlin.math.*

internal fun otherPlaces()=listOf(
    Place("风铃广场","找邮差、接集市订单，修好钟楼的灯",0x80cddd,0xffefd9,0xffdfac,0xfff7e2,0f,5.1f),
    Place("橘帆海湾","赶海、在栈桥抛竿，或扬帆去送信",0x72cae6,0xc6e9ec,0xffe8b2,0xfff9e0,0f,5.2f),
    Place("蜜糖花田","观察十二种蝴蝶，收集野花与蜂蜜",0x8dced3,0xffefd2,0xffda98,0xfff1dc,0f,5.0f),
    Place("琥珀矿洞","找晶石、开矿车、请石榴升级工具",0x202f4f,0x585078,0xf3dbd0,0xffcea2,0f,4.9f),
    Place("云上茶屋","炒茶、当一回店主，给旅人留盏灯",0x98cedb,0xffe1c4,0xffdda2,0xfff3df,0f,5.1f),
    Place("初雪驿站","玩雪地冰壶，在冰湖边钓鱼看雪",0x86badb,0xf7e9dc,0xffe6bd,0xfff8f1,0f,5.1f)
)
internal fun extraSites():List<List<Site>>{
    fun out(to:Int,x:Float,z:Float)=Site("to$to","前往"+places[to].name,x,z,2.02f,1.23f,to)
    fun friend(i:Int,x:Float,z:Float)=Site("local$i","和"+locals[i].name+"聊聊",x,z,2.38f,1.16f)
    return listOf(
        listOf(out(6,3.16f,6.96f)),
        emptyList(),
        listOf(Site("lily","采灯芯草",2.14f,1.39f,2.1f,.58f),out(7,-3.02f,6.93f)),
        listOf(out(8,-5.54f,-4.57f)),
        listOf(out(9,2.83f,5.64f)),
        listOf(out(10,-4.53f,6.48f)),
        listOf(friend(0,-2.32f,-2.57f),Site("wires","修钟楼风灯",0f,-5.4f,2.41f,1.62f),
            Site("market","看集市订单",4.9f,-2.2f,2.38f,1.37f,standZ=-.25f),Site("boutique","逛一逛杂货铺",-5.1f,1.65f,2.35f,1.21f,standZ=3.67f),
            Site("wishing","向喷泉许愿",.26f,.31f,2.51f,1.45f),Site("letters","查看信箱",-4.14f,-4.88f,1.86f,1.06f),
            out(0,0f,7.47f),out(7,5.56f,4.62f),out(8,-5.26f,5.72f)),
        listOf(friend(1,2.45f,1.91f),Site("seaFish","在栈桥海钓",0f,-4.08f,2.15f,.61f),
            Site("sail","上船送信",-1.54f,-1.8f,2.39f,1.45f),
            Site("glass","找海玻璃",-4.86f,1.27f,1.71f,.31f),Site("shell","拾贝壳",5.28f,1.09f,1.76f,.26f),
            Site("beacon","看灯塔日志",6.1f,3.72f,2.38f,1.63f),out(6,0f,7.51f),out(2,-6.61f,6.44f)),
        listOf(friend(2,-2.42f,-1.79f),Site("net","去花间寻蝶",.18f,-4.97f,2.31f,1.41f),
            Site("honey","采一罐蜂蜜",4.72f,.37f,2.12f,1.01f),Site("petal","拾花瓣",-4.55f,2.43f,1.82f,.48f),
            Site("seedBag","买些种子",-5.56f,-3.41f,2.15f,1.13f),out(6,0f,7.42f),out(3,-5.16f,5.83f),out(9,5.38f,-4.74f)),
        listOf(friend(3,2.42f,-1.65f),Site("mine","叩开矿脉",0f,-4.88f,2.4f,1.36f),
            Site("forge","升级工具",4.72f,2.25f,2.41f,1.37f),Site("ore","捡赤铜",-4.68f,2.55f,1.85f,.53f),
            Site("crystal","找星石",-4.57f,-2.31f,2.01f,1.08f),out(8,0f,7.3f),out(4,5.4f,-4.89f),out(10,-4.84f,5.78f)),
        listOf(friend(4,-2.46f,-1.32f),Site("brew","替阿枫看店",0f,-4.75f,2.43f,1.43f),
            Site("tea","采一捧嫩茶",4.48f,-1.38f,2.15f,1.12f),Site("kitchen","烹饪与手作",-4.57f,1.92f,2.28f,1.2f),
            Site("bench","坐下歇脚",4.96f,3.13f,2.11f,.94f),out(9,0f,7.41f),out(5,-5.06f,5.42f),out(11,5.46f,-4.58f)),
        listOf(friend(5,-2.34f,-1.69f),Site("curl","来一局冰壶",.38f,-4.38f,2.2f,.48f),
            Site("iceFish","在湖上冰钓",4.84f,-1.63f,2.04f,.54f),Site("pine","拾松果",-4.68f,1.27f,1.87f,.4f),
            Site("fire","围炉取暖",.53f,1.15f,2.09f,.91f),Site("inn","去驿站补给",-5.25f,-4.32f,2.34f,1.32f),
            out(10,0f,7.4f),out(6,-5.58f,5.88f))
    )
}
internal fun stampSite(i:Int):Site{
    val xz=when(i){
        0->1.89f to 5.01f;1->.05f to -3.52f;2->4.9f to 6.34f
        3->-5.86f to 2.17f;4->1.52f to -4.25f;5->-2.36f to -6.74f
        6->-4.76f to -1.84f;7->-3.24f to 4.37f;8->4.45f to 4.4f
        9->-2.98f to -.02f;10->-5.7f to -2.74f;else->4.35f to 4.65f
    }
    return Site("stamp$i","盖下风景章",xz.first,xz.second,1.88f,1.13f)
}
internal fun Pet.spot(key:String):Pair<Int,Site>? {
    if(key=="plot"){
        val t=now()
        val i=plots.indexOfFirst{it.phase(t)==4}.takeIf{it>=0}?:plots.indexOfFirst{it.phase(t)==1}.takeIf{it>=0}?:plots.indexOfFirst{it.kind==""}.coerceAtLeast(0)
        return 3 to sites[3][i]
    }
    val keyHere=sites[scene].firstOrNull{it.key==key}
    if(keyHere!=null)return scene to keyHere
    for(i in sites.indices)for(s in sites[i])if(s.key==key)return i to s
    return null
}
internal fun solidCircle(x:Float,z:Float,r:Float)=Solid(x,z,r,r,true)
/** All bounds are in ground coordinates and include the walking radius. Keep the static
 * arrangement stable even when decorations, crops, presents or friends change. */
internal fun otherSolids():List<List<Solid>>{
    fun tree(x:Float,z:Float)=solidCircle(x,z,1.23f)
    return listOf(
        listOf(Solid(0f,-7.36f,2.69f,3.06f),solidCircle(.26f,.31f,2.34f),Solid(4.9f,-2.2f,2.19f,1.62f),
            Solid(-5.1f,1.65f,2.23f,1.72f),tree(5.7f,1.05f),tree(-6.23f,-5.64f),Solid(-4.14f,-5.32f,1.53f,1.82f)),
        listOf(Solid(6.1f,3.72f,2.15f,2.11f,true),solidCircle(-1.558f,1.23f,.912f),solidCircle(1.558f,1.23f,.912f),tree(-6.42f,3.48f),tree(3.31f,6.69f),tree(-3.24f,7.65f),
            solidCircle(-7.38f,1.31f,1.58f),solidCircle(7.3f,1.22f,1.45f)),
        listOf(Solid(.18f,-6.47f,3.47f,2.58f),Solid(4.72f,.37f,1.92f,1.68f),Solid(-5.56f,-3.41f,1.71f,1.5f),
            tree(-6.44f,.18f),tree(6.59f,3.07f),tree(-4.71f,8.37f),Solid(-4.55f,2.43f,1.64f,1.58f,true)),
        listOf(Solid(0f,-6.94f,3.12f,3.59f),Solid(4.72f,2.25f,2.21f,1.53f),solidCircle(-4.68f,2.55f,1.67f),
            solidCircle(-4.57f,-2.31f,1.76f),Solid(5.61f,-.63f,1.84f,1.56f),Solid(-5f,-6.47f,1.68f,2.02f)),
        listOf(Solid(0f,-6.57f,4.24f,3.45f),Solid(4.48f,-1.38f,2.42f,1.57f),Solid(-4.57f,1.92f,2.07f,1.45f),
            Solid(4.96f,3.13f,2.03f,1.24f),tree(-6.21f,-.45f),tree(6.63f,6.39f),tree(-4.25f,7.43f)),
        listOf(Solid(-5.25f,-6.11f,2.72f,2.63f),solidCircle(4.84f,-1.63f,1.84f),solidCircle(.53f,1.15f,1.64f),
            tree(-6.01f,.12f),tree(6.63f,3f),solidCircle(5.85f,-5.91f,1.49f),tree(-3.48f,5.94f),Solid(3.5f,6.69f,2.48f,1.61f))
    )
}
internal fun isVillage(i:Int)=i in 6..11
internal fun isOnPier(i:Int,x:Float,z:Float)=(i==2&&abs(x)<1.38f&&z<1.82f)||(i==7&&abs(x)<1.55f&&z<1.44f)
internal fun floorAt(area:Int,x:Float,z:Float):Float=when{
    area==0&&x>4.16f&&z in 2.47f..4.55f->.139f
    area==0&&abs(x+1.7f)<.98f&&z< -1.68f->.22f
    area==1->.067f
    isOnPier(area,x,z)->.096f
    else->.037f
}

