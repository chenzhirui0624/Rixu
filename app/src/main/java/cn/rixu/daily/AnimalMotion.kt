package cn.rixu.daily

import kotlin.math.*

/** Distance-driven contact cycle. During stance the foot moves back at ground
 * speed. A cubic return stroke matches the same velocity at both boundaries. */
internal class FootCycle {
    var offset=0f;private set
    var lift=0f;private set
    var planted=true;private set
    fun at(turns:Float,length:Float,stance:Float,amplitude:Float){
        val phase=turns-floor(turns)
        planted=phase<=stance
        val u=if(planted)0f else (phase-stance)/(1f-stance)
        offset=(stance*.5f-phase+u*u*(3f-2f*u))*length
        val arc=4f*u*(1f-u)
        lift=arc*arc*amplitude
    }
}

/** Keep a planted foot at its last world position until toe-off. The small
 * reach limit lets a foot yield on a hairpin, then centers it while raised. */
internal class FootContact(private val across:Float,private val along:Float){
    var side=0f;private set
    var forward=0f;private set
    private var locked=false
    private var anchorX=0f;private var anchorZ=0f
    fun reset(){locked=false;side=0f;forward=0f}
    fun align(x:Float,z:Float,s:Float,c:Float,size:Float,lateral:Float,distance:Float,plant:Boolean,dt:Float){
        if(dt<=0f)return
        if(plant&&locked){
            val dx=(anchorX-x)/size;val dz=(anchorZ-z)/size
            side=(dx*c-dz*s-lateral).coerceIn(-across,across)
            forward=(dx*s+dz*c-distance).coerceIn(-along,along)
        }else if(side!=0f||forward!=0f){
            val k=exp(-24f*dt)
            side*=k;forward*=k
            if(abs(side)<.00015f)side=0f
            if(abs(forward)<.00015f)forward=0f
        }
        locked=plant
        if(plant){
            anchorX=x+size*(c*(lateral+side)+s*(distance+forward))
            anchorZ=z+size*(c*(distance+forward)-s*(lateral+side))
        }
    }
}

/** A stationary animal pivots by shifting weight from side to side. Use the
 * actual turn through the last frame so extra renders never create foot taps. */
internal class PivotSteps{
    private var phase=.067f
    private var amplitude=0f
    var weight=0f;private set
    fun reset(){phase=.067f;amplitude=0f;weight=0f}
    fun update(turn:Float,dt:Float,available:Float){
        if(dt<=0f)return
        val angle=abs(turn)
        val target=available*((angle/dt-.38f)/2.8f).unitStep()
        amplitude=mix(amplitude,target,ease(if(target>amplitude)24f else 17f,dt))
        if(amplitude<.001f){weight=0f;amplitude=0f;return}
        phase=(phase+min(.23f,angle*.369f))%1f
        weight=sin(phase*TAU)*amplitude
    }
    fun raised(sign:Float)=max(0f,sign*weight).squared()
}

// Stride is in local body units. Smaller indoor poses shorten their step;
// the phase advances further for the same distance travelled.
internal const val CAT_CYCLE=1.036f
internal const val CAT_CONTACT=.408f
internal fun catScale(area:Int)=if(area==1).797f else .862f
internal const val FRIEND_CYCLE=.997f
internal const val FRIEND_VISIBLE=.025f

internal fun blinkAmount(time:Float,duration:Float=.186f):Float{
    if(time<=0f||time>=duration)return 0f
    val f=time/duration
    return if(f<.38f)(f/.38f).unitStep()else ((1f-f)/.62f).unitStep()
}

/** An extra swept fan outside the normal body clearance. A tail moving to one
 * side must also fit when the central rear ray itself is unobstructed. */
internal fun reachGuard(area:Int,x:Float,z:Float,dx:Float,dz:Float,radius:Float):Float{
    fun ok(r:Float):Boolean{
        val tx=x+dx*r;val tz=z+dz*r
        val a=dz*r*.51f;val b=dx*r*.51f
        return TrailFinder.clear(area,x,z,tx,tz)&&
            TrailFinder.clear(area,x,z,tx+a,tz-b)&&TrailFinder.clear(area,x,z,tx-a,tz+b)
    }
    if(ok(radius))return 0f
    var low=0f;var high=radius
    repeat(3){
        val r=(low+high)*.5f
        if(ok(r))low=r else high=r
    }
    return 1f-low/radius
}

