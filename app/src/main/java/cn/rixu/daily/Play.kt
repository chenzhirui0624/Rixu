package cn.rixu.daily

import kotlin.math.*
import kotlin.random.Random

/** Pure rules run on a 360 x 360 board. No frame time, view size or Android clock in the rules. */
internal abstract class Play(val name:String,val easy:Boolean,val rank:Int,seed:Int){
    protected val random=Random(seed)
    var time=0f;private set
    var points=0;protected set
    var state=0;private set // 0 ongoing, 1 success, 2 try again
    var message=""
    var until=0f
    var ping=0;private set
    var prize:Map<String,Int> = emptyMap();protected set
    var bonus=0;protected set
    var notes:Set<String> = emptySet();protected set
    val recordKey=(if(easy)"慢游" else "挑战")+name
    abstract fun goal():String
    abstract fun advice():String
    val hint get()=if(time<until)message else advice()
    fun tick(delta:Float){
        if(state!=0||!delta.isFinite())return
        val d=delta.coerceIn(0f,.08f)
        time+=d
        advance(d)
    }
    fun finish(success:Boolean){
        if(state!=0)return
        state=if(success)1 else 2
        if(success)points=max(points,1)
        ping++
    }
    fun tell(text:String,duration:Float=1.6f){message=text;until=time+duration;ping++}
    open fun advance(dt:Float){}
    open fun down(x:Float,y:Float){}
    open fun move(x:Float,y:Float){}
    open fun up(x:Float,y:Float){}
    open fun cancel(){}
    open fun animated()=true
}
internal fun Pet.scoreRun(run:Play):Pet{
    if(run.state==0||run.points==0)return this
    val p=completeGame(run.name,run.points,run.easy,run.prize,run.state==1).let{it.copy(coins=it.coins+run.bonus)}
    return p.copy(town=p.town.copy(seen=p.town.seen+run.notes))
}
internal fun Pet.newRun(key:String,easy:Boolean,seed:Int=Random.nextInt()):Play{
    val name=gameSpots.entries.first{it.value==key}.key
    val rank=(stat("完成"+name)/3).coerceAtMost(5)
    return when(key){
        "wires"->WireRun(easy,rank,seed)
        "sail"->SailRun(easy,rank,seed)
        "net"->ButterflyRun(easy,rank,seed)
        "mine"->MineRun(easy,rank,seed,skill("铜镐"),town.buddy==3)
        "brew"->TeaRun(easy,rank,seed,town.buddy==4)
        else->CurlRun(easy,rank,seed)
    }
}
internal class WireRun(easy:Boolean,rank:Int,seed:Int):Play("风灯连线",easy,rank,seed){
    val n=if(easy)3+min(2,rank/2)else 4+min(1,rank)
    val root=n*n/2
    val solution=IntArray(n*n)
    val tiles=IntArray(n*n)
    val lit=BooleanArray(n*n)
    var lamps=0;private set
    var steps=0;private set
    var assists=0;private set
    val limit=if(easy)0 else n*n*4+8
    private val stack=IntArray(n*n)
    private fun adjacent(i:Int,d:Int)=when(d){
        0->if(i>=n)i-n else -1
        1->if(i%n<n-1)i+1 else -1
        2->if(i<n*(n-1))i+n else -1
        else->if(i%n>0)i-1 else -1
    }
    fun rotate(mask:Int)=((mask shl 1) and 15) or (mask ushr 3)
    init{
        // Randomised spanning tree. Exactly two ends for every edge guarantee a solvable board.
        fun branch(i:Int){
            lit[i]=true
            val dirs=mutableListOf(0,1,2,3);dirs.shuffle(random)
            for(d in dirs){
                val j=adjacent(i,d)
                if(j>=0&&!lit[j]){
                    solution[i]=solution[i] or (1 shl d)
                    solution[j]=solution[j] or (1 shl ((d+2)%4))
                    branch(j)
                }
            }
        }
        branch(root)
        for(i in tiles.indices){
            tiles[i]=solution[i]
            repeat(random.nextInt(4)){tiles[i]=rotate(tiles[i])}
        }
        checkBoard()
        if(lamps==tiles.size){val leaf=tiles.indexOfFirst{Integer.bitCount(it)==1};tiles[leaf]=rotate(tiles[leaf]);checkBoard()}
    }
    private fun checkBoard(){
        lit.fill(false);lit[root]=true;stack[0]=root
        var cursor=0;lamps=1
        while(cursor<lamps){
            val i=stack[cursor++]
            for(d in 0..3){
                val j=adjacent(i,d)
                if(j<0||lit[j]||tiles[i] and (1 shl d)==0||tiles[j] and (1 shl ((d+2)%4))==0)continue
                lit[j]=true;stack[lamps++]=j
            }
        }
    }
    fun turn(i:Int,assist:Boolean=false){
        if(state!=0||i !in tiles.indices)return
        if(assist){
            if(!easy&&assists>=2){tell("本局的两次提示都用完了");return}
            tiles[i]=solution[i];assists++
        }else tiles[i]=rotate(tiles[i])
        steps++;checkBoard()
        points=lamps*15
        if(lamps==tiles.size){
            points+=max(20,n*n*11-steps*2-assists*19)
            prize=mapOf("灯芯草" to 1,"星尘" to if(easy)1 else 2)
            finish(true)
        }else if(limit>0&&steps>=limit)finish(false)
    }
    fun assist(){
        val first=tiles.indices.firstOrNull{tiles[it]!=solution[it]&&lit[it]}?:tiles.indices.firstOrNull{tiles[it]!=solution[it]}?:return
        turn(first,true)
    }
    override fun down(x:Float,y:Float){
        if(x>=12f&&x<348f&&y>=12f&&y<348f)turn(((y-12)*n/336).toInt()*n+((x-12)*n/336).toInt())
    }
    override fun goal()="已点亮 $lamps / ${tiles.size}  ·  "+if(easy)"$steps 步" else "还可转 ${limit-steps} 次"
    override fun advice()="点格子顺时针转动，把灯芯的光送到每一盏灯。"
    override fun animated()=false
}

