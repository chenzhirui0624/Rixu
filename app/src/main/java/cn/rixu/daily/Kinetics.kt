package cn.rixu.daily

import kotlin.math.*

/** Keep gestures in order, but never accumulate a queue of individual touch samples. */
internal class Trace(val mode:String,var u:Float,var v:Float)
internal class Gestures {
    private val pending=ArrayDeque<Trace>(8)
    @Synchronized fun push(mode:String,u:Float,v:Float){
        if(!u.isFinite()||!v.isFinite())return
        val last=pending.lastOrNull()
        if(last!=null&&last.mode==mode){
            if(mode=="look"){last.u+=u;last.v+=v;return}
            if(mode=="zoom"){last.u*=u;return}
            if(mode=="point"||mode=="reset"||mode=="halt"){last.u=u;last.v=v;return}
        }
        pending.addLast(Trace(mode,u,v))
    }
    @Synchronized fun poll()=pending.removeFirstOrNull()
    @Synchronized fun clear(){pending.clear()}
}

internal fun Float.unitStep():Float{
    val x=coerceIn(0f,1f)
    return x*x*(3f-2f*x)
}
internal fun ease(rate:Float,dt:Float)=1f-exp(-rate*dt)
internal fun turnGap(angle:Float,goal:Float):Float{
    val d=goal-angle
    if(d>=-PI&&d<=PI)return d
    return atan2(sin(d),cos(d))
}
internal fun turnTo(angle:Float,goal:Float,dt:Float,rate:Float,limit:Float):Float{
    val d=turnGap(angle,goal)
    val bound=limit*min(.050f,dt)
    return if(abs(d)<.00045f)angle+d else angle+(d*ease(rate,dt)).coerceIn(-bound,bound)
}

/** An isolated slow frame may stretch a step, but cannot skip most of a stride.
 * Debit small gaps over subsequent frames. After a background pause discard the gap. */
internal class StepClock{
    private var debt=0f
    private var stamp=0L
    private var previous=.016667f
    fun reset(){stamp=0L;debt=0f;previous=.016667f}
    fun tick(now:Long,reset:Boolean):Float{
        val raw=(now-stamp)*1e-9f
        if(reset||stamp==0L||raw>.195f){
            this.reset();stamp=now;return previous
        }
        stamp=now
        val current=raw.coerceIn(.001f,.094f)
        val budget=current+debt
        val bound=max(.040f,previous*1.45f).coerceAtMost(.076f)
        val value=min(bound,min(budget,current+.006f))
        debt=(budget-value).coerceIn(0f,.06f)
        previous=value
        return value
    }
}

/** Finger motion accumulates in the target, never in a queue of animations.
 * Limits are per second. Shortest-arc recentering respects the -pi/pi seam. */
internal class OrbitRig{
    var angle=0f;private set
    var pitch=.55f;private set
    var zoom=1f;private set
    private var heading=0f
    private var elevation=pitch
    private var distance=1f
    fun set(a:Float,p:Float,z:Float){
        angle=a;pitch=p;zoom=z;heading=a;elevation=p;distance=z
    }
    fun drag(x:Float,y:Float){
        heading=(heading-4.2f*x).coerceIn(angle-1.6f*TAU,angle+1.6f*TAU)
        elevation=(elevation+2.64f*y).coerceIn(.205f,1.186f)
    }
    fun pinch(ratio:Float){if(ratio>0f)distance=(distance*ratio).coerceIn(.51f,1.48f)}
    fun aim(a:Float,p:Float,z:Float){
        angle=a-turnGap(angle,a)
        heading=a
        elevation=p.coerceIn(.205f,1.186f);distance=z.coerceIn(.51f,1.48f)
    }
    fun advance(dt:Float,reduced:Boolean=false){
        val t=min(.043f,dt)
        val damp=if(reduced)1f else ease(35f,t)
        fun toward(actual:Float,end:Float,rate:Float):Float{
            val diff=end-actual
            if(abs(diff)<.0003f)return end
            return actual+(diff*damp).coerceIn(-rate*t,rate*t)
        }
        angle=toward(angle,heading,13.8f)
        pitch=toward(pitch,elevation,4.1f)
        zoom=toward(zoom,distance,4.05f)
        if(abs(angle)>TAU*2){
            val offset=TAU*sign(angle)*2f
            angle-=offset;heading-=offset
        }
    }
    fun idle()=angle==heading&&elevation==pitch&&distance==zoom
}