internal class CatLeg(val front:Boolean,val side:Float){
    val cycle=FootCycle()
    val contact=FootContact(.051f,.048f)
    val lateral=side*if(front).177f else .201f
    val soleX get()=lateral+contact.side
    val kneeX get()=lateral+contact.side*.47f
    val rootZ=if(front).273f else -.387f
    var rootY=0f
    var kneeY=0f;var kneeZ=0f
    var ankleY=0f;var ankleZ=0f
    var footY=0f;var footZ=0f
    fun solve(top:Float,y:Float,z:Float,fold:Float){
        rootY=top
        footZ=z;footY=y
        ankleY=y+.136f
        ankleZ=z-if(front).044f else .059f
        val down=max(.061f,top-ankleY)
        val advance=ankleZ-rootZ
        val d=sqrt(down*down+advance*advance)
        val reach=if(front).281f else .297f
        val arch=sqrt(max(.0012f,reach*reach-d*d*.25f))
        val flex=if(front)-(.026f+.48f*arch)else .036f+.64f*arch
        val bend=flex*(1f-.53f*fold)
        kneeZ=(rootZ+ankleZ)*.5f+bend*down/d
        kneeY=max(ankleY+.046f,(top+ankleY)*.5f+bend*advance/d)
    }
}

/** All positions are in cat-local coordinates above the floor. The render loop
 * uses the same pose for the paws, limbs, sleeping pose, face and accessories. */