internal class MineRun(easy:Boolean,rank:Int,seed:Int,val tool:Int=0,friend:Boolean=false):Play("晶矿工坊",easy,rank,seed){
    val width=6
    val gems=IntArray(36){random.nextInt(if(easy)4 else 5)}
    var turns=(if(easy)18 else 16)+tool*2+if(friend)2 else 0;private set
    val target=if(easy)94+rank*20 else 210+rank*28
    var bestGroup=0;private set
    private var lastColor=-1
    var chain=0;private set
    var blasts=if(easy)3 else 2;private set
    var armed=false
    var hintIndex=-1
    var falls=IntArray(36)
    var lastDrop=-3f
    init{ensureMove()}
    fun group(id:Int):Set<Int>{
        if(id !in gems.indices)return emptySet()
        val set=mutableSetOf(id)
        fun flood(i:Int){
            for(j in intArrayOf(i-1,i+1,i-width,i+width)){
                if(j in gems.indices&&abs(j%width-i%width)<=1&&gems[j]==gems[i]&&set.add(j))flood(j)
            }
        }
        flood(id);return set
    }
    fun best():Int=gems.indices.maxByOrNull{group(it).size}?:0
    private fun ensureMove(){
        if(gems.indices.none{i->i%6!=5&&gems[i]==gems[i+1]||i<30&&gems[i]==gems[i+6]}){
            gems[1]=gems[0];gems[6]=gems[0]
        }
    }
    fun tap(id:Int){
        if(state!=0||id !in gems.indices)return
        hintIndex=-1
        val blast=armed&&blasts>0
        val chosen=if(blast)gems.indices.filter{abs(it/6-id/6)<=1&&abs(it%6-id%6)<=1}.toSet() else group(id)
        if(chosen.size<2){tell("找相连的同色矿石，至少两颗");return}
        if(blast){blasts--;armed=false}
        val color=gems[id]
        chain=if(lastColor!=color)min(chain+1,5)else 1
        lastColor=color
        val total=chosen.size
        if(total>=7&&!blast)blasts++
        bestGroup=max(bestGroup,total)
        val score=total*(total+chain)
        points+=score
        turns--
        falls.fill(0)
        for(x in 0..5){
            var targetY=5
            for(y in 5 downTo 0){
                val i=y*6+x
                if(i !in chosen){
                    val dest=targetY*6+x
                    gems[dest]=gems[i];falls[dest]=targetY-y;targetY--
                }
            }
            for(y in 0..targetY){gems[y*6+x]=random.nextInt(if(easy)4 else 5);falls[y*6+x]=targetY+1}
        }
        ensureMove();lastDrop=time
        tell("$total 颗  ·  连击 ×$chain  ·  +$score 分"+if(total>=7&&!blast)"  ·  获得爆破" else "",.88f)
        if(points>=target||turns<=0){
            if(points>=target){
                prize=mapOf("赤铜" to (2+(if(easy)0 else 1)+(if(tool==3)1 else 0)),"星石" to (if(bestGroup>=8)2 else 1))
                finish(true)
            }else{prize=mapOf("赤铜" to 1);finish(false)}
        }
    }
    override fun down(x:Float,y:Float){if(x>=12f&&x<348f&&y>=12f&&y<348f&&time-lastDrop>.17f)tap(((y-12)/56).toInt()*6+((x-12)/56).toInt())}
    override fun goal()="$points / $target 分  ·  剩 $turns 步"
    override fun advice()=if(armed)"点一处中心，炸开周围九格。" else "点相邻同色矿石。换色连击，单次 7 颗再送爆破。"
    override fun animated()=time-lastDrop<.31f||time<until+.13f
}


