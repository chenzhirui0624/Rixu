package cn.rixu.daily

internal data class Resident(
    val name:String,val job:String,val animal:String,val tint:Int,val fur:Int,val gifts:List<String>,
    val gift:String,val bonus:String,val hello:String,val note:String,val talks:List<ChatFork>,val chatter:List<String>
)
internal data class ChatFork(val question:String,val left:String,val right:String,val answerA:String,val answerB:String)
internal val locals=listOf(
    Resident("阿棕","邮差","浣熊",0xae5037,0xae8266,listOf("苹果","贝壳","蜂蜜"),"邮差挎包","每笔订单多得 3 枚铜币",
        "你也收到那封没写地址的信了？邮局分拣了三遍，蜡封上只有一枚爪印。","你在明信片上留的那点空白，我一直没舍得盖戳。见字如面，好像真的看见你了。",
        listOf(
            ChatFork("信上画着一盏没亮的灯。你说，谁会把信寄给整个镇子？","一个想回家的人","未来的我们","那就把灯塔再点起来。夜里也能找到回家的路。","那要留一只空信箱，等好多年后再打开。"),
            ChatFork("今晚第一封回信，写在什么纸上？","染过花瓣的纸","旧船票的背面","邮包一打开，巷子里都是春天了。","票根上还有上次风灯节的日期。先别撕掉。"),
            ChatFork("钟楼上多出了一只小信箱。钥匙你留着吧。","用来收烦恼","用来寄好消息","行。遇到难过的事，我帮你把它寄远些。","行。哪怕只是尝到了很甜的苹果，也值得写一封。")
        ),listOf("修钟的师傅又用我的邮戳垫桌脚了。","巷子尽头的蓝门人家，今天收到一封海上的信。","我的鞋底沾了一粒花种，已经长出两片小叶子。")),
    Resident("泡芙","领航员","海獭",0x397b89,0x945b40,listOf("海玻璃","贝壳","苹果派"),"水手领巾","钓鱼时收线速度再快 12%",
        "别踩到水洼里的小螃蟹，它们今天都朝着旧灯塔走呢。","你送来的第一片海玻璃，已经镶进驾驶室的小窗。每到黄昏，甲板上就有一块会游泳的绿光。",
        listOf(
            ChatFork("风向正好，要是你当船长，会先去哪儿？","追风去外海","沿着礁石慢慢走","我给前帆多留一截绳子。海鸟会领路。","岸边有一条只在退潮时露出来的小路，我带你走。"),
            ChatFork("海里漂来一只空瓶，瓶塞上刻了朵花。","写封信放进去","做成小夜灯","我来画一张藏着宝物的海图。","加一撮萤光，再把瓶口系紧。给下一班船指路。"),
            ChatFork("木船下水前还缺个名字。","叫远方号","叫回声号","远方号，去替我们见一见还没去过的地方！","回声号，请把每一声道别都送回岸边。")
        ),listOf("今天的潮线比昨天高，往沙滩里头找找。","我数到第九朵浪的时候就忘了前面有几朵。","把耳朵贴近那枚贝壳，能听见船底的桨声。")),
    Resident("棉桃","花匠","垂耳兔",0xb35c77,0xf9dcbd,listOf("草莓","萝卜","花瓣"),"雏菊花冠","收菜时每块地多得 1 份",
        "欢迎，花田里有几只翅膀还没晒干的小家伙。走慢一点就能看清。","我把今年第一枝雏菊压在纸里了。风吹过时，它的影子一定还会轻轻晃。",
        listOf(
            ChatFork("空着的那排花盆，种什么好呢？","热闹的小黄花","夜里发光的月芽","那就让来散步的人远远看见一大片金黄。","好，晚上把灯关掉，叶尖会亮得像星星。"),
            ChatFork("有只蝴蝶停在我耳朵上半天了。","我陪你别动","轻轻吹一口气","你听，翅膀扇起来像两张薄纸。","飞走啦。它刚才大概把我的耳朵当成花瓣了。"),
            ChatFork("想把花园里的一条小路留给你。","那条有树荫的","那条看得见海的","以后午后一起到那里睡个小觉吧。","回头我种一排海风吹不倒的矮花。")
        ),listOf("火红的瓢虫会吃掉菜叶上的小虫。","今天试了试用月芽染布，洗完手还亮着。","蔫蔫的花泡一下水，有时就会重新挺起来。")),
    Resident("石榴","矿工","鼹鼠",0x91623f,0x6a5762,listOf("暖汤","苹果","木枝"),"探矿头灯","每局晶矿多给 2 步",
        "矿道里敲三下，等一等。第四声是山在回话。","送你一盏我磨过镜片的矿灯。走到最暗的地方，记得偶尔关掉它，看看头顶成片的蓝色矿脉。",
        listOf(
            ChatFork("这块琥珀里封着一粒种子，像什么？","像一盏路灯","像一颗小行星","那我把它挂在矿口，见着光就知道快到了。","这么想，在矿洞里也可以看星空。"),
            ChatFork("哐当！小矿车的轮子总是响。","我们一起修","给它编个节拍","好了！托你扶着车轴，这回终于拧紧了。","咕咚两声，哐当一声。一路都不犯困了。"),
            ChatFork("开出一块有两种颜色的晶石。","做一对挂坠","留给大家看","一人一半。凑在一起才是一座完整的小山。","矿洞口的展台给它留个位置，写上我们两个的名字。")
        ),listOf("别怕黑，矿石的光是从里面长出来的。","一把好镐，柄比刃更难挑。","在这里，连脚步声都会拐弯。")),
    Resident("阿枫","茶师","赤狐",0xa5502a,0xd87338,listOf("蜂蜜","茶叶","草莓牛乳"),"茶染围巾","云间茶铺每客多得 1 枚铜币",
        "刚好有把椅子空着。看那片云，一会儿就要从我们脚下过去了。","小小的茶桌多摆一把椅子，是等你来。哪怕什么都不点，也可以坐到晚霞褪色。",
        listOf(
            ChatFork("第一壶茶，想先尝哪一种？","有点甜的蜜茶","清淡的山茶","不急，等蜜在杯底化开。","一芽两叶。第一口有点苦，过一会儿就甜了。"),
            ChatFork("常来的客人留了一本空白的册子。","记来客的故事","画每天的云","第一页我来写，今天来了一只蓝眼睛的小猫。","那得画快些，刚才那匹马已经变成鲸鱼了。"),
            ChatFork("茶屋打烊以后，你最想做什么？","靠在栏杆上等星星","去广场看灯","我去拿两条毯子。山风凉，只看一会儿也好。","我提一壶热茶跟上。")
        ),listOf("壶盖跳了两下，可以关火了。","山下有封信，托我捎给云上的老朋友。","这只杯子上有个小缺口，我用金线补好了。")),
    Resident("白松","守站人","白熊",0x53699b,0xfff0dc,listOf("松果","羊毛","南瓜浓汤"),"雪绒帽","每局小游戏获胜再得 2 点成长",
        "雪地上有两串脚印，一串是我的，另一串总在拐弯。你猜是谁？","我把你的脚印画成了一张小地图。等这场雪融化了，我们还记得冬天一起走过的路。",
        listOf(
            ChatFork("最后一班雪橇开走之前，要往车里放点什么？","厚毯子","会发光的小灯","好，坐在最后一排的乘客就不会着凉了。","挂在车尾吧。转过山弯，还能看见一颗金星。"),
            ChatFork("第一场雪最适合做什么？","堆一只雪猫","在雪上画地图","我有两颗松子，给它当眼睛吧。","我来画驿站的位置。咦，怎么一转身就下满了。"),
            ChatFork("今年风灯节想许个什么愿？","常常见面","多一点好天气","你来时不用等车，带上脚印就行。","那就从明天开始，也祝你窗外晴朗。")
        ),listOf("炉子上烤着栗子，闻到焦糖味了没？","屋檐下的冰柱，比前天又长了一小截。","昨晚有只狐狸来借雪橇，忘了还围巾。"))
)
internal val bondSteps=listOf(0,8,22)
internal fun Pet.affinity(index:Int)=town.bond.getOrNull(index)?:0
internal fun Pet.nextTalk(i:Int)=if(i !in locals.indices)-1 else (0..2).firstOrNull{"$i/$it" !in town.answers}?:-1
internal fun Pet.talk(i:Int,part:Int,answer:Int):Pet{
    if(i !in locals.indices||nextTalk(i)!=part||part !in 0..2||answer !in 0..1||affinity(i)<bondSteps[part])return this
    val p=greet(i).withBond(i,4).reward("对话",3,2)
    return p.copy(town=p.town.copy(answers=p.town.answers+("$i/$part" to answer)))
}
internal fun Pet.invite(i:Int):Pet{
    if(i!=-1&&(i !in locals.indices||affinity(i)<10))return this
    return copy(town=town.copy(buddy=i))
}
internal fun Pet.bondName(i:Int)=when(affinity(i)){
    in 0..1->"还没打招呼";in 2..9->"新邻居";in 10..21->"常来常往";in 22..39->"好朋友";in 40..69->"知心";else->"挚友"
}
internal fun Pet.reminisce(i:Int):String?{
    val part=(2 downTo 0).firstOrNull{"$i/$it" in town.answers}?:return null
    val fork=locals[i].talks[part]
    val branch=town.answers.getValue("$i/$part")
    return "记得你上次说「"+(if(branch==0)fork.left else fork.right)+"」。"+(if(branch==0)fork.answerA else fork.answerB)
}