internal class CatMotion {
    // Tangents for the resting tail. First it clears the rump, then curls
    // down beside the hind paw, all within the normal turning envelope.
    private class Arc(lean:FloatArray,side:FloatArray){
        val x=FloatArray(8){sin(side[it])}
        val y=FloatArray(8){cos(side[it])*cos(lean[it])}
        val z=FloatArray(8){cos(side[it])*sin(lean[it])}
    }
    private val guide=Arc(floatArrayOf(-1.20f,-1.13f,-.99f,-.81f,-.29f,.43f,.846f,1.48f),
        floatArrayOf(.31f,.605f,.89f,.96f,.96f,.96f,.87f,.78f))
    private val resting=Arc(floatArrayOf(-1.18f,-1.62f,-2.31f,-3.22f,-3.86f,-4.14f,-4.36f,-4.81f),
        floatArrayOf(.31f,.73f,1.10f,1.02f,.76f,.36f,.08f,-.03f))
    private var canSettle=false
    val legs=Array(4){CatLeg(it<2,if(it%2==0)-1f else 1f)}
    val tailX=FloatArray(9);val tailY=FloatArray(9);val tailZ=FloatArray(9)
    var center=.645f
    var tilt=0f;var roll=0f
    var headHeight=.399f;var headForward=.412f
    var headYaw=0f;var headPitch=0f;var headRoll=0f
    var ears=0f;var lids=0f
    var curl=0f;private set
    var tuck=0f;private set
    private var sleep=0f
    private var greet=0f
    private var eat=0f
    private var nod=0f
    private var rising=0f
    private var airborne=0f
    private var hop=Float.POSITIVE_INFINITY
    private var duration=.706f
    private var lastX=Float.NaN;private var lastZ=Float.NaN;private var lastYaw=Float.NaN
    private var back=0f;private var front=0f
    private val pivot=PivotSteps()
    fun reset(){
        lastX=Float.NaN;curl=0f;tuck=0f;canSettle=false;pivot.reset()
        for(leg in legs)leg.contact.reset()
        sleep=0f;greet=0f;eat=0f;nod=0f;rising=0f;airborne=0f;hop=Float.POSITIVE_INFINITY
    }
    fun start(action:String,seconds:Float){
        if(action=="jump"&&hop>.29f){hop=0f;duration=seconds.coerceIn(.45f,.72f)}
    }
    private fun jump(dt:Float,reduced:Boolean):Float{
        if(!hop.isFinite())return 0f
        hop+=dt
        val u=min(1f,hop/duration)
        val flight=((u-.16f)/.66f).coerceIn(0f,1f)
        val pre=sin(PI*(u/.16f).coerceIn(0f,1f))
        val land=sin(PI*((u-.82f)/.18f).coerceIn(0f,1f))
        airborne=4f*flight*(1f-flight)
        rising=airborne*(1f-2f*flight)
        if(u>=1f)hop=Float.POSITIVE_INFINITY
        return ((if(reduced).195f else .472f)*airborne-.072f*pre-.049f*land)*(1f-.48f*tuck)
    }
    fun animate(area:Int,x:Float,z:Float,yaw:Float,height:Float,size:Float,t:Float,dt:Float,stride:Float,
                run:Float,bend:Float,gesture:String,remaining:Float,portrait:Boolean,reduced:Boolean,
                buddyX:Float=40f,buddyZ:Float=40f){
        val ax=sin(yaw);val az=cos(yaw)
        val turning=if(lastX.isFinite())turnGap(lastYaw,yaw)else 0f
        if(x!=lastX||z!=lastZ||yaw!=lastYaw){
            back=reachGuard(area,x,z,-ax,-az,.534f)
            front=reachGuard(area,x,z,ax,az,.39f)
            lastX=x;lastZ=z;lastYaw=yaw
        }
        val bx=buddyX-x;val bz=buddyZ-z
        val forward=bx*ax+bz*az
        val side=abs(bx*az-bz*ax)
        val buddy=if(side>=1.01f)0f else ((1.94f-abs(forward))/.62f).unitStep()*((1.01f-side)/.62f).unitStep()
        val tailGuard=max(back,if(forward<0f)buddy else 0f)
        val headGuard=max(front,if(forward>0f)buddy else 0f)
        // Tighten on the same frame as contact. Relax progressively on the way out.
        curl=max(tailGuard,curl-ease(8.6f,dt)*(curl-tailGuard))
        tuck=max(headGuard,tuck-ease(9.4f,dt)*(tuck-headGuard))
        val idle=1f-run
        val lessen=if(reduced).45f else 1f
        fun weight(action:String,from:Float,rate:Float,fade:Float):Float{
            val target=if(gesture==action)(remaining/fade).unitStep()else 0f
            val updated=mix(from,target,ease(rate,dt))
            return if(updated<.0005f)0f else updated
        }
        if(gesture=="nap"&&sleep<.0005f){
            canSettle=curl<.018f&&reachGuard(area,x,z,-ax,-az,.848f)==0f&&
                TrailFinder.clear(area,x,z,x+.69f*az-.64f*ax,z-.69f*ax-.64f*az)
        }
        sleep=weight("nap",sleep,if(gesture=="nap")6f else 13f,.52f)
        greet=weight("love",greet,11f,.38f)
        eat=weight("food",eat,10f,.38f)
        nod=weight("nod",nod,13f,.22f)
        val petting=greet*idle
        val chew=eat*idle
        val hopHeight=jump(dt,reduced)
        pivot.update(turning,dt,idle*lessen*(1f-sleep)*(1f-airborne))
        val breath=sin(t*2.31f)
        val weightShift=sin(stride)*run+pivot.weight*.38f
        val bob=lessen*(.012f*breath*idle+(.028f-.024f*cos(2f*stride))*run)
        center=.645f+bob+hopHeight-.216f*sleep-.073f*chew
        roll=lessen*(weightShift*2.65f+bend*run*4.9f-2.8f*petting)
        tilt=lessen*(sin(stride*2f)*run*1.8f+chew*9.2f+sleep*4.8f-rising*24f)
        for(k in legs.indices){
            val leg=legs[k]
            val fore=leg.front
            val turns=stride/TAU+(if(leg.side<0f)0f else .5f)+(if(fore)0f else .505f+.145f*idle)
            leg.cycle.at(turns,CAT_CYCLE,CAT_CONTACT+.142f*idle,.156f)
            val wave=if(k==1)petting*(.89f+.11f*sin(t*8.4f))else 0f
            val gap=if(fore)tuck else curl
            val base=if(fore).414f else -.401f
            val dz=leg.cycle.offset*run*(1f-sleep)
            val reach=if(fore)max(0f,dz)else min(0f,dz)
            val raw=base+dz-reach*gap*.42f+wave*.201f*(1f-.58f*tuck)+sleep*(if(fore).143f else .092f)+airborne*(if(fore).064f else -.043f)
            val step=pivot.raised(if(fore)leg.side else -leg.side)
            val planted=(if(run>.22f)leg.cycle.planted else abs(pivot.weight)>.06f)&&
                step<.006f&&wave<.02f&&sleep<.06f&&hopHeight<.004f&&airborne<.05f&&gap<.32f
            leg.contact.align(x,z,ax,az,size,leg.lateral,raw,planted,dt)
            // A bent wrist cannot continue into the hind paw while both
            // feet are on the ground. Ease the last centimetres of travel.
            val where=raw+leg.contact.forward
            val reachIn=if(fore).229f-where else where+.22f
            val fz=if(reachIn<=0f)where else{
                val smooth=reachIn/(1f+reachIn/.054f)
                if(fore).229f-smooth else -.22f+smooth
            }
            val qx=x+size*(az*leg.soleX+ax*fz)
            val qz=z+size*(-ax*leg.soleX+az*fz)
            var ground=floorAt(area,qx,qz)
            if(area==0||area==2||area==7){
                ground=max(ground,max(floorAt(area,qx+ax*.089f,qz+az*.089f),floorAt(area,qx-ax*.08f,qz-az*.08f)))
            }
            val extra=(ground-height)/size
            val paw=extra+.004f+.104f*step+(leg.cycle.lift*run*(1f-sleep)+.209f*wave)*
                (1f-airborne)+max(hopHeight,0f)+airborne*.073f
            val shoulder=center+.01745f*(leg.lateral*roll-leg.rootZ*tilt)
            leg.solve(max(shoulder,paw+.241f),paw,fz,sleep)
        }
        val rest=idle*(1f-sleep-petting*.82f).coerceAtLeast(0f)
        val watch=if(portrait)0f else rest
        val sniff=sin(10f*t)
        // When space is tight, raise the chin as it moves in toward the
        // shoulders. Do not pull the jaw horizontally through the chest.
        val fold=1f-.67f*tuck
        headHeight=.399f+.069f*tuck-(.162f*sleep+chew*(.15f+.036f*sniff))*fold+
            .013f*breath-.021f*run*cos(2f*stride)
        headForward=.412f-.200f*tuck+(.167f*sleep+.135f*chew)*(1f-tuck)
        headPitch=-6.8f+lessen*(sin(t*1.63f)*3.18f*watch+nod*(6f+11f*sin(t*9.6f)))+
            18.5f*chew*fold-7f*petting+5.3f*sleep-8f*rising
        headYaw=lessen*(sin(t*1.07f)*8.1f*watch+bend*17.4f+1.65f*weightShift)*(1f-tuck*.82f)
        headRoll=lessen*(petting*11f*sin(t*4.4f)-sleep*11f+watch*2.6f*sin(t*1.7f)-bend*4f-weightShift*1.94f)
        val flick=(t+1.38f)%5.613f
        ears=lessen*((if(flick<.337f)sin(flick*18.64f)*11f else 0f)*idle+sleep*10f+run*3.5f)
        val blink=if(portrait)0f else max(blinkAmount((t+1.52f)%4.36f),blinkAmount((t+.68f)%9.147f,.171f))
        lids=max(blink,max(sleep*1.49f,greet*1.21f)).coerceAtMost(1f)
        val settle=if(canSettle)sleep.unitStep()*(1f-curl)else 0f
        val freeWeight=(1f-settle).squared()
        val middle=1.8f*settle*(1f-settle)
        val tucked=settle.squared()
        val up=.098f
        val angle=.276f*curl
        tailX[0]=0f
        tailY[0]=center+up*cos(angle)+.231f*sin(angle)
        tailZ[0]=-.371f-.231f*cos(angle)+up*sin(angle)
        for(j in 0..7){
            val a=(j+.5f)/8f
            val waveT=t*2.21f-a*2.3f
            val tip=sin(waveT*.71f+.63f)*a*a
            val free=a.unitStep()
            val high=-1.18f+2.38f*a+lessen*(.124f*sin(waveT)+tip*.32f-.18f*run)
            val spread=.084f+(.079f+lessen*(.36f*sin(waveT)+.34f*tip-.26f*bend+.09f*weightShift))*
                (.25f+.75f*free)
            val upright=mix(high,if(j==0)-.785f else -.112f+.743f*a,curl)
            val swing=mix(spread,.084f,curl)
            val cy=cos(swing)
            var dx=sin(swing);var dy=cy*cos(upright);var dz=cy*sin(upright)
            if(settle>0f){
                // Blend tangents along a side arc. Straight interpolation of
                // their angles sends the tip through the ground mid-turn.
                dx=freeWeight*dx+middle*guide.x[j]+tucked*(resting.x[j]+.055f*tip*lessen)
                dy=freeWeight*dy+middle*guide.y[j]+tucked*(resting.y[j]+.106f*tip*lessen)
                dz=freeWeight*dz+middle*guide.z[j]+tucked*resting.z[j]
                val inv=1f/sqrt(dx*dx+dy*dy+dz*dz)
                dx*=inv;dy*=inv;dz*=inv
            }
            dx*=.132f;dy*=.132f;dz*=.132f
            // Guide the tail along the ground as the tip settles. Keep its
            // length, with a cushion for fur and the height of a pier lip.
            val lowest=.165f-tailY[j]
            if(dy<lowest){
                dy=lowest
                val side=sqrt(max(0f,.132f*.132f-dy*dy)/max(.0000001f,dx*dx+dz*dz))
                dx*=side;dz*=side
            }
            tailX[j+1]=tailX[j]+dx
            tailY[j+1]=tailY[j]+dy
            tailZ[j+1]=tailZ[j]+dz
        }
    }
}


