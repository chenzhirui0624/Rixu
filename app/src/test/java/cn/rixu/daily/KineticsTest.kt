package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
import kotlin.random.Random

class KineticsTest {
    @Test fun gesturesCoalesceWithinEachGestureAndRespectCommands(){
        val g=Gestures()
        repeat(180){g.push("look",.0009f,.0001f)}
        g.push("reset",0f,0f);g.push("look",-.04f,.11f)
        repeat(4){g.push("zoom",.95f,0f)}
        val first=g.poll()!!
        assertEquals("look",first.mode)
        assertEquals(.162f,first.u,.0001f)
        assertEquals("reset",g.poll()!!.mode)
        assertEquals(-.04f,g.poll()!!.u,.00001f)
        assertEquals(.95f.pow(4),g.poll()!!.u,.00001f)
        g.push("look",Float.NaN,0f)
        assertNull(g.poll())
    }
    @Test fun cameraConvergesAcrossRefreshRatesAndNeverSnapsThroughTheLongArc(){
        for(hz in listOf(12,24,30,60,90,120,144)){
            val rig=OrbitRig();val dt=1f/hz
            rig.set(TAU-.09f,.6f,.9f)
            val start=rig.angle
            rig.aim(.09f,.6f,1f)
            assertEquals(0f,turnGap(start,rig.angle),.00001f)
            repeat(hz){rig.advance(dt)}
            assertTrue(rig.idle());assertEquals(.09f,rig.angle,.0001f)
            rig.drag(-PI/4.2f,-.8f)
            rig.pinch(.23f)
            repeat(hz*2){
                val a=rig.angle
                rig.advance(dt)
                assertTrue(abs(turnGap(a,rig.angle))<=13.81f*min(.043f,dt))
                assertTrue(rig.pitch in .205f..1.186f&&rig.zoom in .51f..1.48f)
            }
            assertTrue(rig.idle());assertEquals(.09f+PI,rig.angle,.0001f)
        }
    }
    @Test fun aStallDoesNotLeapOrReplayHiddenTime(){
        val clock=StepClock()
        var ns=1_000_000_000L
        clock.tick(ns,true)
        ns+=85_000_000
        var seconds=clock.tick(ns,false)
        assertTrue(seconds in .016f.. .041f)
        repeat(14){ns+=16_666_667;seconds+=clock.tick(ns,false)}
        assertEquals(.085f+14f/60,seconds,.00001f)
        assertTrue(clock.tick(ns+3_000_000_000,false)<.02f)
        val a=turnTo(.01f,-PI+.01f,.11f,18f,12f)
        assertTrue(abs(a-.01f)<=.601f)
    }
    @Test fun speedAndTravelAgreeAtDifferentFrameRates(){
        for(fps in listOf(15,24,30,60,120)){
            val d=TrailDrive()
            var x=0f;var z=5.2f
            repeat(fps){
                d.step(7,x,z,0f,-1f,0f,3.36f,emptyList(),0,1f/fps,false)
                x=d.x;z=d.z
            }
            assertEquals(5.2f-3.36f*(1f-1/24f),z,.001f)
            d.step(7,x,z,0f,0f,0f,3.36f,emptyList(),0,.045f,false)
            assertEquals(z,d.z,0f)
        }
    }
    @Test fun everyAutoRouteWorksAcrossStutters(){
        val d=TrailDrive()
        var count=0
        for(i in places.indices){
            val p=places[i]
            for(s in sites[i]){
                val path=s.routeFrom(i,p.spawnX,p.spawnZ)
                var x=p.spawnX;var z=p.spawnZ;var cursor=0
                var step=0
                while(cursor<path.size&&step<560){
                    val dt=when(++step%12){1->.074f;3->.041f;7->.009f;else->.0167f}
                    d.step(i,x,z,0f,0f,0f,3.36f,path,cursor,dt,false)
                    x=d.x;z=d.z;cursor=d.cursor
                    assertTrue("area $i @ $x,$z",walkable(i,x,z))
                    assertTrue(d.distance<=3.36f*dt+.0002f)
                }
                assertEquals("area $i -> ${s.key}",path.size,cursor)
                assertTrue("$i ${s.key}",s.arrived(x,z));d.stop();count++
            }
        }
        println("Motion routes completed: $count")
        assertTrue(count>100)
    }
    @Test fun mixedLoadManualMovementRespectsNarrowCorners(){
        val r=Random(172921)
        val d=TrailDrive()
        for(i in places.indices){
            var x=places[i].spawnX;var z=places[i].spawnZ
            var theta=0f
            repeat(3800){n->
                if(n%21==0)theta=(r.nextFloat()-.5f)*TAU
                val t=if(n%30==3).076f else .009f+r.nextFloat()*.033f
                d.step(i,x,z,0f,-1f,theta,4.12f,emptyList(),0,t,false)
                assertTrue("step $n scene $i",walkable(i,d.x,d.z))
                assertTrue(d.distance<=4.12f*t+.00015f)
                x=d.x;z=d.z
            }
            d.stop()
        }
    }
}
