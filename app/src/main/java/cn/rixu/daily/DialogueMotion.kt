package cn.rixu.daily

import kotlin.math.abs
import kotlin.math.max

/** One-shot replies driven by the dialogue, independent of the idle animation. */
internal enum class Reply { HELLO, ANSWER, STORY, THANKS, FAVOURITE }

internal class DialogueMotion(id:Int){
    var nod=0f;private set
    var tilt=0f;private set
    var mention=0f;private set
    var receive=0f;private set
    var smile=0f;private set
    var mouth=0f;private set
    private val tempo=when(id){0->1.06f;1->.97f;2->.91f;3->1.09f;4->.94f;else->1.02f}
    private val side=if(id%2==0)1f else -1f
    private var time=5f
    private var line=Reply.HELLO
    private var engaged=false
    private var moving=false
    fun reset(){
        nod=0f;tilt=0f;mention=0f;receive=0f;smile=0f;mouth=0f
        engaged=false;moving=false;time=5f
    }
    fun respond(kind:Reply){
        engaged=true;moving=true
        line=kind
        // A brief catch of breath lets the cat begin its answering nod.
        time=if(kind==Reply.HELLO)-.26f else -.09f
    }
    private fun beat(centre:Float,radius:Float)=(1f-abs(time-centre)/radius).unitStep()
    fun advance(dt:Float,talking:Boolean,reduced:Boolean){
        if(dt<=0f)return
        if(talking&&!engaged)respond(Reply.HELLO)
        if(!talking)engaged=false
        if(!moving)return
        time=if(talking)time+dt*tempo else 2.3f
        val gift=line==Reply.THANKS||line==Reply.FAVOURITE
        val joy=line==Reply.FAVOURITE
        val tell=line==Reply.STORY
        val emphasis=if(reduced).40f else 1f
        val effort=beat(.39f,.32f)
        val second=beat(.88f,.30f)
        val bow=when(line){
            Reply.HELLO->4.6f*effort
            Reply.ANSWER->7.3f*effort+4.2f*second
            Reply.STORY->-3.6f*effort+5.1f*beat(1.18f,.34f)
            Reply.THANKS->8.7f*beat(.64f,.43f)
            Reply.FAVOURITE->-4.7f*effort+8.1f*second
        }
        val hand=if(gift)beat(if(joy).82f else .69f,.68f)else 0f
        val gesture=if(tell)beat(.79f,.71f)else 0f
        val closeness=when{
            joy->.93f*beat(.89f,.35f)
            gift->.63f*beat(.65f,.24f)
            else->0f
        }
        // Two short phrases with a pause, never an endless speaking loop.
        val syllables=max(beat(.23f,.143f),.73f*beat(.49f,.11f))
        val end=max(.84f*beat(.86f,.15f),if(tell||joy)beat(1.17f,.14f)else 0f)
        val k=ease(17f,dt)
        nod=mix(nod,emphasis*bow,k)
        tilt=mix(tilt,emphasis*side*(if(tell)6.8f*gesture else -3.65f*second),k)
        mention=mix(mention,emphasis*gesture,k)
        receive=mix(receive,emphasis*hand,k)
        smile=mix(smile,emphasis*closeness,k)
        mouth=mix(mouth,emphasis*max(syllables,end),ease(28f,dt))
        if(time>1.98f&&abs(nod)<.004f&&abs(tilt)<.004f&&receive<.001f&&mention<.001f){
            nod=0f;tilt=0f;mention=0f;receive=0f;smile=0f;mouth=0f
            moving=false
        }
    }
}
