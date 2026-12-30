package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class DialogueMotionTest {
    @Test fun greetingsAnswersStoriesAndGiftsSettleIntoListening(){
        var samples=0
        for(id in locals.indices){
            val p=DialogueMotion(id)
            fun fields()=floatArrayOf(p.nod,p.tilt,p.mention,p.receive,p.smile,p.mouth)
            for(fps in listOf(15,24,30,60,90,120))for(reduced in listOf(true,false))for(line in Reply.entries){
                p.reset()
                p.respond(line)
                val high=FloatArray(6)
                repeat(fps*4){
                    val prior=fields()
                    p.advance(0f,true,reduced)
                    assertArrayEquals(prior,fields(),0f)
                    p.advance(1f/fps,true,reduced)
                    val z=fields()
                    for(k in z.indices){
                        assertTrue(z[k].isFinite())
                        high[k]=maxOf(high[k],abs(z[k]))
                        if(k>=2)assertTrue(z[k] in 0f..1f)
                    }
                    samples++
                }
                val gift=line==Reply.THANKS||line==Reply.FAVOURITE
                val amount=if(reduced).40f else 1f
                assertTrue(high[0] in 3.55f*amount..9.0f*amount)
                assertTrue(high[5] in .64f*amount..amount+.0001f)
                assertEquals(line==Reply.STORY,high[2]>.70f*amount)
                assertEquals(gift,high[3]>.78f*amount)
                assertEquals(gift,high[4]>.36f*amount)
                if(line==Reply.FAVOURITE)assertTrue(high[4]>.72f*amount)
                assertArrayEquals(FloatArray(6),fields(),0f)
                p.advance(.1f,true,reduced)
                assertArrayEquals(FloatArray(6),fields(),0f)
                p.advance(.1f,false,reduced)
                repeat(fps){p.advance(1f/fps,true,reduced)}
                assertTrue(fields().any{abs(it)>.001f})
                repeat(2*fps){p.advance(1f/fps,false,reduced)}
                assertArrayEquals(FloatArray(6),fields(),0f)
            }
        }
        println("Reply motion samples=$samples")
    }

    @Test fun closingTheConversationCancelsAnUnfinishedGesture(){
        for(kind in Reply.entries)for(id in locals.indices){
            val p=DialogueMotion(id)
            p.respond(kind)
            repeat(26){p.advance(1/50f,true,false)}
            p.respond(Reply.STORY)
            repeat(8){p.advance(1/30f,true,false)}
            repeat(48){p.advance(1/30f,false,false)}
            assertEquals(0f,abs(p.tilt)+abs(p.nod)+p.mention+p.receive+p.smile+p.mouth,0f)
        }
    }
}
