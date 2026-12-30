package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test

class FramePacerTest {
    @Test fun burstsAtTheSameAverageDoNotTriggerAnotherCostlyPromotion(){
        val p=FramePacer()
        var now=1_000_000_000L
        var count=0L
        p.observe(now,count,2,7,true)
        repeat(2){
            now+=500_000_000
            count+=5
            p.observe(now,count,2,7,true)
        }
        assertEquals(4,p.level)
        // At 30 fps the baseline is one completion every two ticks. Simulate a
        // single 100 ms gap and four 60 Hz ticks in each two second period.
        // Throughput alone would report a perfect 30 fps during this pattern.
        fun frame(ticks:Int){
            now+=ticks*16_666_667L
            count++
            p.observe(now,count,2,7,true)
        }
        repeat(14){
            frame(6)
            repeat(4){frame(1)}
            repeat(55){frame(2)}
            assertEquals(4,p.level)
        }
        repeat(245){frame(2);if(p.level<4)return}
        fail("did not recover after a clean stretch")
    }

    @Test fun defaultModeBoostsInteractionAndProtectsDetail(){
        val p=FramePacer()
        val sec=1_000_000_000L
        p.observe(1,0,0,1,false)
        assertEquals(15,p.fps)
        p.observe(sec,15,0,1,true,false)
        assertEquals(30,p.fps)
        p.observe(2*sec,45,0,1,true,true)
        assertEquals(60,p.fps)
        p.observe(3*sec,68,0,1,true,true)
        assertEquals(2,p.level)
        p.observe(4*sec,99,0,1,true,true)
        assertEquals(30,p.fps)
        var frames=99L
        repeat(16){frames+=p.fps;p.observe((5L+it)*sec,frames,0,1,true,true)}
        assertEquals(60,p.fps)
        p.observe(21*sec,frames+60,1,1,true,true)
        assertEquals(24,p.fps)
        p.bootstrap(true)
        p.observe(22*sec,frames+84,0,1,true,true)
        assertEquals(30,p.fps)
    }
    @Test fun failedUpgradesBackOffAndARealRecoveryIsStillPossible(){
        val p=FramePacer()
        val step=1_000_000_000L
        var now=step
        var count=0L
        var probes=0
        p.observe(now,count,2,5,true)
        repeat(92){
            now+=step
            count+=minOf(p.fps,30)
            val before=p.level
            p.observe(now,count,2,5,true)
            if(before==4&&p.level==3)probes++
        }
        assertTrue("excessive oscillation: $probes",probes in 2..3)
        assertEquals(4,p.level)
        repeat(113){
            now+=step;count+=p.fps
            p.observe(now,count,2,5,true)
        }
        assertEquals(0,p.level)
        assertEquals(60,p.fps)
    }
    @Test fun pressureRecoversDuringContinuousMapChanges(){
        val p=FramePacer()
        val second=1_000_000_000L
        var now=second;var frames=0L
        p.observe(now,frames,2,3,true)
        repeat(2){now+=second/2;frames+=6;p.observe(now,frames,2,3,true)}
        assertEquals(4,p.level)
        repeat(32){i->
            p.stop()
            now+=170_000_000L // open map, no game frames
            p.observe(now,frames,2,-1,true)
            now+=second/30
            p.observe(now,frames,2,i%12,true)
            repeat(18){now+=second/30;frames++;p.observe(now,frames,2,i%12,true)}
            if(p.level<4)return
        }
        fail("stuck at the lowest resolution through short trips")
    }
    @Test fun intermittentMissesStaySharpButChronicPressureDownshifts(){
        val p=FramePacer()
        val t=1_000_000_000L
        p.observe(t,0,2,7,true)
        assertFalse(p.observe(2*t,52,2,7,true))
        assertFalse(p.observe(3*t,112,2,7,true))
        assertFalse(p.observe(4*t,164,2,7,true))
        assertTrue(p.observe(5*t,216,2,7,true))
        assertEquals(1,p.level)
        assertFalse(p.observe(6*t,268,2,7,true))
        p.stop()
        assertFalse(p.observe(10*t,269,2,7,true))
        assertEquals(1,p.level)
        assertTrue(p.observe(10*t+t/2,289,2,7,true))
        assertEquals(2,p.level)
    }

