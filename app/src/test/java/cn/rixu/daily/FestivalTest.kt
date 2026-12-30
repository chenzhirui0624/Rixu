package cn.rixu.daily

import java.time.LocalDate
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class FestivalTest {
    @Test fun playFromANewFileAndSpendOnce(){
        var a=Pet().entryTown()
        var t=now()
        fun gather(key:String,n:Int=1){
            val at=a.spot(key)!!
            repeat(n){
                t+=91000
                a=a.visit(at.first).gather(key,t)
            }
        }
        fun visit(i:Int){a=a.visit(6+i).greet(i).talk(i,0,1)}
        fun story(title:String){
            val step=a.town.story
            val m=a.mainLine()!!
            assertEquals(title,m.line.title)
            assertTrue("$title not ready: "+m.line.next(a),m.line.done(a))
            val before=a
            a=a.claim(m.id)
            assertEquals(step+1,a.town.story)
            assertEquals(a,a.claim(m.id))
            for((k,n) in m.line.goods())assertEquals(before.count(k)-n,a.count(k))
            assertTrue(a.sensibleTown())
            a=codec.decodeFromString(codec.encodeToString(a))
        }
        fun play(i:Int){
            a=a.visit(6+i)
            val game=a.newRun(gameSpots.values.elementAt(i),true,37)
            when(game){
                is WireRun->repeat(25){game.assist()}
                is SailRun->repeat(1300){
                    game.pieces.filter{it.live&&it.kind!=1&&it.y<game.y+4}.maxByOrNull{it.y}?.let{m->game.move(m.x,game.y)}
                    game.tick(.027f)
                }
                is ButterflyRun->repeat(9){
                    game.bugs.first{it.species==game.wanted}.let{b->game.down(b.x,b.y)}
                    repeat(12){game.tick(.065f)}
                }
                is MineRun->repeat(19){game.tap(game.best())}
                is TeaRun->repeat(3){
                    game.chosen=game.base;game.topping=game.extra;game.start()
                    repeat(120){if(game.amount<game.target)game.tick(.03f)}
                    game.release()
                }
                is CurlRun->repeat(4){
                    val dx=game.cx-game.sx;val dy=game.cy-game.sy
                    val f=sqrt(560f/hypot(dx,dy))/5
                    game.down(game.sx,game.sy);game.up(game.sx-dx*f,game.sy-dy*f)
                    repeat(70){game.tick(.05f)}
                }
            }
            assertEquals(game.name,1,game.state)
            a=a.scoreRun(game)
        }
        fun stamp(i:Int){a=a.visit(i).takeStamp(i)}
        fun fish(i:Int){
            val r=FishingRound(16,1500,i,easy=true)
            r.cast();r.stage=2;r.hook()
            repeat(150){r.reeling=r.tension<.56f;r.update(.033f)}
            assertEquals(4,r.stage)
            a=a.visit(listOf(2,7,11)[i]).recordFish(r.speciesIndex,r.size)
        }
        visit(0);story("一封蜡封信")
        gather("apple");story("邮差的早餐")
        stamp(6);story("褪色的邮戳")
        play(0);story("试亮第一盏灯")
        gather("shell");a=a.doGig(2);story("迟来的集市")
        visit(1);story("船舷上的脚印")
        gather("glass");gather("shell");story("瓶子里的海")
        play(1);story("把风装进帆里")
        fish(1);story("海水的颜色")
        stamp(7);story("归航的坐标")
        visit(2);story("会飞的花瓣")
        a=a.visit(3).sowAll("萝卜",t).waterAll(t).pickAll(t+50001L)
        story("收获的日子")
        play(2);story("跟着翅膀走")
        story("一罐春天")
        gather("twig");a=a.upgrade("花洒",0);stamp(8);story("花房的邀请")
        visit(3);story("山腹的回声")
        play(3);story("水晶的缝隙")
        gather("twig");story("旧铁轨换新")
        stamp(5);gather("scope");story("林子里的路标")
        stamp(9);story("山的心跳")
        visit(4);story("穿过云层")
        play(4);story("茶汤里的山")
        gather("apple");a=a.make("苹果派");story("香甜的伴手礼")
        fish(0);stamp(2);stamp(10);story("从湖到天边")
        a=a.visit(1).buy("格子靠垫",5).buy("小鱼缸",14);story("记得多摆一双筷子")
        visit(5);story("雪原末班车")
        play(5);story("越过薄冰")
        gather("spark");gather("pine");stamp(11);story("风灯的记忆")
        a=a.visit(4).reward("星盘",2,3).talk(0,1,0).talk(4,1,1)
        story("把星空装进口袋")
        a=a.visit(6).wishFor(2)
        story("风灯照着回家的路")
        assertEquals(30,a.town.story);assertEquals(12,a.visited.size)
        assertTrue("风灯守望者" in a.unlocked)
        assertNull(a.mainLine())
        val known=a.town.story
        a=a.claimBadge("花溪点灯人")
        assertEquals(known,a.town.story)
        assertTrue("纸灯笼" in a.unlocked)
        assertEquals(a,a.claimBadge("花溪点灯人"))
        a=a.placeDecor(0,"纸灯笼").placeDecor(2,"纸灯笼")
        assertEquals(listOf("","","纸灯笼"),a.town.decor)
        assertEquals(a,a.placeDecor(0,"雪人摆件"))
        val book=Book(pet=a)
        Archive.validate(book)
        assertEquals(book,codec.decodeFromString<Book>(codec.encodeToString(book)))
    }
    @Test fun heartsOrdersAndCollections(){
        val items=collectables.values+seeds.map{it.name}+ingredients.keys
        var p=Pet(coins=2000)
        for(k in items.distinct())p=p.inc(k,128)
        for(i in 0..11)p=p.visit(i).takeStamp(i)
        for(i in species.indices)p=p.recordFish(i,i+24)
        for(k in gameSpots.keys)repeat(10){p=p.completeGame(k,128,true,emptyMap())}
        p=p.copy(town=p.town.copy(seen=p.town.seen+butterflies))
        for(i in 0..11)p=p.reward("收获")
        repeat(30){p=p.doGig(p.town.orders.first())}
        for(i in 0..2){p=p.enlarge(i);assertEquals(i+1,p.town.home);assertEquals(p,p.enlarge(i))}
        for(tool in townTools)for(i in 0..2)p=p.upgrade(tool.name,i)
        for(i in locals.indices){
            p=p.greet(i)
            for(j in 0..2){
                val before=p;p=p.talk(i,j,j%2)
                assertNotEquals("$i / $j",before,p)
                val m=p.errand(i)!!
                assertTrue(m.line.title,m.line.done(p))
                p=p.claim(m.id);assertEquals(p,p.claim(m.id))
            }
            p=p.invite(i).memento(i)
            assertEquals(i,p.town.buddy)
            assertEquals(p,p.memento(i))
            assertTrue(locals[i].gift in p.unlocked)
            assertTrue(friendDecor[i] in p.unlocked)
            assertNull(p.errand(i))
        }
        assertTrue(p.sensibleTown())
        assertEquals(18,p.town.answers.size)
        assertEquals(18,p.town.side.sum())
        Archive.validate(Book(pet=p))
    }
    @Test fun matchingDayAndStalePress(){
        val d=LocalDate.now()
        var a=Pet().onDate(d)
        for(m in dailyList(d)){
            val k=m.line.needs.first().what.substringAfter(':')
            repeat(4){a=a.activeEvent(k,1,d)}
            a=a.claim(m.id,d)
            assertTrue(m.id in a.town.collected)
            assertEquals(a,a.claim(m.id,d))
        }
        val next=a.onDate(d.plusDays(1))
        assertEquals(next,next.claim(dailyList(d).first().id,d))
        assertTrue(next.town.collected.isEmpty())
        a=a.activeEvent("测试",100,d)
        val reward=a.weekGift(a.town.week)
        assertEquals(reward,reward.weekGift(a.town.week))
        assertTrue(reward.town.weekPaid)
    }
}

