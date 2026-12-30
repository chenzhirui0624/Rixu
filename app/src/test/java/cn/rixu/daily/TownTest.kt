package cn.rixu.daily

import java.time.LocalDate
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class TownTest{
    @Test fun countersAreApproachedFromTheAisle(){
        val counters=sites.indices.flatMap{area->sites[area].filter{it.standZ!=it.z}.map{area to it}}
        assertEquals(setOf("market","shop","boutique"),counters.map{it.second.key}.toSet())
        for((area,site) in counters){
            val rear=site.z-when(site.key){"shop"->1.55f;"market"->1.8f;else->1.9f}
            assertTrue(site.key,walkable(area,site.x,rear))
            assertFalse(site.arrived(site.x,rear))
            assertFalse(site.arrived(site.x,rear,true))
            val path=site.routeFrom(area,site.x,rear)
            assertTrue(path.size>=3)
            var x=site.x;var z=rear
            for(p in path){
                assertTrue(TrailFinder.clear(area,x,z,p.x,p.z))
                x=p.x;z=p.z
            }
            assertEquals(site.standZ,z,.005f)
            assertTrue(site.arrived(x,z))
            assertEquals(site,nearestSite(area,x,z))
        }
    }
    @Test fun farmCounterHidesBehindTheCatNotInFront(){
        val g=GardenArt(3).apply{buildScene()}
        val sections=Geo::class.java.getDeclaredField("sections").apply{isAccessible=true}.get(g) as List<*>
        val counter=sections.filterIsInstance<Foreground>().single{abs(it.x-5.7f)<.01f&&abs(it.z-1.81f)<.01f}
        assertTrue(counter.obscures(5.7f,.25f,0f,1f,7f,.64f))
        assertFalse(counter.obscures(5.7f,3.52f,0f,1f,7f,.64f))
        assertTrue(counter.obscures(5.7f,3.52f,0f,-1f,7f,.64f))
    }

    @Test fun routesBetweenEveryPair(){
        var pairs=0
        for((i,area) in places.withIndex()){
            val landings=sites[i].map{s->
                val r=s.routeFrom(i,area.spawnX,area.spawnZ)
                r.lastOrNull()?:V(area.spawnX,0f,area.spawnZ)
            }
            for(from in landings)for(dest in sites[i]){
                val line=dest.routeFrom(i,from.x,from.z)
                var px=from.x;var pz=from.z
                for(at in line){
                    assertTrue(TrailFinder.clear(i,px,pz,at.x,at.z))
                    val n=ceil(hypot(at.x-px,at.z-pz)/.02f).toInt().coerceAtLeast(1)
                    for(j in 1..n){
                        val t=j.toFloat()/n
                        if(!walkable(i,mix(px,at.x,t),mix(pz,at.z,t)))fail("${area.name} cut $px,$pz -> $at")
                    }
                    px=at.x;pz=at.z
                }
                assertTrue("${area.name} $from > ${dest.key} at $px,$pz",dest.distance(px,pz)<dest.reach-.025f)
                pairs++
            }
        }
        println("Total markers ${sites.sumOf{it.size}}. Pairs $pairs")
        assertTrue(pairs>650)
    }
    @Test fun treesBetweenTheCameraAndFriend(){
        val tree=Foreground(0,120,-2f,2.5f,.66f,.63f,4.6f)
        assertFalse(tree.obscures(0f,0f,0f,1f,8f,.4f))
        assertTrue(tree.obscures(-2f,0f,0f,1f,8f,.4f))
        tree.update(false,.03f);assertEquals(1f,tree.opacity,.001f)
        tree.update(true,.04f);assertTrue(tree.opacity in .1f.. .9f)
        repeat(7){tree.update(true,.03f)}
        assertEquals(0f,tree.opacity,.001f)
        repeat(7){tree.update(false,.03f)}
        assertEquals(1f,tree.opacity,.001f)
        assertFalse(tree.obscures(-2f,4f,0f,1f,8f,.4f))
    }
    @Test fun nearbyOcclusion(){
        val back=Foreground(0,6,0f,-4.22f,5.2f,.54f,5.19f)
        assertTrue(back.obscures(0f,0f,0f,-1f,9f,.4f))
        assertFalse(back.obscures(0f,0f,0f,1f,9f,.4f))
        assertFalse(back.obscures(0f,0f,1f,0f,9f,.4f))
        val tree=Foreground(0,6,1.29f,0f,1.7f,1.7f,4.8f,true)
        assertTrue(tree.obscures(0f,0f,-1f,0f,4.91f,2.5f))
        assertFalse(tree.obscures(0f,0f,-1f,0f,8f,.39f))
        for(i in 0..64){
            val a=i*TAU/64
            val sx=sin(a);val sz=cos(a)
            assertTrue(sightline(sx*1.58f,sz*1.58f,sx,sz,.61f,1.92f)>.91f)
            assertTrue(sightline(sx*1.97f,sz*1.97f,sx,sz,.55f,1.6f)>.59f)
            assertEquals(0f,sightline(-sx*1.97f,-sz*1.97f,sx,sz,.55f,1.6f),.0001f)
            assertEquals(0f,sightline(sz*1.97f,-sx*1.97f,sx,sz,.55f,1.6f),.0001f)
        }
    }
    @Test fun hazards(){
        assertFalse(walkable(1,-3.7f,-1.51f))
        assertFalse(walkable(7,1.5f,-1.5f))
        assertFalse(TrailFinder.clear(7,-2.8f,1.4f,0f,-3.5f))
        assertTrue(TrailFinder.clear(7,0f,2f,0f,-4f))
        assertFalse(walkable(2,.6f,-.6f))
        assertFalse(walkable(0,7.8f,-3.15f))
        assertFalse(walkable(0,Float.NaN,0f))
        for((i,scene) in sites.withIndex())for(site in scene){
            if(site.key.startsWith("local")||site.key.startsWith("stamp"))
                assertFalse(walkable(i,site.x,site.z))
        }
        val box=Solid(0f,0f,1f,1f)
        assertTrue(box.crosses(.964f,1.02f,1.02f,.966f))
        assertFalse(box.crosses(-1.01f,.4f,-1.01f,1.4f))
    }
    @Test fun randomSweepsNeverCrossBlockedCells(){
        val r=kotlin.random.Random(6517)
        var accepted=0
        for(area in places.indices){
            repeat(8800){
                val x=(r.nextFloat()-.5f)*16f;val z=(r.nextFloat()-.5f)*16f
                if(!walkable(area,x,z))return@repeat
                val a=(r.nextFloat()-.5f)*16f;val b=(r.nextFloat()-.5f)*16f
                if(!TrailFinder.clear(area,x,z,a,b))return@repeat
                val n=kotlin.math.ceil(kotlin.math.hypot(a-x,b-z)/.031f).toInt()
                for(i in 1 until n){
                    val t=i.toFloat()/n
                    if(!walkable(area,mix(x,a,t),mix(z,b,t)))fail("$area: $x,$z to $a,$b crosses a solid")
                }
                accepted++
            }
        }
        println("Clear segments checked independently: $accepted / ${places.size*8800}")
        assertTrue(accepted>3000)
    }
    @Test fun legacyAndEvents(){
        val p=codec.decodeFromString<Pet>("""{"scene":2,"coins":37,"active":["格子靠垫"],"bag":{"苹果":3},"records":{"金翅鳟":1}}""").entryTown()
        assertEquals(37,p.coins)
        assertTrue(p.has("金翅鳟")&&p.has("苹果"))
        assertEquals(p,codec.decodeFromString<Pet>(codec.encodeToString(p)))
        assertTrue(p.sensibleTown())
        assertFalse(p.copy(town=p.town.copy(bond=listOf(0))).sensibleTown())
        assertFalse(p.copy(town=p.town.copy(orders=listOf(2,2,3))).sensibleTown())
        assertEquals(p,p.claim("story:0"))
        assertEquals(p,p.talk(0,1,0))
        val start=p.talk(0,0,1)
        assertEquals(start,start.talk(0,0,0))
        assertEquals(6,start.affinity(0))
        assertEquals(start,start.invite(0))
        val c=start.claim("story:0")
        assertEquals(1,c.town.story);assertEquals(c,c.claim("story:0"))
        val paid=c.claim("story:1")
        assertEquals(2,paid.count("苹果"));assertEquals(paid,paid.claim("story:1"))
        assertTrue(paid.reminisce(0)!!.contains(locals[0].talks[0].right))
        val given=paid.present(0,"苹果",100000L)
        assertEquals(given,given.present(0,"苹果",101999L))
        assertEquals(0,given.invite(0).town.buddy)
        assertTrue(given.memento(0).unlocked.contains(locals[0].gift))
    }
    @Test fun everyQuestAndAtlasSpotValid(){
        assertEquals(30,festival.size);assertEquals(18,sideStories.flatten().size)
        assertEquals(33,ribbonBook.size)
        assertEquals(6,locals.size);assertEquals(12,places.size)
        val goals=(festival+sideStories.flatten()).flatMap{it.needs}+ribbonBook.map{it.goal}+(0..11).flatMap{dailyList(LocalDate.now().plusDays(it.toLong()))}.flatMap{it.line.needs}
        for(step in goals){
            assertTrue(step.toString(),step.goal>0)
            if(step.spot.startsWith("@"))assertTrue(step.spot,step.spot in listOf("@map","@play","@tools","@dress","@friends","@recipes","@shop","@bag","@boat","@orders","@atlas","@quests","@pet"))
            else assertNotNull(step.spot,Pet().spot(step.spot))
        }
        for(w in festival+sideStories.flatten())for(k in w.goods().keys)
            assertTrue(k,k in collectables.values||k in ingredients||k in seeds.map{it.name})
    }
    @Test fun townEconomy(){
        var p=Pet(coins=1000)
        val goods=(collectables.values+listOf("暖汤","南瓜","草莓","萝卜","月芽","番茄","苹果派","玉米")).distinct()
        goods.forEach{p=p.inc(it,80)}
        repeat(120){
            val id=p.town.orders[it%3]
            val order=townOrder(id);val before=p
            p=p.doGig(id)
            assertEquals(before.coins+order.price,p.coins)
            order.goods.forEach{(k,n)->assertEquals(before.count(k)-n,p.count(k))}
            assertEquals(p,p.doGig(id))
            assertEquals(3,p.town.orders.map{townOrder(it).goods}.distinct().size)
            assertTrue(p.sensibleTown())
        }
        townTools.forEach{tool->
            for(stage in 0..2){
                p=p.upgrade(tool.name,stage)
                assertEquals(stage+1,p.skill(tool.name));assertEquals(p,p.upgrade(tool.name,stage))
            }
        }
        val w=p.sow(0,"萝卜",100000L).water(0,100000L)
        assertEquals(28,w.plots[0].left(100000L))
        assertEquals(w.count("萝卜")+3,w.pick(0,128000L).count("萝卜"))
        assertEquals(18,p.gather("apple",100000L).waitCollect("apple",100000L))
        val day=LocalDate.of(2026,12,29)
        val yesterday=Pet().activeEvent("钓鱼",90,day)
        assertEquals(1,yesterday.town.daily["钓鱼"])
        val current=yesterday.onDate(day.plusDays(1))
        assertEquals(90,current.town.weekScore)
        assertTrue(current.town.daily.isEmpty())
        assertEquals(0,current.onDate(day.plusDays(7)).town.weekScore)
    }
}