    @Test fun preservesWholeFrameOnChangesOfScale() {
        for(mode in 0..2)for((w,h) in listOf(1080 to 2340,1920 to 912,1080 to 1080,432 to 1920,320 to 525,210 to 290)){
            var previous=1f
            for(level in 0..4){
                val limit=renderLimit(mode,level)
                val k=renderScale(w,h,limit)
                assertTrue(k>0&&k<=previous)
                assertTrue(maxOf(w,h)*k<=2.14f*limit+.01f)
                assertTrue(minOf(w,h)*k<=limit+.01f)
                assertEquals(k,renderScale(h,w,limit),.000001f)
                previous=k
            }
        }
    }
    @Test fun pacesSixtyAndHighRefreshScreens() {
        for (hz in listOf(60,90,120,144)) {
            for (mode in 0..2)for (fast in listOf(true,false)){
                val p=FramePacer()
                var frames=0L
                for(i in 0 until hz*8){
                    val t=1_000_000_000L+i*1_000_000_000L/hz
                    p.observe(t,frames,mode,0,fast)
                    if(p.due(t))frames++
                }
                assertEquals("mode=$mode display=$hz",8*p.fps.toDouble(),frames.toDouble(),1.0)
                assertEquals(0,p.level)
            }
        }
    }
    @Test fun heavyLoadSettlesAndRecovers(){
        val p=FramePacer()
        p.observe(1,0,2,8,true)
        assertFalse(p.observe(400000001,3,2,8,true))
        assertTrue(p.observe(480000001,3,2,8,true))
        assertEquals(2,p.level)
        assertTrue(p.observe(960000001,8,2,8,true))
        assertEquals(4,p.level)
        p.observe(1000000001,9,2,8,true)
        assertEquals(30,p.fps)
        for(i in 1L..10)p.observe(1000000001+i*1000000000L,9+i*30,2,8,true)
        assertEquals(4,p.level)
        p.observe(12000000001,339,2,8,true)
        assertEquals(3,p.level)
        p.observe(12010000001,339,2,8,true)
        assertEquals(60,p.fps)
    }
    @Test fun cpuFallbackAndRecovery(){
        val p=FramePacer()
        p.bootstrap(true)
        val s=1_000_000_000L
        assertTrue(p.observe(s,0,0,7,true))
        assertEquals(3,p.level)
        for(i in 1L..10)p.observe((i+1)*s,i*30,0,7,true)
        assertEquals(3,p.level)
        p.observe(12*s,330,0,7,true)
        assertEquals(2,p.level)
        for(i in 12L..25)p.observe((i+1)*s,i*30,0,7,true)
        assertEquals(2,p.level)
        p.observe(27*s,754,0,7,true)
        assertEquals(4,p.level)
        p.bootstrap(false)
        assertTrue(p.observe(28*s,755,0,7,true))
        assertEquals(0,p.level)
        assertTrue(p.due(28*s))
        assertTrue(p.due(82*s))
        assertFalse(p.due(82*s+100_000L))
    }
    @Test fun lowersOnGpuDelayAndIgnoresPauseAndIdle(){
        val p=FramePacer()
        p.observe(1,0,0,0,true)
        p.observe(1_000_000_001,11,0,0,true)
        assertEquals(2,p.level)
        p.stop()
        p.observe(26_000_000_001,11,0,0,true)
        assertEquals(2,p.level)
        for(i in 27..45)p.observe(i*1_000_000_000L,i*15L,0,0,false)
        assertEquals(2,p.level)
        for(i in 46..54)p.observe(i*1_000_000_000L,i*30L,0,0,true)
        assertEquals(1,p.level)
        p.observe(55_000_000_000L,1500,1,0,true)
        assertEquals(0,p.level)
    }
}