/** Behaviour belongs to the person in a particular role. An invitation or
 * area change clears the old pose without rebuilding their geometry. */
internal class NeighborMotion(private val id:Int){
    val reply=DialogueMotion(id)
    var yaw=0f;private set
    var headYaw=0f;private set
    var tilt=0f;private set
    var nod=0f;private set
    var wave=0f;private set
    var forward=0f;private set
    var eyelids=0f;private set
    var breathing=0f;private set
    var hip=0f;private set
    var attention=0f;private set
    var hand=0f;private set
    var sway=0f;private set
    private var animation=6f
    private var timeout=0f
    private var listening=0f
    private var photo=0f
    private var welcomed=false
    private var starting=true
    private val delay=.86f*id
    val pivot=PivotSteps()
    val feet=Array(2){FootContact(.046f,.066f)}
    fun reset(){
        reply.reset();pivot.reset();for(foot in feet)foot.reset()
        starting=true;welcomed=false;timeout=0f;animation=6f;wave=0f
        listening=0f;photo=0f;attention=0f;headYaw=0f
    }
    fun animate(dt:Float,t:Float,heading:Float,walk:Float,step:Float,close:Boolean,talk:Boolean,portrait:Boolean,
                reduced:Boolean,back:Float=0f){
        val local=t+delay
        reply.advance(dt,talk&&!portrait,reduced)
        val activity=if(reduced).45f else 1f
        if(starting){
            yaw=heading;starting=false
        }
        val before=yaw
        yaw=turnTo(yaw,heading,dt,if(portrait)15f else 8.9f,if(portrait)9.41f else 6.6f)
        pivot.update(yaw-before,dt,(1f-walk)*activity)
        if(abs(yaw)>2*TAU)yaw-=2f*TAU*sign(yaw)
        attention=mix(attention,if(close||talk||portrait)1f else 0f,ease(6f,dt))
        listening=mix(listening,if(talk)1f else 0f,ease(8f,dt))
        photo=mix(photo,if(portrait)1f else 0f,ease(8f,dt))
        timeout=max(0f,timeout-dt)
        animation+=dt
        if(!close&&!talk)welcomed=false
        if((close||portrait)&&!talk&&!welcomed&&walk<.17f&&timeout<=0f){
            welcomed=true;animation=0f;timeout=6.5f+id*.21f
        }
        // Raise, wave, lower. A conversation interrupts the wave gracefully.
        val intro=(animation/.374f).unitStep()
        val outro=((1.97f-animation)/.436f).unitStep()
        val target=intro*outro*(if(talk)0f else 1f)*(1f-walk)
        wave=mix(wave,target,ease(15f,dt))
        val pulse=sin(animation*(8.53f+id*.19f))
        val idle=(1f-walk)*(1f-attention)
        val weight=sin(step)*walk
        hand=wave*(78f+id*1.05f+12.6f*pulse*activity)
        breathing=activity*(.011f*sin(local*2.52f)+(.029f-.021f*cos(step*2f))*walk)
        hip=activity*(.024f*weight+.014f*pivot.weight+.007f*sin(local*1.72f))
        sway=activity*(2.7f*weight+sin(local*1.35f)*1.1f*idle-2.65f*wave)
        forward=activity*(walk*(4.7f-9.3f*back)+wave*1.48f)+reply.receive*2.6f
        val look=(turnGap(yaw,heading)*42.8f).coerceIn(-22f,22f)
        val scan=idle*(.45f+.55f*cos(local*.83f))*12.3f*sin(local*1.51f)
        headYaw=mix(headYaw,look+activity*scan,ease(11.5f,dt))
        tilt=reply.tilt+activity*((2.4f+1.44f*idle)*cos(local*1.48f)+2.1f*listening*sin(local*1.17f)
            -2.1f*wave-1.93f*weight)*(1f-photo*.64f)
        nod=reply.nod+attention*4.5f+activity*(idle*4.1f*sin(local*1.04f)+1.55f*listening*sin(local*1.25f)
            +1.83f*wave*pulse+1.72f*walk*sin(2f*step))-photo*5.9f
        eyelids=if(portrait)0f else max(reply.smile,max(blinkAmount(local%4.603f),blinkAmount((t*1.01f+delay)%8.39f,.165f)))
    }
}
