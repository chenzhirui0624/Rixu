package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class CompanionCheck {
    @Test fun recoverAfterInvitingOnNarrowPaths(){
        val trail=Footprints()
        var checked=0
        for((area,p) in places.withIndex()){
            fun verify(x:Float,z:Float){
                if(!walkable(area,x,z))return
                trail.reset()
                repeat(22){trail.trace(area,x,z,0f,1f/24)}
                val where="$area $x,$z"
                assertTrue(where,trail.scale>.99f)
                assertTrue(where,walkable(area,trail.x,trail.z))
                assertTrue(where,hypot(x-trail.x,z-trail.z) in 1.82f..2.02f)
                if(!TrailFinder.clear(area,x,z,trail.x,trail.z)){
                    val end=TrailFinder.find(area,trail.x,trail.z,x,z).last()
                    assertTrue("$where via ${trail.x},${trail.z} to $end",hypot(end.x-x,end.z-z)<.05f)
                }
                checked++
            }
            for(s in sites[area]){
                val dest=s.routeFrom(area,p.spawnX,p.spawnZ).last()
                verify(dest.x,dest.z)
            }
            for(i in -32..32)for(j in -32..32)verify(i/4f,j/4f)
        }
        println("Buddy landings and fixture checks $checked")
        assertTrue(checked>15000)
    }
}
