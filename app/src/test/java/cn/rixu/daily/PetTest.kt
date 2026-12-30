package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test
class PetTest {
    @Test fun everyInteractionReachable(){
        assertEquals(12,places.size)
        val failed=mutableListOf<String>()
        places.forEachIndexed{i,p->
            assertTrue(p.name,walkable(i,p.spawnX,p.spawnZ))
            for(item in sites[i]){
                val route=TrailFinder.find(i,p.spawnX,p.spawnZ,item.x,item.z)
                val last=route.lastOrNull()?:V(p.spawnX,0f,p.spawnZ)
                if(item.distance(last.x,last.z)>item.reach+.01f)failed+=p.name+item.label
                assertTrue(p.name+item.label,route.all{walkable(i,it.x,it.z)})
            }
        }
        assertEquals(emptyList<String>(),failed)
    }
    @Test fun harvestWhileAway(){
        val pet=Pet().visit(3)
        val start=1_000_000L
        val planted=pet.sow(0,"萝卜",start)
        assertEquals(3,planted.count("萝卜种子"));assertEquals(planted,planted.sow(0,"番茄",start))
        assertEquals(1,planted.plots.first().phase(start+DAY))
        val watered=planted.water(0,start+300)
        assertEquals(watered,watered.pick(0,start+49000))
        val result=watered.visit(2).recordFish(0,22).visit(3).pick(0,start+51000)
        assertEquals(2,result.count("萝卜"));assertEquals(4,result.count("萝卜种子"))
        assertEquals(1,result.count(species[0]));assertEquals(22,result.records["最长"+species[0]])
        assertEquals(22,result.recordFish(0,17).records["最长"+species[0]])
        assertEquals(result,result.pick(0,start+DAY))
        val lower=result.copy(food=15).feed("萝卜")
        assertTrue(lower.food>15&&lower.count("萝卜")==1)
        assertEquals(0,lower.sell("萝卜",3).count("萝卜"))
        val now=result.gather("apple",start)
        assertEquals(now,now.gather("apple",start+34500))
        assertEquals(2,now.gather("apple",start+35100).count("苹果"))
    }
    @Test fun timingAndSkill(){
        val early=FishingRound(0);early.cast();early.hook();assertEquals(5,early.stage)
        val loose=FishingRound(10);loose.stage=2;loose.hook()
        repeat(150){loose.update(.033f)};assertEquals(5,loose.stage)
        val all=mutableSetOf<Int>()
        for(i in 0..99){
            val round=FishingRound(i)
            round.stage=2;round.hook()
            repeat(170){round.reeling=round.tension<.52f;round.update(.033f)}
            assertEquals(4,round.stage);all+=round.speciesIndex
        }
        assertEquals(5,all.size)
    }
    @Test fun noPhantomSpending(){
        val p=Pet(coins=9)
        assertEquals(p,p.buy("小鱼缸",14))
        val res=p.buy("花窗台灯",8);assertTrue("花窗台灯" in res.active&&res.coins==1)
        val rich=res.copy(coins=30)
        assertEquals(rich,rich.buy("花窗台灯",8))
        val made=p.inc("星尘",2).inc("月芽").make("星辉药水")
        assertEquals(1,made.count("星辉药水"));assertEquals(0,made.count("月芽"));assertEquals(0,made.count("星尘"))
        assertEquals(made,made.make("星辉药水"))
        assertTrue(localPetReply(p,"你叫什么",emptyList()).first.contains(p.name))
    }
}
