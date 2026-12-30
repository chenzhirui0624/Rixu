package cn.rixu.daily

import org.junit.Test
import org.junit.Assert.*
import kotlin.math.*
import kotlin.random.Random
import kotlinx.serialization.encodeToString

class ArcadeTest {
    @Test fun allWiresSolvable(){
        for(k in 0..599){
            val game=WireRun(k%2==0,k%6,k)
            assertTrue(game.lamps<game.tiles.size)
            for(j in game.tiles.indices)repeat(3){if(game.tiles[j]!=game.solution[j])game.turn(j)}
            assertEquals(1,game.state)
            assertEquals(game.tiles.size,game.lamps)
            assertTrue(game.points>0)
            assertEquals(1,game.prize["灯芯草"])
        }
        val a=WireRun(true,4,615)
        repeat(26){a.assist()}
        assertEquals(1,a.state)
        val b=WireRun(false,4,319)
        repeat(120){b.turn(0)}
        assertEquals(2,b.state)
    }
    @Test fun mineAndBlast(){
        for(k in 1..80){
            val game=MineRun(k%2!=0,k%6,k)
            while(game.state==0){
                val i=game.best()
                if(game.group(i).size<5&&game.blasts>0){game.armed=true;game.tap(14)}else game.tap(i)
            }
            assertEquals("seed $k",1,game.state);assertTrue(game.prize.getValue("赤铜")>=2)
        }
        val expert=MineRun(false,4,101,3,true)
        assertEquals(24,expert.turns)
        val raw=expert.gems.clone();expert.tap(-1);assertArrayEquals(raw,expert.gems)
        expert.armed=true;expert.tap(7);assertEquals(23,expert.turns)
        assertTrue(expert.bestGroup>=9)
        val poor=MineRun(false,5,721)
        while(poor.state==0)poor.tap(poor.gems.indices.filter{poor.group(it).size>=2}.minByOrNull{poor.group(it).size}!!)
        assertEquals(2,poor.state);assertEquals(1,poor.prize["赤铜"])
    }
    @Test fun seaSurvivalAndBirds(){
        for(k in 0..18){
            val game=SailRun(k%2==0,k%6,k)
            repeat(2000){game.tick(.05f)}
            assertTrue(game.moored)
            assertEquals(0,game.mail);assertEquals(0,game.wave);assertEquals(0,game.state)
            repeat(3200){
                val mail=game.pieces.filter{it.live&&it.kind!=1&&it.y<game.y+6}.maxByOrNull{it.y}
                if(mail!=null)game.move(mail.x,game.y)
                game.tick(.016f)
            }
            assertEquals("seed $k ${game.mail}",1,game.state)
            val after=game.time;game.tick(.05f);assertEquals(after,game.time,.001f)
            assertTrue("海玻璃" in game.prize)
        }
        val miss=SailRun(false,3,18)
        miss.down(42f,272f);repeat(1000){miss.tick(.04f)}
        assertEquals(2,miss.state)
        val set=mutableSetOf<String>()
        for(k in 0..55){
            val game=ButterflyRun(k%2==0,k%6,k)
            repeat(22){
                val b=game.bugs.find{it.species==game.wanted}!!
                game.down(b.x,b.y)
                repeat(11){game.tick(.072f)}
            }
            assertEquals(1,game.state)
            val result=Pet().scoreRun(game)
            assertTrue(result.town.seen.containsAll(game.notes));set.addAll(game.notes)
            assertEquals(1,result.stat("完成花间寻蝶"))
        }
        assertEquals(butterflies.toSet(),set)
        val expired=ButterflyRun(false,0,89)
        repeat(900){expired.tick(.055f)}
        assertEquals(2,expired.state)
    }
    @Test fun pouring(){
        for(k in 0..60){
            val g=TeaRun(k%2==0,k%6,k,true)
            g.start();assertFalse(g.pouring)
            while(g.state==0&&g.time<45){
                g.down(g.base*112f+46f,207f)
                g.down(g.extra*112f+46f,264f)
                g.down(156f,327f)
                assertTrue(g.pouring)
                repeat(200){if(g.amount<g.target)g.tick(.014f)}
                g.up(157f,327f)
            }
            assertEquals(1,g.state)
            assertEquals(g.count,g.perfect)
            assertEquals(g.count,g.bonus)
            val p=Pet().scoreRun(g)
            assertEquals(15+g.bonus+if(g.easy)4 else 8,p.coins)
        }
        val wait=TeaRun(false,4,21)
        wait.chosen=wait.base;wait.topping=wait.extra;wait.start()
        wait.tick(.07f);wait.cancel();assertFalse(wait.pouring)
        repeat(1300){wait.tick(.06f)}
        assertEquals(2,wait.state)
    }
    @Test fun physicsIndependentOfDrawRate(){
        for(dt in listOf(.0083f,.0167f,.0333f,.0667f)){
            val game=CurlRun(true,0,89)
            repeat(4){
                val distance=hypot(game.cx-game.sx,game.cy-game.sy)
                val pull=sqrt(2*game.drag*distance)/5
                val tx=game.sx-(game.cx-game.sx)*pull/distance
                val ty=game.sy-(game.cy-game.sy)*pull/distance
                game.down(180f,257f);game.move(tx,ty);game.up(tx,ty)
                assertTrue(game.gliding)
                repeat(ceil(3f/dt).toInt()){game.tick(dt)}
            }
            assertEquals(1,game.state);assertEquals(80,game.points)
        }
        val g=CurlRun(false,5,84)
        g.down(180f,257f);g.up(211f,311f)
        repeat(100){g.tick(.019f);assertTrue(g.x in 24f..336f);assertTrue(g.y in 19f..341f)}
        repeat(160){g.tick(.019f)}
        assertFalse(g.gliding)
        assertEquals(1,g.shots)
    }
    @Test fun fishAtEveryWater(){
        val found=mutableSetOf<Int>()
        for(region in 0..2)for(rod in 0..3)for(roll in 0..99){
            val f=FishingRound(roll,100,region,rod,true,true)
            f.bait=roll%2==0
            f.stage=2;f.hook()
            repeat(160){f.reeling=f.tension<.5f;f.update(.033f)}
            assertEquals(4,f.stage)
            assertTrue(f.speciesIndex in region*5 until region*5+5)
            val p=Pet().recordFish(f.speciesIndex,f.size)
            assertEquals(1,p.stat("钓鱼"))
            if(region>0)assertEquals(1,p.stat(if(region==1)"海钓" else "冰钓"))
            found+=f.speciesIndex
        }
        assertEquals(15,found.size)
        assertEquals(4,FishingRound(84,100,0,3).apply{bait=true}.speciesIndex)
        assertTrue(FishingRound(90,100,0,3).reelSpeed>FishingRound().reelSpeed)
    }
    @Test fun companionSeparation(){
        val follower=Footprints()
        val random=Random(8297)
        for(i in places.indices){
            var x=places[i].spawnX;var z=places[i].spawnZ
            var angle=0f
            repeat(4000){
                if(it%28==0)angle=random.nextFloat()*TAU
                val a=x+sin(angle)*.142f;val b=z+cos(angle)*.142f
                if(TrailFinder.clear(i,x,z,a,b)){x=a;z=b}else angle+=PI*.38f
                follower.trace(i,x,z,angle,.043f)
                assertTrue(walkable(i,follower.x,follower.z))
                if(follower.scale>.025f)assertTrue(hypot(x-follower.x,z-follower.z)>=1.08f+.735f*follower.scale)
            }
        }
    }
}

