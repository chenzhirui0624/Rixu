package cn.rixu.daily

import android.opengl.Matrix as M
import kotlin.math.*

/** Follows the travelled path, never a straight line through the scenery. On a reversal the
 * follower steps aside into available space or yields quietly on a very narrow jetty. */
internal class Footprints{
    private val xs=FloatArray(128)
    private val zs=FloatArray(128)
    private var head=0;private var count=0
    private var scene=-1
    var x=0f;private set
    var z=0f;private set
    var angle=0f;private set
    var step=0f;private set
    var walking=0f;private set
    // Normalized visibility. All residents keep their full physical size even
    // when a dead end forces them out of sight for a moment.
    var scale=0f;private set
    private var previousX=0f;private var previousZ=0f
    private var velocity=0f
    private var passSide=0f
    private var yielding=0f
    private var stuck=0f
    var sideways=0f;private set
    var backward=0f;private set
    fun reset(){scene=-1}
    private fun add(a:Float,b:Float){
        xs[head]=a;zs[head]=b
        head=(head+1) and 127
        if(count<128)count++
    }
    private var hidden=0f
    // Prefer diagonal framing. A second pass uses the axis of the walkway
    // itself, then finer angles to handle crop rows and the ends of piers.
    private fun standBeside(area:Int,px:Float,pz:Float,dir:Float):Boolean{
        for(i in 0 until 64){
            val a=when{
                i<12->dir+PI*.25f+PI/6*(i%12)
                i<16->PI*.5f*(i-12)
                else->TAU/48f*(i-16)
            }
            val tx=px-sin(a)*1.96f;val tz=pz-cos(a)*1.96f
            if(TrailFinder.clear(area,px,pz,tx,tz)){
                x=tx;z=tz;head=0;count=0;hidden=0f
                add(tx,tz);add(px,pz)
                return true
            }
        }
        // Inside an elbow there may be no straight 1.96-unit ray. Use the
        // first bend of a legal path back to the entrance, preserving the bend
        // as breadcrumbs. This only runs on entry or while fully out of sight.
        val p=places[area]
        val back=TrailFinder.find(area,px,pz,p.spawnX,p.spawnZ)
        var ax=px;var az=pz
        for(j in back.indices){
            val end=back[j]
            if((end.x-px).squared()+(end.z-pz).squared()>=1.96f*1.96f){
                var lo=0f;var hi=1f
                repeat(12){
                    val t=(lo+hi)*.5f
                    val d=(mix(ax,end.x,t)-px).squared()+(mix(az,end.z,t)-pz).squared()
                    if(d<1.96f*1.96f)lo=t else hi=t
                }
                val tx=mix(ax,end.x,hi);val tz=mix(az,end.z,hi)
                if(!TrailFinder.clear(area,ax,az,tx,tz))return false
                x=tx;z=tz;head=0;count=0;hidden=0f
                add(x,z)
                for(k in j-1 downTo 0)add(back[k].x,back[k].z)
                add(px,pz)
                return true
            }
            ax=end.x;az=end.z
        }
        return false
    }
    /** Move around the outside of the leader's safety circle, not across it.
     * On a narrow pier there may only be room to walk backwards. Keep the
     * chosen side until the leader has gone by to prevent left/right chatter. */
    private fun giveWay(area:Int,px:Float,pz:Float,dx:Float,dz:Float,d:Float,dt:Float):Boolean{
        if(d<.025f)return false
        val nx=(x-px)/d;val nz=(z-pz)/d
        val tangent=dx*nz-dz*nx
        val closing=dx*nx+dz*nz
        if(passSide==0f){
            passSide=if(tangent>=0f)-1f else 1f
            val tx=x+nz*passSide*.73f+nx*.29f
            val tz=z-nx*passSide*.73f+nz*.29f
            if(!TrailFinder.clear(area,x,z,tx,tz))passSide=-passSide
        }
        val maxStep=min(.358f,dt*5.04f)
        val forward=(1.977f-d).coerceIn(0f,maxStep)
        val side=if(yielding>.001f||closing>.0001f)
            min(dt*3.73f,sqrt(max(0f,maxStep*maxStep-forward*forward)))else 0f
        fun tryStep(along:Float,across:Float):Boolean{
            val tx=x+nx*along+nz*across
            val tz=z+nz*along-nx*across
            if(!TrailFinder.clear(area,x,z,tx,tz))return false
            x=tx;z=tz;return true
        }
        if(side>.0001f){
            val cross=side*passSide
            if(tryStep(forward,cross)||tryStep(forward,cross*.48f))return true
            if(forward>.0001f&&tryStep(forward,0f))return true
            if(tryStep(forward,-cross)){passSide=-passSide;return true}
        }
        if(forward>.0001f&&tryStep(forward,0f))return true
        // Find a free edge even where the entire outward half-ray is blocked.
        for(k in 0..3){
            val a=if(k<2)0f else -.29f*maxStep
            val b=if(k%2==0)passSide else -passSide
            if(tryStep(a,b*maxStep*.93f))return true
        }
        return false
    }

