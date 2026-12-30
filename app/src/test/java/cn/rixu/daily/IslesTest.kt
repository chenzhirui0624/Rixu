package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class IslesTest{
    @Test fun walkBackFromEveryNavigableTile(){
        var total=0
        for((area,p) in places.withIndex()){
            val stranded=mutableMapOf<String,Int>()
            var legal=0
            for(i in -32..32)for(j in -32..32){
                val x=i/4f;val z=j/4f
                if(!walkable(area,x,z))continue
                legal++
                val home=TrailFinder.find(area,p.spawnX,p.spawnZ,x,z).lastOrNull()
                assertTrue("$area from entrance $x,$z",home!=null&&hypot(home.x-x,home.z-z)<.05f)
                val end=TrailFinder.find(area,x,z,p.spawnX,p.spawnZ).lastOrNull()
                if(end==null||hypot(end.x-p.spawnX,end.z-p.spawnZ)>.1f){
                    val cell="$x,$z"
                    stranded[cell]=(stranded[cell]?:0)+1
                }
            }
            assertTrue("$area stranded tiles $stranded",stranded.isEmpty())
            total+=legal
        }
        println("Reachable grid positions $total")
        assertTrue(total>15000)
    }
    @Test fun companionCanPoseAtEachArrival(){
        val footprint=Footprints()
        var checked=0
        for((area,location) in places.withIndex())for(j in 0..71){
            val dir=j*TAU/72
            val x=location.spawnX;val z=location.spawnZ
            footprint.reset()
            repeat(35){footprint.trace(area,x,z,dir,1/60f)}
            assertTrue("$area angle $j",footprint.scale>.99f)
            assertTrue(TrailFinder.clear(area,x,z,footprint.x,footprint.z))
            assertEquals(1.96f,hypot(x-footprint.x,z-footprint.z),.016f)
            checked++
        }
        assertEquals(864,checked)
    }
    @Test fun reenterEditedMaps(){
        val rng=kotlin.random.Random(4781)
        for((area,p) in places.withIndex()){
            val spawn=V(p.spawnX,0f,p.spawnZ)
            assertEquals(spawn,TrailFinder.landing(area,Float.NaN,Float.POSITIVE_INFINITY))
            assertEquals(spawn,TrailFinder.landing(area,-320f,600f))
            assertEquals(spawn,TrailFinder.landing(area,p.spawnX,p.spawnZ))
            repeat(260){
                val x=rng.nextFloat()*16f-8f;val z=rng.nextFloat()*16f-8f
                val a=TrailFinder.landing(area,x,z)
                assertTrue(walkable(area,a.x,a.z))
                if(walkable(area,x,z)&&TrailFinder.clear(area,x,z,p.spawnX,p.spawnZ))assertEquals(V(x,0f,z),a)
                val end=TrailFinder.find(area,a.x,a.z,p.spawnX,p.spawnZ).last()
                assertTrue(hypot(end.x-p.spawnX,end.z-p.spawnZ)<.05f)
            }
        }
    }
}
