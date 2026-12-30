package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
import kotlin.random.Random

class ActorMotionTest{
    @Test fun slowArcsHoldContactAndReleaseWithinReach(){
        for(fps in listOf(15,24,30,60,90,120)){
            val dt=1f/fps
            val pin=FootContact(.051f,.048f)
            for(i in 0..fps){
                val f=i*dt
                val s=sin(.12f*f);val c=cos(.12f*f)
                val x=.008f*f;val z=.09f*f
                val side=-.177f;val fore=.31f-.093f*f
                pin.align(x,z,s,c,.862f,side,fore,true,dt)
                val px=x+.862f*((side+pin.side)*c+(fore+pin.forward)*s)
                val pz=z+.862f*((fore+pin.forward)*c-(side+pin.side)*s)
                assertEquals(side*.862f,px,.00002f)
                assertEquals(.31f*.862f,pz,.00002f)
            }
            pin.align(5f,-3f,0f,1f,.862f,0f,.2f,true,dt)
            assertTrue(abs(pin.side)<=.051f&&abs(pin.forward)<=.048f)
            repeat(fps){pin.align(0f,0f,0f,1f,.862f,0f,.2f,false,dt)}
            assertEquals(0f,pin.side,0f);assertEquals(0f,pin.forward,0f)
        }
    }
    @Test fun pivotThroughTheSeamMovesBothSidesAndComesToRest(){
        for(fps in listOf(15,24,30,60,90,120)){
            val dt=1f/fps
            val cat=CatMotion()
            val friend=NeighborMotion(4)
            val high=FloatArray(4);val lift=FloatArray(2)
            val place=places[7]
            val floor=floorAt(7,place.spawnX,place.spawnZ)
            repeat(fps*3){n->
                val a=if(n>fps)2.71f+PI else 2.71f+PI*n/fps
                val theta=if(a>PI)a-TAU else a
                cat.animate(7,place.spawnX,place.spawnZ,theta,floor,catScale(7),dt*n,dt,0f,0f,0f,"",0f,false,false)
                friend.animate(dt,dt*n,theta,0f,0f,true,false,false,false)
                for(i in 0..3){
                    val leg=cat.legs[i]
                    high[i]=max(high[i],leg.footY)
                    assertTrue(abs(leg.soleX-leg.lateral)<.052f)
                }
                lift[0]=max(lift[0],friend.pivot.raised(1f))
                lift[1]=max(lift[1],friend.pivot.raised(-1f))
            }
            assertTrue("paws at $fps = ${high.toList()}",high.all{it>.061f})
            assertTrue("feet at $fps = ${lift.toList()}",lift.all{it>.4f})
            assertTrue(cat.legs.all{it.footY<.014f})
            assertEquals(0f,friend.pivot.weight,.0001f)
        }
    }
    @Test fun noSkateDuringStanceAndSmoothReturn(){
        val f=FootCycle()
        for(length in listOf(CAT_CYCLE,FRIEND_CYCLE)){
            for(stance in listOf(CAT_CONTACT,.466f)){
                var last=0f;var height=0f;var held=0
                for(i in 0..2000){
                    val u=i/2000f
                    f.at(u,length,stance,.164f)
                    if(i>0){
                        assertTrue(abs(f.offset-last)<.0013f)
                        assertTrue(abs(f.lift-height)<.00072f)
                    }
                    if(f.planted&&i<2000){
                        val position=f.offset+length*u
                        assertEquals(length*stance*.5f,position,.00001f)
                        assertEquals(0f,f.lift,0f)
                        held++
                    }
                    last=f.offset;height=f.lift
                }
                assertEquals(0f,f.lift,0f)
                assertEquals(2000.0*stance+1.0,held.toDouble(),1.0)
            }
        }
    }
    @Test fun walkTrotJumpAndNapKeepJointsConnected(){
        val sequence=listOf("","jump","nap","food","love","nod","pose","")
        var smallest=2f;var furthest=0f;var frames=0L
        for(fps in listOf(15,24,30,60,90,120)){
            val dt=1f/fps
            for(area in listOf(1,2,7,3,0,11)){
                val p=CatMotion()
                val x=places[area].spawnX
                val z=if(area==7||area==2)-.71f else places[area].spawnZ
                val height=floorAt(area,x,z)
                val size=if(area==1).797f else .862f
                var elapsed=0f
                for(action in sequence){
                    p.start(action,1.8f)
                    var peaks=0
                    var airborne=false
                    repeat(fps*2){
                        elapsed+=dt
                        val speed=if(action!="")0f else if(elapsed<10f)1f else .63f
                        val prior=p.center
                        p.animate(area,x,z,0f,height,size,elapsed,dt,elapsed*16.23f,speed,sin(elapsed*3.1f),
                            action,1.8f-it*dt,false,false)
                        assertTrue("jump $area $fps $prior -> ${p.center}",abs(prior-p.center)<.31f)
                        if(p.center>.76f){
                            if(!airborne)peaks++
                            airborne=true
                        }else airborne=false
                        assertTrue(p.center>=.35f&&p.lids in 0f..1f)
                        for(k in 0..3){
                            val l=p.legs[k]
                            assertTrue(l.footY>=.0f)
                            assertTrue(l.rootY>l.kneeY&&l.kneeY>l.ankleY)
                            val a=hypot(l.rootY-l.kneeY,l.rootZ-l.kneeZ)
                            val b=hypot(l.kneeY-l.ankleY,l.kneeZ-l.ankleZ)
                            furthest=max(furthest,max(a,b))
                            if(k<2)smallest=min(smallest,l.footZ-p.legs[k+2].footZ)
                        }
                        for(i in 0..7){
                            val d=sqrt((p.tailX[i+1]-p.tailX[i]).squared()+(p.tailY[i+1]-p.tailY[i]).squared()+(p.tailZ[i+1]-p.tailZ[i]).squared())
                            assertEquals(.132f,d,.00001f)
                        }
                        frames++
                    }
                    assertEquals(if(action=="jump")1 else 0,peaks)
                }
            }
        }
        println("Checked $frames joint poses; min fore/hind paw distance=$smallest; longest bone=$furthest")
        assertTrue(smallest>.27f)
        assertTrue(furthest<.429f)
    }
    @Test fun turningOnPiersAndPathsKeepsBothActorsVisibleAndSeparated(){
        var frames=0;var blocked=0;var lowest=40f;var fastest=0f
        for(hz in listOf(14,24,30,60,90,120)){
            for(area in listOf(2,7)){
                val pet=Footprints()
                val minZ=if(area==2)-1.91f else -4.28f
                val maxZ=if(area==2)4.1f else 5.2f
                var z=maxZ
                repeat(hz){pet.trace(area,0f,z,0f,1f/hz)}
                var speed=-3.33f
                val dt=1f/hz
                repeat(hz*18){
                    if(z<=minZ||z>=maxZ&&speed>0f)speed=-speed
                    z=(z+speed*dt).coerceIn(minZ,maxZ)
                    val oldX=pet.x;val oldZ=pet.z;val previous=pet.scale
                    pet.trace(area,0f,z,if(speed>0f)0f else PI,dt)
                    if(previous>.02f&&pet.scale>.02f){
                        fastest=max(fastest,hypot(pet.x-oldX,pet.z-oldZ)/dt)
                        assertTrue(TrailFinder.clear(area,oldX,oldZ,pet.x,pet.z))
                    }
                    val gap=hypot(pet.x,pet.z-z)
                    if(pet.scale>.02f)lowest=min(lowest,gap)
                    if(pet.scale<.98f)blocked++
                    assertTrue(walkable(area,pet.x,pet.z))
                    frames++
                }
            }
        }
        println("Pier reversals: $frames steps, $blocked partial, gap=$lowest speed=$fastest")
        assertTrue(lowest>1.483f)
        assertTrue(fastest<5.05f)
        assertTrue(blocked<frames*.04)
    }
    @Test fun lateFramesCannotCrossWallsOrEachOther(){
        val r=Random(14401)
        var seen=0;var total=0
        for(i in places.indices){
            val d=TrailDrive();val f=Footprints()
            var x=places[i].spawnX;var z=places[i].spawnZ
            var turn=0f
            repeat(7500){n->
                if(n%27==0)turn=if(n%81==0)turn+PI else r.nextFloat()*TAU
                val dt=if(n%25==0).076f else .01f+r.nextFloat()*.026f
                val sx=f.x;val sz=f.z;val was=f.scale
                d.step(i,x,z,0f,1f,turn,3.36f,emptyList(),0,dt,false)
                if(d.distance<.0002f)turn+=1.18f
                x=d.x;z=d.z
                f.trace(i,x,z,turn,dt)
                if(was>.025f&&f.scale>.025f){
                    assertTrue("jump $i",hypot(f.x-sx,f.z-sz)<dt*5.06f)
                    assertTrue("blocked $i",TrailFinder.clear(i,sx,sz,f.x,f.z))
                }
                if(f.scale>.025f){
                    assertTrue(hypot(x-f.x,z-f.z)>=1.48f)
                    if(f.scale>.98f)seen++
                }
                assertTrue(f.angle.isFinite()&&f.walking in 0f..1f)
                total++
            }
        }
        println("Mixed-load companion locomotion: $seen fully visible / $total")
        assertTrue(seen>total*.91)
    }
    @Test fun residentsGreetOnceThenListenAndCanWelcomeUsAgain(){
        for(i in locals.indices){
            val n=NeighborMotion(i)
            var peak=0f;var largest=0f
            repeat(900){
                val t=it/60f;val old=n.hand
                n.animate(1/60f,t,0f,0f,0f,it<450||it>704,it in 147..340,false,false)
                largest=max(largest,abs(n.hand-old))
                if(it<144)peak=max(peak,n.hand)
                if(it in 170..690)assertTrue(n.wave<.03f)
                if(it==763)assertTrue(n.wave>.78f)
            }
            assertTrue(peak>74f&&largest<10.5f)
        }
    }
}