    fun trace(area:Int,px:Float,pz:Float,dir:Float,dt:Float){
        if(scene!=area){
            scene=area;count=0;head=0;scale=0f;walking=0f;step=0f
            x=px;z=pz;angle=dir;hidden=0f;passSide=0f;yielding=0f;stuck=0f
            velocity=0f;previousX=px;previousZ=pz;sideways=0f;backward=0f
            if(!standBeside(area,px,pz,dir))add(px,pz)
            if(x!=px||z!=pz)angle=atan2(px-x,pz-z)
        }else if(scale<.021f){
            hidden+=dt
            if(hidden>.26f){
                hidden=0f
                if(standBeside(area,px,pz,dir)){
                    angle=atan2(px-x,pz-z)
                    yielding=0f;passSide=0f;velocity=0f;stuck=0f
                }
            }
        }else hidden=0f
        val vx=px-previousX;val vz=pz-previousZ
        previousX=px;previousZ=pz
        val last=(head+127) and 127
        if((xs[last]-px).squared()+(zs[last]-pz).squared()>.0016f)add(px,pz)
        val d=hypot(x-px,z-pz)
        val closing=((x-px)*vx+(z-pz)*vz)/max(.001f,d)
        val anticipate=d<2.095f&&closing>dt*.24f
        if(anticipate)yielding=.258f else yielding=max(0f,yielding-dt)
        val away=d<1.891f||anticipate||yielding>0f&&d<2.085f&&closing>=0f
        val sx=x;val sz=z
        if(away){
            giveWay(area,px,pz,vx,vz,d,dt)
            velocity=0f
        }else{
            if(yielding<=0f)passSide=0f
            var tx=x;var tz=z
            var length=0f
            var lastX=px;var lastZ=pz;var lastD=0f
            for(i in 0 until count){
                val j=(head-1-i) and 127
                val a=xs[j];val b=zs[j]
                length+=hypot(lastX-a,lastZ-b)
                if(length>5.91f)break
                val gap=hypot(a-px,b-pz)
                if(gap>=1.9598f){
                    // Interpolate to the desired distance, so even at walking
                    // speed a new breadcrumb cannot make the follower jerk.
                    val q=if(lastD>=1.96f)1f else ((1.96f-lastD)/max(.00001f,gap-lastD)).coerceIn(0f,1f)
                    val ax=mix(lastX,a,q);val az=mix(lastZ,b,q)
                    if(TrailFinder.clear(area,x,z,ax,az)){tx=ax;tz=az;break}
                }
                lastX=a;lastZ=b;lastD=gap
            }
            val dx=tx-x;val dz=tz-z
            val delta=hypot(dx,dz)
            val wants=if(delta>.009f)min(4.84f,delta*13.9f)else 0f
            velocity=mix(velocity,wants,ease(if(velocity<wants)17f else 22f,dt))
            val distance=min(velocity*dt,delta)
            if(delta>.001f&&distance>.0001f){
                val ax=x+dx*(distance/delta);val az=z+dz*(distance/delta)
                val next=hypot(px-ax,pz-az)
                if(next>=1.866f&&TrailFinder.clear(area,x,z,ax,az)){x=ax;z=az}
            }
        }
        val pace=hypot(x-sx,z-sz)
        val gap=hypot(px-x,pz-z)
        val speed=pace/max(.001f,dt)
        val target=if(speed>.47f&&!away)atan2(x-sx,z-sz)else atan2(px-x,pz-z)
        angle=turnTo(angle,target,dt,10.8f,8.35f)
        if(abs(angle)>2*TAU)angle-=2f*TAU*sign(angle)
        val f=if(speed>.15f)(sin(angle)*(x-sx)+cos(angle)*(z-sz))/pace else 1f
        val s=if(speed>.15f)(cos(angle)*(x-sx)-sin(angle)*(z-sz))/pace else 0f
        sideways=mix(sideways,s,ease(17f,dt))
        backward=mix(backward,max(0f,-f),ease(19f,dt))
        val move=if(speed<.06f)0f else (.3f+speed*.213f).coerceAtMost(1f)
        walking=mix(walking,move,ease(if(move>walking)17f else 13f,dt))
        if(pace>0f)step=(step+pace*(TAU/(FRIEND_CYCLE*max(.54f,walking)))*(if(f<-.22f)-1f else 1f))%TAU
        stuck=if(gap>4.78f&&speed<.14f)stuck+dt else 0f
        val room=((gap-1.484f)/.361f).coerceIn(0f,1f)
        val show=if(gap>6.43f||stuck>.48f)-dt*4.2f else dt*4.18f
        scale=min(room,(scale+show).coerceIn(0f,1f))
    }
}
internal class NeighborArt(private val id:Int,private val rig:RigParts=RigParts(3600)){
    private val person=locals[id]
    private val fur=person.fur
    private val ink=person.tint
    private val cream=when(id){2->0xffedda;5->0xfff9e9;else->0xffdfad}
    private val dark=if(id==5)0xb39482 else mixColor(fur,0x301e26,.56f)
    fun upload(){rig.upload()}
    private val base=rig.part{
        o(0f,.581f,0f,.414f,.484f,.327f,ink,13,8,low=mixColor(ink,BROWN,.24f))
        o(0f,.879f,0f,.404f,.114f,.332f,if(id==5)0x628ac2 else WHEAT,12,6)
        when(id){
            0->{
                box(.028f,.608f,.287f,.079f,.791f,.118f,BARK,roll=-.94f)
                box(-.247f,.454f,.306f,.406f,.282f,.162f,0xb66c37)
                box(-.247f,.536f,.399f,.419f,.14f,.072f,0xe29d54)
                ball(-.249f,.461f,.436f,.052f,GOLD)
            }
            1->{
                for(j in 0..2)o(0f,.437f+j*.134f,.011f,.421f,.038f,.334f,0xfff1c1,11,5)
                box(0f,.763f,.315f,.128f,.267f,.068f,RED,roll=.187f)
                o(0f,.331f,-.396f,.182f,.147f,.38f,fur)
            }
            2,4->{
                o(0f,.551f,.199f,.309f,.341f,.162f,if(id==2)0xffe4b3 else 0x658570,10,6)
                box(0f,.498f,.355f,.286f,.139f,.048f,if(id==2)0xd99570 else 0xffc67d)
                if(id==2)ball(0f,.442f,-.315f,.209f,IVORY)
            }
            3->{
                for(k in -1..1 step 2)box(.212f*k,.668f,.24f,.104f,.469f,.106f,0xd3ab67)
                box(0f,.512f,.278f,.525f,.319f,.112f,0x544555)
                for(k in -1..1 step 2)ball(.212f*k,.621f,.35f,.04f,GOLD)
            }
            else->{
                for(j in 0..2)ball(0f,.434f+j*.145f,.319f,.037f,WHEAT)
                box(.26f,.729f,.227f,.154f,.431f,.115f,0x699ad1,roll=.28f)
                o(0f,.906f,.016f,.445f,.128f,.334f,0x6e9acb,13,6)
                ball(0f,.447f,-.333f,.138f,fur)
            }
        }
    }
    private val shoe=rig.part(2){o(0f,0f,.067f,.163f,.133f,.226f,dark,10,5)}
    private val arm=rig.part(2){
        o(0f,-.081f,0f,.137f,.184f,.147f,ink,9,5)
        o(0f,-.267f,0f,.137f,.166f,.131f,fur,10,6)
    }
    private val face=rig.part{
        o(0f,0f,0f,.578f,.509f,.484f,fur,16,10,low=mixColor(fur,BARK,.18f))
        o(0f,-.141f,.159f,.551f,.302f,.313f,if(id==3)fur else cream,12,7)
        for(k in -1..1 step 2){
            val s=k.toFloat()
            when(id){
                2->{
                    o(.51f*s,-.112f,.002f,.183f,.46f,.141f,fur,11,7,roll=s*.237f)
                    o(.523f*s,-.16f,.096f,.133f,.35f,.061f,0xf2af97,9,6,roll=s*.271f)
                }
                4->{
                    val a=V(.153f*s,.279f,.171f);val b=V(.512f*s,.132f,.104f)
                    val c=V(.5f*s,.742f,.008f);val d=V(.311f*s,.185f,-.2f)
                    triangle(a,b,c,fur,V(s*.37f,.21f,.83f))
                    triangle(a,c,d,fur,V(.0f,.72f,-.65f));triangle(c,b,d,dark,V(.28f*s,.416f,-.4f))
                    triangle(V(.227f*s,.318f,.186f),V(.456f*s,.199f,.144f),V(.462f*s,.597f,.066f),0x814537,V(0f,.4f,1f))
                }
                3->Unit
                else->{
                    val big=if(id==1).144f else .191f
                    val y=if(id==1).156f else .356f
                    val x=(if(id==1).532f else .411f)*s
                    ball(x,y,.0f,big,fur,10);o(x,y+.01f,.092f,big*.673f,big*.662f,big*.434f,if(id==5)0xf8c6a9 else dark)
                }
            }
            if(id==0)o(s*.249f,.009f,.409f,.228f,.132f,.071f,0x4a342e,10,6,roll=-s*.27f,yaw=s*.357f)
            else if(id==4)o(s*.248f,.062f,.362f,.204f,.171f,.073f,0xe78139,9,5,yaw=s*.357f)
            o(s*.321f,-.139f,.423f,.087f,.043f,.023f,0xf19b79,7,4,yaw=s*.471f)
            twig(0f,-.185f,.546f,s*.083f,-.16f,.534f,.012f,0x452a24)
        }
        o(0f,-.135f,.444f,.186f,.126f,.115f,cream,10,6)
        o(0f,-.08f,.546f,if(id==3).139f else .081f,if(id==3).084f else .053f,.058f,if(id==2||id==3)0xc47164 else 0x342425,10,6)
        twig(0f,-.121f,.558f,0f,-.182f,.554f,.011f,BROWN)
        when(id){
            0,1,3->{
                val c=when(id){0->0xb83e35;1->IVORY;else->0xedad39}
                o(0f,.442f,0f,.472f,.232f,.452f,c,14,7)
                o(0f,.383f,.269f,.404f,.053f,.32f,if(id==1)0x334f6e else c,12,5)
                ball(0f,.515f,.45f,if(id==3).152f else .088f,if(id==3)0x58444c else GOLD)
                if(id==3){fx=2f;ball(0f,.511f,.514f,.121f,0xffdf8a);fx=0f}
            }
            2->for(k in 0..6){
                val xx=(k-3)*.134f;val y=.535f-.018f*(k-3f).squared()
                ball(xx,y,.115f,.106f,if(k%2==0)0xffb448 else 0xffecbd,7)
                ball(xx,y,.215f,.041f,0xef8e38,6)
            }
            5->{
                o(0f,.441f,0f,.406f,.271f,.41f,ink,11,6)
                o(0f,.408f,.063f,.482f,.079f,.448f,0x769ed2,10,5)
                ball(0f,.729f,0f,.132f,IVORY,8)
            }
        }
    }
    private val eyes=rig.part{
        for(k in -1..1 step 2){
            val x=.206f*k
            o(x,.014f,.468f,.064f,.089f,.044f,0x2f2324,9,6)
            ball(x-.011f,.043f,.506f,.024f,0xfff5ed,7)
        }
    }
    private val mouth=rig.part{
        o(0f,-.024f,0f,.053f,.042f,.011f,0x56322e,10,5)
        o(0f,-.044f,.007f,.033f,.015f,.005f,0xe79381,8,4)
    }
    private val shade=rig.part{fx=4f;disk(0f,0f,0f,.75f,.98f,0x624037,17)}
    val pose=NeighborMotion(id)
    private val steps=FootCycle()
    private val legs=rig.part(2){
        o(0f,-.139f,0f,.127f,.211f,.136f,fur,10,6)
    }
    private val tail=if(id==0||id==4)rig.part{
        if(id==0){
            for(i in 0..4)o(.121f*i,.046f*i,-.064f*i,.179f,.179f,.157f,if(i%2==0)dark else fur,8,5)
        }else{
            o(.136f,.183f,-.116f,.216f,.49f,.209f,fur,10,6,roll=-.49f)
            o(.296f,.51f,-.088f,.167f,.21f,.149f,cream,10,6,roll=-.48f)
        }
    }else null
    private val m=FloatArray(16)
    private val root=FloatArray(16)
    private val torso=FloatArray(16)
    private fun start(x:Float,y:Float,z:Float,from:FloatArray=torso){
        System.arraycopy(from,0,m,0,16);M.translateM(m,0,x,y,z)
    }
    fun draw(sun:Sunlight,area:Int,x:Float,z:Float,heading:Float,t:Float,dt:Float,walk:Float,stride:Float,
             size:Float,near:Boolean,talk:Boolean,portrait:Boolean,reduced:Boolean,side:Float=0f,back:Float=0f){
        val ground=floorAt(area,x,z)
        pose.animate(dt,t,heading,walk,stride,near,talk,portrait,reduced,back)
        val turn=pose.yaw
        val ax=sin(turn);val az=cos(turn)
        M.setIdentityM(root,0);M.translateM(root,0,x,ground+.006f,z)
        M.rotateM(root,0,turn*180f/PI,0f,1f,0f);M.scaleM(root,0,size,size,size)
        sun.blend(true);sun.draw(shade,root);sun.blend(false)
        System.arraycopy(root,0,torso,0,16)
        M.translateM(torso,0,pose.hip,.41f+pose.breathing,0f)
        M.rotateM(torso,0,pose.sway,0f,0f,1f)
        M.rotateM(torso,0,pose.forward,1f,0f,0f)
        M.translateM(torso,0,0f,-.41f,0f)
        sun.pose(rig)
        sun.draw(base,torso)
        tail?.let{
            if(id==0)start(0f,.517f,-.337f)else start(.19f,.464f,-.304f)
            val wag=sin(t*2.35f+id)*7.62f+sin(stride)*walk*7.9f+pose.wave*3.52f
            M.rotateM(m,0,if(reduced)wag*.35f else wag,0f,0f,1f)
            sun.draw(it,m)
        }
        for(i in -1..1 step 2){
            val direction=i.toFloat()
            val phase=stride/TAU+(if(i<0)0f else .5f)
            steps.at(phase,FRIEND_CYCLE/size,.466f,.148f)
            val travel=walk*steps.offset
            val lateral=.202f*i+.041f*side*walk*sin(phase*TAU)
            val reach=travel*(1f-.68f*abs(side))
            val pivot=pose.pivot.raised(direction)
            val contact=pose.feet[if(i<0)0 else 1]
            val plant=(if(walk>.21f)steps.planted else abs(pose.pivot.weight)>.06f)&&pivot<.006f
            contact.align(x,z,ax,az,size,lateral,reach,plant,dt)
            val sx=lateral+contact.side
            val sz=reach+contact.forward
            val fx=x+size*(sx*az+sz*ax);val fz=z+size*(sz*az-sx*ax)
            val raised=if(area==0||area==2||area==7){
                max(floorAt(area,fx,fz),floorAt(area,fx+ax*.12f,fz+az*.12f))-ground
            }else 0f
            val foot=.134f+walk*steps.lift+.099f*pivot+raised/size
            start(sx,foot,sz,root)
            val index=if(i<0)0 else 1
            sun.draw(shoe,m,index)
            val down=.466f+pose.breathing-foot
            start(lateral,foot+down,0f,root)
            for(k in 0..2){
                m[k+4]=(root[k+4]*down-root[k+8]*sz-root[k]*contact.side)/.334f
            }
            sun.draw(legs,m,index)
            val wave=if(i==1)pose.hand else 0f
            val lift=pose.reply.receive
            val telling=if(i==-1)pose.reply.mention else 0f
            start(.357f*direction,.787f,.014f+.092f*lift+if(i==1)pose.wave*.084f else 0f)
            M.rotateM(m,0,(22f-12f*lift+31f*telling)*direction+wave+direction*(if(reduced)0f else 3.8f*sin(2.7f*t+id)),0f,0f,1f)
            if(lift>.0001f)M.rotateM(m,0,-23f*direction*lift,0f,1f,0f)
            M.rotateM(m,0,travel*127f-(if(i==1)pose.wave*29f else 0f)-76f*lift-36f*telling,1f,0f,0f)
            sun.draw(arm,m,index)
        }
        start(0f,1.339f,.006f)
        M.rotateM(m,0,pose.headYaw,0f,1f,0f)
        M.rotateM(m,0,pose.tilt,0f,0f,1f)
        M.rotateM(m,0,pose.nod,1f,0f,0f)
        sun.draw(face,m)
        if(pose.reply.mouth>.052f){
            System.arraycopy(m,0,torso,0,16)
            M.translateM(torso,0,0f,-.182f,.553f)
            M.scaleM(torso,0,.82f+.18f*pose.reply.mouth,pose.reply.mouth,1f)
            sun.draw(mouth,torso)
        }
        if(pose.eyelids>.001f){
            M.translateM(m,0,0f,.014f,0f);M.scaleM(m,0,1f,1f-.916f*pose.eyelids,1f);M.translateM(m,0,0f,-.014f,0f)
        }
        sun.draw(eyes,m)
        sun.renderPose()
    }
    fun dispose(){rig.dispose()}
}