/** Sweeps each segment against the same geometry as path-finding. A frame may
 * cross more than one waypoint, but a bend always gets its own sweep. */
internal class TrailDrive {
    var x=0f;private set
    var z=0f;private set
    var cursor=0;private set
    var distance=0f;private set
    private var speed=0f
    private var headingX=0f
    private var headingZ=0f
    fun stop(){speed=0f;headingX=0f;headingZ=0f}
    private fun move(area:Int,tx:Float,tz:Float):Boolean{
        if(!TrailFinder.clear(area,x,z,tx,tz))return false
        distance+=hypot(tx-x,tz-z)
        x=tx;z=tz;return true
    }
    /** Project a blocked diagonal onto its longer free axis. Avoid tiny gaps
     * at plane boundaries by approaching the last permitted point. */
    private fun slide(area:Int,dx:Float,dz:Float){
        val sx=x;val sz=z
        if(move(area,x+dx,z+dz))return
        var lo=0f;var hi=1f
        repeat(4){
            val m=(lo+hi)*.5f
            if(TrailFinder.clear(area,sx,sz,sx+dx*m,sz+dz*m))lo=m else hi=m
        }
        if(lo>.001f)move(area,sx+dx*lo,sz+dz*lo)
        if(abs(dx)>abs(dz)){
            if(dx!=0f&&move(area,sx+dx,z))return
            if(dz!=0f)move(area,x,sz+dz)
        }else{
            if(dz!=0f&&move(area,x,sz+dz))return
            if(dx!=0f)move(area,sx+dx,z)
        }
    }
    fun step(area:Int,px:Float,pz:Float,stickX:Float,stickZ:Float,angle:Float,topSpeed:Float,
             path:List<V>,from:Int,dt:Float,paused:Boolean){
        x=px;z=pz;distance=0f;cursor=from
        if(paused){stop();return}
        val intensity=hypot(stickX,stickZ)
        val manual=intensity>.001f
        if(!manual&&cursor>=path.size){stop();return}
        val vz:Float;val vx:Float
        val target:Float
        if(manual){
            val c=cos(angle);val s=sin(angle)
            vx=(stickX*c+stickZ*s)/intensity;vz=(-stickX*s+stickZ*c)/intensity
            val dot=headingX*vx+headingZ*vz
            if(dot<-.28f)speed*=.27f
            headingX=vx;headingZ=vz
            target=topSpeed*min(1f,intensity)
        }else{
            vx=0f;vz=0f;headingX=0f;headingZ=0f
            val end=path.last()
            target=if(cursor<path.lastIndex)topSpeed else min(topSpeed,.34f+hypot(end.x-x,end.z-z)*9.4f)
        }
        val rate=if(target>speed)24f else 30f
        val response=ease(rate,dt)
        // Integrate the exponential, keeping acceleration consistent at 24, 30 and 60 Hz.
        var remaining=target*dt+(speed-target)*(response/rate)
        speed+=response*(target-speed)
        if(manual){
            val n=ceil(remaining/.109f).toInt().coerceIn(1,6)
            val part=remaining/n
            repeat(n){slide(area,vx*part,vz*part)}
        }else{
            while(cursor<path.size&&remaining>.00001f){
                val point=path[cursor]
                val dx=point.x-x;val dz=point.z-z
                val len=hypot(dx,dz)
                if(len<=remaining+.0001f){
                    if(!move(area,point.x,point.z))break
                    remaining-=len;cursor++
                }else{
                    val d=min(.107f,remaining)
                    if(!move(area,x+dx*(d/len),z+dz*(d/len)))break
                    remaining-=d
                }
            }
        }
    }
}

