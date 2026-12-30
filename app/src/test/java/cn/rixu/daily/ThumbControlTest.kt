package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test

class ThumbControlTest {
    @Test fun activationRequiresMeasuredPressureAndSufficientDisplayCost(){
        val t=ThumbControl()
        t.window=ThumbControl.Bounds(0f,70f,1080,2112)
        t.target=ThumbControl.Bounds(15f,1440f,305,305)
        assertFalse(t.canDraw(true,396,777))
        t.supported=true
        assertFalse(t.canDraw(false,396,777))
        assertFalse(t.canDraw(true,0,0))
        assertFalse(t.canDraw(true,860,1680))
        assertTrue(t.canDraw(true,396,777))
        assertTrue(t.canDraw(true,516,1008))
        t.window=ThumbControl.Bounds(0f,0f,720,1136)
        assertFalse(t.canDraw(true,320,506))
        t.window=ThumbControl.Bounds(8f,70f,2112,1080)
        assertTrue(t.canDraw(true,777,396))
        t.target=null
        assertFalse(t.canDraw(true,777,396))
    }

    @Test fun restCancelAndHeldCentreNeverCollide(){
        val t=ThumbControl()
        assertEquals(ThumbControl.REST,t.shift)
        t.move(0f,0f)
        assertEquals(0L,t.shift)
        for(dx in listOf(-111.5f,-.01f,0f,93f))for(dy in listOf(-85f,-.33f,0f,103f)){
            t.move(dx,dy)
            val p=t.shift
            assertEquals(dx,Float.fromBits((p ushr 32).toInt()),0f)
            assertEquals(dy,Float.fromBits(p.toInt()),0f)
        }
        t.stop()
        assertEquals(ThumbControl.REST,t.shift)
        t.move(Float.NEGATIVE_INFINITY,3f)
        assertEquals(ThumbControl.REST,t.shift)
        t.move(3f,Float.NaN)
        assertEquals(ThumbControl.REST,t.shift)
    }
}