/** Minimum elevation to see over a friend on the near side of the cat.
 * Ease out near the edge of the silhouette so panning does not snap. */
internal fun sightline(dx:Float,dz:Float,s:Float,c:Float,radius:Float,top:Float):Float{
    val forward=dx*s+dz*c
    if(forward<=.18f||forward>6.2f)return 0f
    val separation=abs(dx*c-dz*s)
    val overlap=((radius+1.03f-separation)/.84f).coerceIn(0f,1f)
    if(overlap<=0f)return 0f
    val angle=atan2((top-.46f).coerceAtLeast(.12f),max(.35f,forward-radius*.75f))
    return (angle+.053f).coerceAtMost(1.155f)*overlap*overlap*(3f-2f*overlap)
}
internal class Cast {
    private var resident:NeighborArt?=null
    private var actor:NeighborArt?=null
    private var current=-1
    private var atHome=-1
    private var watching=false
    private var greeting=false
    private var companionVisible=false
    private var site:Site?=null
    private val trail=Footprints()
    private val people=LinkedHashMap<Int,NeighborArt>()
    private fun person(id:Int,shelf:Landscapes):NeighborArt{
        val art=people.remove(id)?:shelf.takeResident(id)?:shelf.residentArt(id)
        art.upload()
        people[id]=art
        return art
    }
    fun preview(area:Int,compact:Boolean,shelf:Landscapes){
        val id=area-6
        if(id !in locals.indices||id in people)return
        // Compact devices keep exactly two resident rigs. Do not evict a
        // character in the current shot if the player closes the map.
        if(compact&&people.size>=2){
            val old=people.keys.firstOrNull{it!=current&&it!=atHome}?:return
            people.remove(old)?.dispose()
        }
        person(id,shelf)
    }
    fun load(p:Pet,compact:Boolean,shelf:Landscapes){
        val local=p.scene-6
        val selected=p.town.buddy.takeIf{it in locals.indices&&it!=local}?:-1
        if(atHome!=local){
            atHome=local;watching=false;greeting=false;trail.reset()
            site=sites[p.scene].firstOrNull{it.key.startsWith("local")}
            resident=if(site!=null)person(local,shelf)else null
            resident?.pose?.reset();actor?.pose?.reset()
        }
        if(selected!=current){
            current=selected;trail.reset()
            actor=if(selected>=0)person(selected,shelf)else null
            actor?.pose?.reset()
        }
        while(people.size>if(compact)2 else locals.size){
            val oldest=people.keys.first{it!=current&&it!=atHome}
            people.remove(oldest)?.dispose()
        }
    }
    fun respond(i:Int,kind:Reply){
        val who=when(i){atHome->resident;current->actor;else->null}
        who?.pose?.reply?.respond(kind)
    }
    fun chatX(i:Int)=if(i==atHome)site?.x?:trail.x else trail.x
    fun chatZ(i:Int)=if(i==atHome)site?.z?:trail.z else trail.z
    fun canChat(i:Int,x:Float,z:Float)=when{
        i==atHome&&site!=null->site!!.distance(x,z)<3.47f
        i==current&&actor!=null->trail.scale>.55f&&hypot(trail.x-x,trail.z-z)<3.23f
        else->false
    }
    fun advance(pad:Controls,dt:Float,dir:Float){
        val show=actor!=null&&pad.play==""&&(pad.conversation<0||pad.conversation==current)
        if(show){
            // A minigame can move the cat to the opposite side of town.
            // Never have a returning companion race across the missing path.
            if(!companionVisible&&hypot(trail.x-pad.pose.x,trail.z-pad.pose.z)>3.75f)trail.reset()
            val me=pad.pose
            trail.trace(me.area,me.x,me.z,dir,dt)
        }
        companionVisible=show
    }
    // The grass and the cat must keep yielding until the very last visible
    // dithered pixels of the companion have vanished.
    private fun visiblePartner()=companionVisible&&trail.scale>FRIEND_VISIBLE
    fun footX()=if(visiblePartner())trail.x else 40f
    fun footZ()=if(visiblePartner())trail.z else 40f
    fun clearAngle(pad:Controls,x:Float,y:Float,z:Float,heading:Float):Float{
        if(pad.conversation>=0||pad.play!="")return 0f
        if(site==null&&actor==null)return 0f
        val s=sin(heading);val c=cos(heading)
        var angle=0f
        site?.let{home->
            angle=sightline(home.x-x,home.z-z,s,c,.61f,1.92f+floorAt(pad.pose.area,home.x,home.z)-y)
        }
        if(actor!=null&&trail.scale>.055f){
            angle=max(angle,sightline(trail.x-x,trail.z-z,s,c,.56f,
                1.61f+floorAt(pad.pose.area,trail.x,trail.z)-y)*min(1f,trail.scale*2.75f))
        }
        return angle
    }
    fun draw(sun:Sunlight,pad:Controls,t:Float,dt:Float){
        val me=pad.pose
        site?.let{home->
            val d=home.distance(me.x,me.z)
            val inPhoto=pad.photograph&&pad.pet.town.buddy==atHome&&d<3.47f
            watching=d<(if(watching)5.63f else 4.94f)
            greeting=d<(if(greeting)4.23f else 3.72f)
            val look=if(inPhoto)pad.camera else if(watching)atan2(me.x-home.x,me.z-home.z)else if(home.x<0).364f else -.364f
            resident?.draw(sun,me.area,home.x,home.z,look,t,dt,0f,0f,.936f,greeting,
                pad.conversation==atHome,inPhoto,pad.reduced)
        }
        val friend=actor
        if(friend!=null&&visiblePartner()){
            if(trail.scale<1f)sun.fadeActor(trail.scale)
            friend.draw(sun,me.area,trail.x,trail.z,if(pad.photograph)pad.camera else trail.angle,
                t,dt,trail.walking,trail.step,.763f,pad.photograph||pad.conversation==current,
                pad.conversation==current,pad.photograph,pad.reduced,trail.sideways,trail.backward)
            if(trail.scale<1f)sun.actors()
        }
    }
}
