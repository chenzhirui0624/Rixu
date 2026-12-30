package cn.rixu.daily

import java.time.LocalDate
import kotlinx.serialization.Serializable

internal const val PRINTS=36
@Serializable data class TownPhoto(
    val id:String,val place:Int,val guest:Int,val day:String,val image:MediaRef
)
internal data class WalkPage(
    val place:Int,val title:String,val question:String,val left:String,val right:String,val shortReply:String,val longReply:String
){
    fun choice(n:Int)=if(n==0)left else right
    fun reply(n:Int)=if(n==0)shortReply else longReply
}
internal val walkNames=listOf("一张没人认领的邮票","把潮声装进口袋","风吹过的地方","找一种蓝色","山下的茶会","寄给春天的照片")
internal val walkBooks=listOf(
    listOf(
        WalkPage(0,"屋檐下的邮票","邮票从哪封信上掉下来的呢？角落里有一粒盐，还有一小片叶子。","先闻闻叶子","舔一舔盐？","有点像茶叶，收信的人也许住在山上。","我可不敢。还好邮袋里有海边的地图。"),
        WalkPage(7,"木船的来信","船舷上也有同样的图案。你看得出画的什么吗？","一片云","一只茶壶","我从码头往上看，云里真的有一间小屋。","对呀，壶嘴飘出来的热气，和那条山路一模一样。"),
        WalkPage(10,"送到了","阿枫说，这是每年第一批春茶才用的邮票。要把它贴在哪里？","新茶的罐子","我们的相片背面","我写个小纸条放进罐子里，明年拆开就能见到今天。","好。我在旁边盖个小小的爪印，信就算送到了。")
    ),listOf(
        WalkPage(2,"水里的回声","海浪可以认路，湖水怎么知道什么时候靠岸？","等风来","问问睡莲","嘘，风从耳朵后面拐过来了。","那朵粉色的动了一下。它说，岸一直都在呀。"),
        WalkPage(9,"岩壁的耳朵","我带来一枚贝壳。矿洞里听到的是海，还是我们自己的脚步？","海浪的声音","走路的声音","我闭上眼睛，真有一艘橘色的小船划过去了。","两串声音，一重一轻。要不要再走一遍？"),
        WalkPage(11,"冻住的海","冰下也有水声。我想给这片小小的海取个名字。","泡芙湾","悄悄海","那我得在这里也当一次领航员。下一站，火炉旁。","就叫悄悄海。回去我画一张只有我们俩看得懂的海图。")
    ),listOf(
        WalkPage(3,"种子信封","一小包种子混在一起了。明年想看到什么颜色？","刚睡醒的粉色","晒过太阳的黄","好，我去找那颗有点害羞的。","留两颗给我，放在枕头旁边，天没亮也像早晨。"),
        WalkPage(5,"林子里的小路","风把种子吹到树下了。要不要挖出来？","让它在这儿住下","拿片叶子给它盖上","那我记一记旁边这盏灯，过些日子再来看它。","我挑一片有小洞的，好让它看见星星。"),
        WalkPage(6,"第一朵花","那颗种子开花了。今天广场上这么多人，送给谁好呢？","值夜班的邮差","路过的陌生人","我去把花插在信箱边，等阿棕一抬头就能看到。","我把花留在喷泉边。第一位停下来的人，就当是送给他的。")
    ),listOf(
        WalkPage(4,"比石头还亮","我找了好久，想调出这盏灯的颜色。你会加一点什么？","捡来的星尘","一小勺夜色","这下就有细细的亮点了，像矿洞里的石英。","说得对，得留一点暗的地方，光才显得出来。"),
        WalkPage(7,"退潮线","看那块海玻璃，干了就变浅。怎么把现在的颜色记下来？","放在水边拍","举到天空下面","水花上来的一瞬间，我数到三，你就按快门。","咦，看起来像蓝天上多了一扇窗。"),
        WalkPage(1,"最后一笔","调好了。我们把这抹蓝留在哪里？","小猫的眼睛旁","窗框的一角","刚才还觉得像海，和你的眼睛一比，还是差一点点。","下次你推窗的时候，海就会在这里。")
    ),listOf(
        WalkPage(8,"花茶试喝","今天不卖茶。带我看看，哪种花的香气能留到傍晚？","那朵白的","有蝴蝶停的那朵","靠近一点才闻得到，适合慢慢喝。","蝴蝶可比我会挑，泡出来也许有蜜味。"),
        WalkPage(0,"院子里的座位","我带了茶杯，你来挑一个喝茶的位置吧。","屋檐下","苹果树下面","我坐在门槛上，你随时可以靠过来。","小心，刚才有片叶子掉进了杯子里。"),
        WalkPage(11,"最后一壶","茶到了雪地就凉得特别快。最后一口留给谁？","把杯子递给白松","我们轮流喝","他捧着杯子好久，说手掌心终于暖起来了。","好，我慢点喝，给你留一点底下最甜的。")
    ),listOf(
        WalkPage(5,"两排脚印","等春天到了，脚印都化了。我们怎么记住这条路？","数一数小灯","在树下放颗松果","我数到第五盏就忘了，幸好你带着相机。","松果长成大树以后，你还认得出来吗？"),
        WalkPage(8,"看见春天了","原来第一朵花这么矮。我蹲下来，你能看见它吗？","再低一点","我站到你身边","好啦，我趴下了。草尖上的露水蹭了我一鼻子。","现在这张照片里，有一朵花，四只耳朵。"),
        WalkPage(2,"雪水的去处","水面上映着两张脸。我打算把这张寄回驿站，写点什么？","春天在路上了","我一切都好","写完了。等信到的那天，屋檐也该开始滴水了。","这几个字就很好。背面再画一条你钓起来的鱼。")
    )
)
internal fun Town.pages(i:Int)=walkBooks.getOrNull(i)?.indices?.count{"$i/$it" in walks}?:0
internal fun Town.nextPage(i:Int=buddy)=walkBooks.getOrNull(i)?.getOrNull(pages(i))
internal fun Town.holidayValid():Boolean{
    if(photos.size>PRINTS||photos.distinctBy{it.id}.size!=photos.size||walks.size>18)return false
    if(photos.any{it.id.length !in 1..80||it.place !in places.indices||it.guest !in -1..5||
            it.image.type!="image/jpeg"||it.image.bytes !in 1..4_194_304L||runCatching{LocalDate.parse(it.day)}.isFailure})return false
    var used=0
    for(i in locals.indices)for(j in 0 until pages(i)){
        val answer=walks["$i/$j"]?:return false
        if(answer !in 0..1)return false
        used++
    }
    return used==walks.size
}
internal fun Pet.storePhoto(card:TownPhoto):Pet{
    if(card.place!=scene||(card.guest!=-1&&card.guest!=town.buddy)||town.photos.size>=PRINTS||town.photos.any{it.id==card.id})return this
    return copy(town=town.copy(photos=listOf(card)+town.photos))
}
internal fun Pet.inscribe(id:String,choice:Int):Pet{
    val card=town.photos.find{it.id==id}?:return this
    val i=card.guest
    if(i !in locals.indices||affinity(i)<10||choice !in 0..1)return this
    val part=town.pages(i)
    if(town.nextPage(i)?.place!=card.place)return this
    val final=part==2
    val p=withBond(i,6).reward("同行手记",if(final)14 else 6,if(final)12 else 5)
    return p.copy(town=p.town.copy(walks=p.town.walks+("$i/$part" to choice)))
}
internal fun Pet.removePhoto(id:String)=copy(town=town.copy(photos=town.photos.filterNot{it.id==id}))
internal fun Book.keepPhoto(id:String,on:String):Book{
    val m=pet.town.photos.firstOrNull{it.id==id}?.image?:return this
    val e=dayEntry(on)?:Entry(day=on)
    if(e.files.any{it.sha==m.sha})return this
    return withEntry(e.copy(files=e.files+m,modified=now()))
}