internal class SailRun(easy:Boolean,rank:Int,seed:Int):Play("橘帆送信",easy,rank,seed){
    class Floatable(var x:Float=0f,var y:Float=0f,var kind:Int=0,var live:Boolean=false)
    val pieces=Array(18){Floatable()}
    val y=277f
    var moored=true;private set
    var x=180f;private set
    var aim=x;private set
    var mail=0;private set
    var shields=0;private set
    var hearts=3;private set
    var streak=0;private set
    var immune=0f
    private var clearedRow=0f
    var wind=0f
    var wake=0f
    var wave=0
    val target=if(easy)5+rank else 9+rank
    private var cool=.55f
    private var lane=2
    private val speed=(if(easy)78f else 109f)+rank*5f
    init{spawn(2,0,38f)}
    private fun spawn(i:Int,k:Int,b:Float=-25f){
        val e=pieces.firstOrNull{!it.live}?:return
        e.x=56f+i*62f;e.y=b;e.kind=k;e.live=true
    }
    override fun down(x:Float,y:Float){moored=false;aim=x.coerceIn(33f,327f)}
    override fun move(x:Float,y:Float)=down(x,y)
    override fun animated()=!moored
    override fun advance(dt:Float){
        if(moored)return
        cool-=dt
        if(cool<=0){
            wave++
            lane=(lane+random.nextInt(-2,3)).coerceIn(0,4)
            spawn(lane,if(wave%6==0)2 else 0)
            val side=if(lane>1)0 else 4
            spawn(side,1)
            if(!easy)spawn((lane+if(side==4)1 else 4)%5,1)
            cool=if(easy)1.22f else .927f
        }
        wind=if(easy)0f else sin(time*1.69f)*16f
        wake+=dt*speed
        x=((aim-x).coerceIn(-299f*dt,299f*dt)+x+wind*dt).coerceIn(31f,329f)
        for(p in pieces){
            if(!p.live)continue
            p.y+=speed*dt
            if(p.y>390f){p.live=false;if(p.kind==0)streak=0;continue}
            if(abs(p.x-x)>32f||abs(p.y-y)>32f)continue
            p.live=false
            when(p.kind){
                0->{
                    clearedRow=time+78f/speed
                    mail++;streak++
                    points+=12+min(6,streak)*4
                    tell("收到第 $mail 封信"+if(streak>=2)"，连续 $streak 封" else "",.72f)
                    if(mail>=target){
                        prize=mapOf("海玻璃" to if(easy)1 else 2,"贝壳" to 1,"虾饵" to 1)
                        finish(true);return
                    }
                }
                1->if(immune<=time&&clearedRow<=time){
                    immune=time+.96f
                    if(shields>0){shields--;tell("护盾挡住了礁石",.75f)}
                    else{
                        streak=0
                        if(!easy)hearts--
                        tell(if(easy)"小心礁石，连击中断了" else "碰到礁石，还剩 $hearts 次机会",.89f)
                        if(hearts<=0){finish(false);return}
                    }
                }
                2->{clearedRow=time+78f/speed;shields++;points+=5;tell("捡到一个救生圈",.86f)}
            }
        }
    }
    override fun goal()="信件 $mail / $target  ·  "+(if(easy)"连收 $streak" else "船身 $hearts")+"  ·  护盾 $shields"
    override fun advice()=if(moored)"按住海面向左右拖动，启航后收信、避开礁石。"else "左右拖动船，收信、捡救生圈，躲开礁石。"
}
internal class ButterflyRun(easy:Boolean,rank:Int,seed:Int):Play("花间寻蝶",easy,rank,seed){
    class Bug(var species:Int,var x:Float,var y:Float,var a:Float,var vx:Float,var vy:Float,var sleep:Float=0f)
    val bugs=Array(if(easy)5 else 7){i->
        Bug((random.nextInt(12)+i)%12,62f+i%3*116f,52f+i/3*111f,random.nextFloat()*TAU,0f,0f)
    }
    var wanted=0
    var catches=0;private set
    var marked=0;private set
    var trailX=180f;var trailY=180f
    var lastTap=-4f
    val limit=if(easy)0f else 36f
    val target=if(easy)6+rank else 10+rank
    init{
        val start=random.nextInt(12)
        for((i,b) in bugs.withIndex()){
            b.species=(start+i*5)%12
            b.vx=if(i%2==0)1f else -1f;b.vy=if(i%3==0)-1f else 1f
        }
        wanted=bugs[0].species
    }
    override fun advance(dt:Float){
        for(b in bugs){
            if(b.sleep>0f){b.sleep-=dt;continue}
            val v=((if(easy)27f else 43f)+rank*2.7f)*dt
            b.x+=b.vx*v*(1.1f+.48f*cos(time*2.51f+b.a))
            b.y+=b.vy*v*(.72f+.48f*sin(time*2.11f+b.a*1.3f))
            if(b.x<=27f||b.x>=333f)b.vx=if(b.x<180)1f else -1f
            if(b.y<=28f||b.y>=330f)b.vy=if(b.y<180)1f else -1f
        }
        if(!easy&&time>=limit)finish(false)
    }
    override fun down(x:Float,y:Float){
        if(state!=0)return
        val b=bugs.filter{it.sleep<=0f}.minByOrNull{(it.x-x).squared()+(it.y-y).squared()}?:return
        trailX=x;trailY=y;lastTap=time
        if(hypot(b.x-x,b.y-y)>(if(easy)38f else 30f))return
        val label=butterflies[b.species]
        val star=b.species==wanted
        points+=if(star)32 else 11;catches++
        if(star)marked++
        notes=notes+label
        tell(label+if(star)"  ·  发现特别花纹 +32" else "  ·  轻轻放走了 +11",.85f)
        b.sleep=.59f
        b.species=(0..11).filter{v->bugs.none{it.species==v}}.random(random)
        b.x=32f+random.nextFloat()*296f;b.y=34f+random.nextFloat()*292f
        if(star)wanted=bugs.filter{it!==b}.random(random).species
        if(catches>=target&&(easy||marked>=4)){
            prize=mapOf("花瓣" to (if(marked>=4)3 else 2),"蜂蜜" to 1)
            finish(true)
        }
    }
    override fun advice()=if(easy)"轻点蝴蝶记下花纹，找带金圈的那只可得额外分数。" else "在时间内拍够蝴蝶，其中至少 4 只带金圈。"
    override fun goal()="观察 $catches / $target  ·  金圈 $marked"+if(easy)"  ·  ${notes.size} 种" else "/4  ·  ${ceil(limit-time).toInt().coerceAtLeast(0)} 秒"
}


