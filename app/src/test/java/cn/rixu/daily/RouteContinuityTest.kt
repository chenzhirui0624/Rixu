package cn.rixu.daily

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

/** Route shortcuts must work with the actual sub-frame steps, including an
 * early interaction at the edge of the previous site's arrival radius. */
class RouteContinuityTest {
    private val random=Random(113)
    private var steps=0L
    private var legs=0
    private val rates=listOf(60,30,24,15,12,120,25,29,51,22)

    private fun runLeg(area:Int,from:V,site:Site,trial:Int):V{
        val drive=TrailDrive()
        val path=site.routeFrom(area,from.x,from.z)
        var x=from.x
        var z=from.z
        var cursor=0
        var stopped=0
        repeat(1200){
            val dt=when{
                trial in rates.indices->1f/rates[trial]
                trial<1000->1f/random.nextInt(20,100)
                else->random.nextDouble(.012,.0755).toFloat()
            }
            drive.step(area,x,z,0f,0f,0f,3.36f,path,cursor,dt,false)
            x=drive.x;z=drive.z;cursor=drive.cursor;steps++
            assertTrue(walkable(area,x,z))
            if(site.arrived(x,z,cursor<path.size)){legs++;return V(x,0f,z)}
            stopped=if(drive.distance<.0004f)stopped+1 else 0
            check(cursor<path.size&&stopped<12){
                "area=$area trial=$trial start=$from goal=${site.key} stopped=($x,$z) via=$path cursor=$cursor"
            }
        }
        error("Never reached ${site.key} from $from")
    }
    @Test fun stampToLanternUnderUnevenCadence(){
        val p=places[6]
        val stamp=stampSite(6)
        val lantern=sites[6].first{it.key=="wires"}
        repeat(6000){i->
            val finish=runLeg(6,V(p.spawnX,0f,p.spawnZ),stamp,i)
            runLeg(6,finish,lantern,i)
        }
        println("Postal route: 6000 trials, $legs legs, $steps steps")
        assertEquals(12000,legs)
    }
    @Test fun betweenAllInteractionPairs(){
        var pairs=0
        for((area,group) in sites.withIndex()){
            val p=places[area]
            val start=V(p.spawnX,0f,p.spawnZ)
            for(a in group)for(b in group){
                if(a===b)continue
                for(test in listOf(0,1,2,3,4,777,2444,3912,5904)){
                    runLeg(area,runLeg(area,start,a,test),b,test)
                }
                pairs++
            }
        }
        println("Interaction pairs: $pairs ordered pairs, $legs legs, $steps steps")
        assertEquals(sites.sumOf{it.size*(it.size-1)},pairs)
    }
    @Test fun playerInsidePlanningMarginCanStillLeave(){
        val start=V(2.708f,0f,-.89f)
        assertTrue(walkable(6,start.x,start.z))
        assertTrue(TrailFinder.clear(6,start.x,start.z,2.66f,-.91f))
        runLeg(6,start,sites[6].first{it.key=="wires"},0)
        assertFalse(TrailFinder.clear(6,start.x,start.z,2.73f,-.89f))
    }
}