internal val teaBases=listOf("清茶","红茶","花茶")
internal val teaToppings=listOf("鲜奶","蜂蜜","草莓")
internal class TeaRun(easy:Boolean,rank:Int,seed:Int,val friend:Boolean=false):Play("云间茶铺",easy,rank,seed){
    var guest=random.nextInt(6);private set
    var base=random.nextInt(3);private set
    var extra=random.nextInt(3);private set
    var target=random.nextInt(45,83)
    var chosen=-1
    var topping=-1
    var pouring=false
    var amount=0f
    var served=0
    var perfect=0
    val count=if(easy)3 else 5
    val limit=65f
    val tolerance=if(easy)16 else 10-min(rank,3)
    val title get()=locals[guest].name+"想喝"+teaToppings[extra]+teaBases[base]
    override fun advance(dt:Float){
        if(pouring){
            amount+=dt*((if(easy)33f else 46f)+rank*1.4f)
            if(amount>=100f){pouring=false;amount=0f;tell("倒满了，重新倒一杯吧")}
        }
        if(!easy&&time>=limit)finish(false)
    }
    fun start(){
        if(state!=0||pouring)return
        if(chosen!=base||topping!=extra){tell(if(chosen!=base)"再看一下客人要哪种茶底" else "再看一下客人要加什么料");return}
        pouring=true;amount=0f
    }
    fun release(){
        if(state!=0||!pouring)return
        pouring=false
        val gap=abs(amount-target)
        amount=0f
        if(gap>tolerance){tell("差了一点，水面到绿色刻度时松手");return}
        val exact=gap<=4f
        points+=if(exact)50 else 28
        if(exact)perfect++
        if(friend)bonus++
        served++;tell(locals[guest].name+if(exact)"说「刚刚好！」  +50" else "捧着杯子走了  +28",1.28f)
        if(served==count){
            prize=mapOf("茶叶" to 2,"蜂蜜茶" to if(perfect>=2)2 else 1)
            finish(true)
        }else{
            chosen=-1;topping=-1
            guest=(guest+random.nextInt(1,6))%6;base=random.nextInt(3);extra=random.nextInt(3)
            target=random.nextInt(41,83)
        }
    }
    override fun down(x:Float,y:Float){
        if(state!=0)return
        val i=((x-12f)/112f).toInt().coerceIn(0,2)
        when{
            y in 186f..237f->chosen=i
            y in 244f..294f->topping=i
            y>=298f->start()
        }
    }
    override fun up(x:Float,y:Float)=release()
    override fun cancel(){pouring=false;amount=0f}
    override fun goal()="出杯 $served / $count  ·  刚好 $perfect 杯"+if(easy)"" else "  ·  ${ceil(limit-time).toInt().coerceAtLeast(0)} 秒"
    override fun advice()="按客人的要求选茶底和配料，按住倒茶，到绿区松手。"
}
internal class CurlRun(easy:Boolean,rank:Int,seed:Int):Play("雪地冰壶",easy,rank,seed){
    val sx=180f
    val sy=257f
    var x=sx;var y=sy
    var vx=0f;var vy=0f
    var dragging=false
    var gliding=false
    var shots=0
    var dx=0f;var dy=0f
    var arrived=-1f
    val end=if(easy)4 else 5
    val target=if(easy)24 else 53+min(rank,4)*3
    var cx=if(easy)180f else 105f+random.nextFloat()*150f
    var cy=84f
    val obstacleX=if(random.nextBoolean())98f else 262f
    val obstacleY=172f
    val drag=280f
    override fun down(x:Float,y:Float){
        if(state!=0||gliding||arrived>0f||hypot(x-sx,y-sy)>78f)return
        dragging=true;move(x,y)
    }
    override fun move(x:Float,y:Float){
        if(!dragging)return
        val a=sx-x;val b=min(0f,sy-y)
        val len=hypot(a,b).coerceAtLeast(1f)
        val f=min(1f,83f/len)
        dx=a*f;dy=b*f
    }
    override fun up(x:Float,y:Float){
        if(!dragging)return
        move(x,y);dragging=false
        if(dy> -10f){tell("从冰壶往下拉，再松手");return}
        vx=dx*5f;vy=dy*5f;gliding=true;shots++
    }
    override fun cancel(){dragging=false;dx=0f;dy=0f}
    override fun advance(dt:Float){
        if(arrived>0f&&time>arrived){
            if(shots==end){finish(points>=target);return}
            x=sx;y=sy;arrived=-1f
            cx=if(easy&&shots<2)180f else 91f+random.nextFloat()*178f
            cy=79f+random.nextFloat()*27f
        }
        if(!gliding)return
        // Substep friction and wall rebounds independently of rendering frequency.
        val n=ceil(dt*120).toInt().coerceAtLeast(1)
        val d=dt/n
        repeat(n){
            val speed=hypot(vx,vy)
            val loss=drag*d
            val step=if(speed<loss)speed/(2*drag)else d*(1-loss/(2*speed))
            x+=vx*step;y+=vy*step
            if(speed<=loss){
                gliding=false;vx=0f;vy=0f
                val r=hypot(x-cx,y-cy)
                val amount=when{r<=16f->20;r<=36f->14;r<=56f->10;r<=76f->6;else->1}
                points+=amount
                tell(if(amount==20)"正中圆心！ +20" else "距圆心 ${r.roundToInt()}  ·  +$amount 分",1.61f)
                arrived=time+1.11f
                if(shots==end&&points>=target)prize=mapOf("松果" to 2,"羊毛" to (if(easy)1 else 2))
                return
            }
            val f=(speed-loss)/speed
            vx*=f;vy*=f
            if(x<=24f||x>=336f){x=x.coerceIn(24f,336f);vx*=-.81f}
            if(y<=19f||y>=341f){y=y.coerceIn(19f,341f);vy*=-.81f}
            if(!easy){
                val len=hypot(x-obstacleX,y-obstacleY)
                if(len<33f&&len>0f){
                    val a=(x-obstacleX)/len;val b=(y-obstacleY)/len
                    val proj=min(0f,a*vx+b*vy)
                    x=obstacleX+33f*a;y=obstacleY+33f*b
                    vx-=1.87f*proj*a;vy-=1.87f*proj*b
                }
            }
        }
    }
    override fun goal()="$points / $target 分  ·  已投 $shots / $end"
    override fun advice()=if(easy)"按住冰壶向下拉，虚线尽头是预计停点，松手发射。" else "向后拉住冰壶，避开冰柱，试着利用两侧的反弹。"
}

