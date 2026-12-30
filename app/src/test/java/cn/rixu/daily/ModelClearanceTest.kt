package cn.rixu.daily

import kotlin.math.*
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

/** Independent of the travel grid. Sample rendered triangles, then test ellipsoids
 * representing the moving extremities, including during a jump with a wide hat.
 * Finite samples are regression coverage, not a proof about every possible camera. */
class ModelClearanceTest{
    private class Field{
        private class Sample(val x:Float,val y:Float,val z:Float,val kind:Int)
        private val columns=Array(96*96){ArrayList<Sample>()}
        var centerX=0f;var centerZ=0f;var time=0f
        var friendX=40f;var friendZ=40f
        var material=-1
        private fun cell(p:Float)=floor(p*4f+48f).toInt().coerceIn(0,95)
        private val seen=HashSet<Long>()
        fun size()=seen.size
        fun scene(art:Geo){
            fun raw(name:String)=Geo::class.java.getDeclaredField(name).apply{isAccessible=true}.get(art)
            val data=raw("data") as IntArray
            val short=raw("faces") as ShortArray
            val wide=raw("wide") as IntArray?
            fun point(index:Int):V{
                val i=(wide?.get(index)?: (short[index].toInt() and 65535))*5
                return V(Float.fromBits(data[i]),Float.fromBits(data[i+1]),Float.fromBits(data[i+2]))
            }
            for(k in 0 until art.size step 3){
                val color=data[5*(wide?.get(k)?: (short[k].toInt() and 65535))+4]
                val kind=if(java.nio.ByteOrder.nativeOrder()==java.nio.ByteOrder.LITTLE_ENDIAN)color ushr 24 else color and 255
                val a=point(k);val b=point(k+1);val c=point(k+2)
                if(maxOf(a.y,b.y,c.y)<.2f||minOf(a.y,b.y,c.y)>2.75f)continue
                if(minOf(a.x,b.x,c.x)>9.21f||maxOf(a.x,b.x,c.x)<-9.21f)continue
                if(minOf(a.z,b.z,c.z)>9.21f||maxOf(a.z,b.z,c.z)<-9.21f)continue
                val u=b-a;val v=c-a
                val n=ceil(maxOf(abs(u.x),abs(u.z),abs(u.y),abs(v.x),abs(v.z),abs(v.y))/.071f).toInt().coerceIn(1,265)
                for(i in 0..n)for(j in 0..n-i){
                    val s=i.toFloat()/n;val t=j.toFloat()/n
                    val y=a.y+u.y*s+v.y*t
                    if(y<.2f||y>2.76f)continue
                    val x=a.x+u.x*s+v.x*t;val z=a.z+u.z*s+v.z*t
                    val code=(((x+14f)*24).roundToLong() shl 24) or (((z+14f)*24).roundToLong() shl 12) or (y*24).roundToLong()
                    if(seen.add(code or (kind.toLong() shl 48)))columns[cell(x)*96+cell(z)].add(Sample(x,y,z,kind))
                }
            }
        }
        fun contact(x:Float,y:Float,z:Float,r:Float,h:Float):V?{
            val horizontal=r*r
            val aspect=horizontal/(h*h)
            val span=r+if(y-h<.46f).195f else .043f
            for(i in cell(x-span)..cell(x+span))for(j in cell(z-span)..cell(z+span)){
                val bin=columns[i*96+j]
                for(k in bin.indices){
                    val pt=bin[k]
                    var ax=pt.x;var ay=pt.y;var az=pt.z
                    if(pt.kind==7||pt.kind==8){
                        var dx=ax-centerX;var dz=az-centerZ
                        val ex=ax-friendX;val ez=az-friendZ
                        if(ex*ex+ez*ez<dx*dx+dz*dz){dx=ex;dz=ez}
                        val weight=1f-((dx*dx+dz*dz-.46f)/.93f).unitStep()
                        val stem=max(0f,ay-(if(pt.kind==8)-.04f else .018f))
                        ax+=dx*stem*.81f*weight;az+=dz*stem*.81f*weight
                        ax+=.086f*stem*sin(1.43f*time+az*.73f+ax*.53f)*(1f-weight)
                        ay-=stem*weight
                    }else if(pt.kind==3)ax+=.024f*sin(1.6f*time+ax*.9f+az*.67f)*min(2f,max(0f,ay-1.65f))
                    if((ay-y).squared()*aspect+(ax-x).squared()+(az-z).squared()<horizontal){material=pt.kind;return V(ax,ay,az)}
                }
            }
            return null
        }
    }
    @Test fun overlapDuringRealTurnsWithAMovingCompanion(){
        val random=Random(441170)
        val collisions=sortedMapOf<String,Int>()
        val moment=now()-3_600_000L
        val loaded=Pet().copy(unlocked=furnishings.keys+outfits+decorItems,active=furnishings.keys,
            plots=List(6){i->Crop(seeds[i%seeds.size].name,moment,moment)},
            town=Town(story=30,home=3,landmark=1,stamps=places.indices.toSet(),
                decor=listOf("晶簇盆景","风帆模型","花田风车")))
        var steps=0;var probes=0;var visible=0;var closest=99f
        for(area in places.indices){
            val field=Field()
            field.scene(GardenArt(area).apply{buildScene()})
            field.scene(Geo().apply{extras(loaded.visit(area),area)})
            val buddy=Footprints()
            val drive=TrailDrive()
            val pet=CatMotion()
            val scale=catScale(area)
            var x=places[area].spawnX;var z=places[area].spawnZ
            var yaw=0f;var target=0f;var heading=0f;var phase=0f;var speed=0f;var bend=0f
            var elapsed=0f;var height=floorAt(area,x,z)
            val resident=sites[area].firstOrNull{it.key.startsWith("local")}
            fun report(tag:String,n:Int,a:Float,b:Float,c:Float,other:String){
                val key="$area/$tag"
                if(key !in collisions)println("$key tick=$n pet=$x,$z yaw=$yaw follower=${buddy.x},${buddy.z} hit=$a,$b,$c vs $other shader=${field.material} scale=${buddy.scale}")
                collisions[key]=(collisions[key]?:0)+1
            }
            repeat(3600){n->
                val dt=when{
                    n%25==0->.076f
                    n%19==0->.050f
                    n%4==0->1f/60f
                    else->.011f+random.nextFloat()*.025f
                }
                elapsed+=dt
                if(n%34==0)heading=if(n%102==0)heading+PI else random.nextFloat()*TAU
                val strength=if(n%180 in 0..13)0f else if(n%111<24).34f else .98f
                drive.step(area,x,z,0f,strength,heading,3.36f,emptyList(),0,dt,false)
                val dist=drive.distance
                if(dist>.0004f)target=atan2(drive.x-x,drive.z-z)
                else if(strength>0f)heading+=.86f else target+=4.8f*dt
                x=drive.x;z=drive.z
                val before=yaw
                yaw=turnTo(yaw,target,dt,18f,12.2f)
                bend=mix(bend,((yaw-before)*.116f/dt).coerceIn(-1f,1f),ease(15f,dt))
                val gait=if(dist<.0001f)0f else (.48f+.52f*dist/(dt*3.36f)).coerceAtMost(1f)
                speed=mix(speed,gait,ease(if(gait<speed)14f else 21f,dt))
                if(dist>.0004f)phase=(phase+dist*TAU/(CAT_CYCLE*scale*max(.53f,speed)))%TAU
                buddy.trace(area,x,z,yaw,dt)
                val here=buddy.scale>FRIEND_VISIBLE
                val deck=floorAt(area,x,z)
                height=max(deck,mix(height,deck,ease(25f,dt)))
                field.centerX=x;field.centerZ=z;field.time=elapsed
                field.friendX=if(here)buddy.x else 40f
                field.friendZ=if(here)buddy.z else 40f
                pet.animate(area,x,z,yaw,height,scale,elapsed,dt,phase,speed,bend,"",0f,false,false,field.friendX,field.friendZ)
                val s=sin(yaw);val c=cos(yaw)
                val fy=floorAt(area,buddy.x,buddy.z)
                fun scenery(label:String,a:Float,b:Float,d:Float,r:Float,h:Float){
                    probes++
                    val found=field.contact(a,b,d,r,h)
                    if(found!=null)report(label,n,a,b,d,found.toString())
                }
                fun cat(label:String,lx:Float,ly:Float,lz:Float,radius:Float,ry:Float=radius){
                    val a=x+scale*(lx*c+lz*s)
                    val b=height+scale*ly
                    val d=z+scale*(lz*c-lx*s)
                    val radiusWorld=radius*scale
                    scenery(label,a,b,d,radiusWorld,ry*scale)
                    if(here&&b+ry*scale>fy+.27f&&b-ry*scale<fy+1.5f){
                        val gap=hypot(a-buddy.x,d-buddy.z)-radiusWorld-(if(b>fy+.63f).435f else .36f)
                        closest=min(closest,gap)
                        if(gap<0f)report("friend-$label",n,a,b,d,"companion")
                    }
                    if(resident!=null&&b+ry*scale>.735f&&b-ry*scale<1.991f&&resident.distance(a,d)<.557f+radiusWorld)
                        report("resident-$label",n,a,b,d,"resident")
                }
                for(leg in pet.legs){
                    cat("moving paw",leg.soleX,leg.footY+.086f,leg.footZ,.135f,.087f)
                    cat("moving knee",leg.kneeX,leg.kneeY,leg.kneeZ,.108f)
                }
                for(k in pet.tailX.indices)cat("moving tail",pet.tailX[k],pet.tailY[k],pet.tailZ[k],.094f)
                val tilt=pet.tilt*PI/180f
                val roll=pet.roll*PI/180f
                val dy=pet.headHeight*cos(tilt)-pet.headForward*sin(tilt)
                val dz=pet.headHeight*sin(tilt)+pet.headForward*cos(tilt)
                cat("moving face",-sin(roll)*dy,pet.center+cos(roll)*dy,dz,.478f,.401f)
                if(here){
                    visible++
                    scenery("buddy head",buddy.x,fy+1.04f,buddy.z,.448f,.391f)
                    scenery("buddy torso",buddy.x,fy+.48f,buddy.z,.336f,.286f)
                    scenery("buddy hat",buddy.x,fy+1.406f,buddy.z,.414f,.152f)
                    if(resident!=null&&resident.distance(buddy.x,buddy.z)<1.06f)
                        report("pair of visitors",n,buddy.x,fy,buddy.z,"resident")
                }
                steps++
            }
        }
        println("Moving actor coverage $steps steps, $visible visible, $probes probes, closest $closest, hits $collisions")
        assertTrue(visible>steps*.90)
        assertTrue(collisions.toString(),collisions.isEmpty())
    }

    @Test fun sampleSkinAgainstScenery(){
        val rnd=Random(427377)
        val collisions=sortedMapOf<String,Int>()
        val first=HashSet<String>()
        val t=now()-600_000
        val loaded=Pet().copy(unlocked=furnishings.keys+outfits+decorItems,active=furnishings.keys,plots=seeds.map{Crop(it.name,t,t)},
            town=Town(story=30,home=3,landmark=1,stamps=places.indices.toSet(),decor=listOf("晶簇盆景","风帆模型","花田风车")))
        var poses=0;var probes=0;var samples=0
        for(i in places.indices){
            val field=Field()
            field.scene(GardenArt(i).apply{buildScene()})
            field.scene(Geo().apply{extras(loaded.visit(i),i)})
            samples+=field.size()
            val scale=catScale(i)
            val p=CatMotion()
            val person=sites[i].firstOrNull{it.key.startsWith("local")}
            fun evaluate(x:Float,z:Float,a:Float,mode:Int){
                val base=floorAt(i,x,z)
                val sn=sin(a);val cs=cos(a)
                val phase=rnd.nextFloat()*TAU
                field.centerX=x;field.centerZ=z;field.time=phase
                p.reset()
                if(mode==1)p.start("jump",.72f)
                val action=when(mode){1->"jump";2->"love";3->"food";4->"nap";else->""}
                val frames=when(mode){1->9;2,3->6;4->12;else->1}
                repeat(frames){
                    p.animate(i,x,z,a,base,scale,phase+it*.04f,.04f,phase,if(mode==0)1f else 0f,
                        if(mode==0)cos(phase)else 0f,action,1.34f,false,false)
                }
                fun hit(part:String,lx:Float,ly:Float,lz:Float,r:Float,h:Float=r){
                    val qx=x+(lx*cs+lz*sn)*scale;val qz=z+(lz*cs-lx*sn)*scale;val qy=base+ly*scale
                    probes++
                    val found=field.contact(qx,qy,qz,r*scale,h*scale)
                    if(found!=null){
                        val key="$i/$part"
                        collisions[key]=1+(collisions[key]?:0)
                        if(first.add(key))println("$key at $x $z yaw $a mode $mode with $found probe=($qx,$qy,$qz)")
                    }
                    if(person!=null&&qy+h*scale>.735f&&qy-h*scale<1.991f){
                        val gap=person.distance(qx,qz)
                        if(gap<.557f+r*scale){
                            val key="$i/resident-$part"
                            collisions[key]=1+(collisions[key]?:0)
                            if(first.add(key))println("$key at $x $z yaw $a mode $mode distance $gap")
                        }
                    }
                }
                for(k in p.tailX.indices)hit("tail",p.tailX[k],p.tailY[k],p.tailZ[k],.096f)
                for(v in p.legs){
                    hit("paw",v.soleX,v.footY+.086f,v.footZ,.135f,.087f)
                    hit("knee",v.kneeX,v.kneeY,v.kneeZ,.108f)
                }
                hit("body",0f,p.center,-.383f,.329f,.355f)
                val rad=PI/180f
                val hp=p.headPitch*rad;val ht=p.headRoll*rad
                fun head(part:String,y:Float,z0:Float,r:Float,h:Float){
                    val ax=-sin(ht)*y;val ay=cos(ht)*y
                    val x1=ax*cos(p.headYaw*rad)+z0*sin(p.headYaw*rad)
                    val z1=z0*cos(p.headYaw*rad)-ax*sin(p.headYaw*rad)
                    val y2=p.headHeight+ay*cos(hp)-z1*sin(hp)
                    val z2=p.headForward+ay*sin(hp)+z1*cos(hp)
                    val y3=y2*cos(p.tilt*rad)-z2*sin(p.tilt*rad)
                    val z3=y2*sin(p.tilt*rad)+z2*cos(p.tilt*rad)
                    hit(part,x1*cos(p.roll*rad)-y3*sin(p.roll*rad),p.center+x1*sin(p.roll*rad)+y3*cos(p.roll*rad),z3,r,h)
                }
                head("head",0f,0f,.48f,.404f)
                head("nose",-.104f,.457f,.053f,.05f)
                head("brim",.344f,-.045f,.602f,.079f)
                head("hat",.507f,-.056f,.342f,.185f)
                poses++
            }
            val a=places[i]
            for(s in sites[i]){
                val end=s.routeFrom(i,a.spawnX,a.spawnZ).last()
                for(k in 0..29)evaluate(end.x,end.z,k*TAU/30,k%5)
            }
            var points=0
            while(points<232){
                var x=rnd.nextFloat()*16f-8f;var z=rnd.nextFloat()*16f-8f
                if(!walkable(i,x,z))continue
                val direction=rnd.nextFloat()*TAU
                val tx=x+1.2f*sin(direction);val tz=z+1.2f*cos(direction)
                if(TrailFinder.clear(i,x,z,tx,tz))continue
                var l=0f;var h=1f
                repeat(12){
                    val q=(l+h)*.5f
                    if(TrailFinder.clear(i,x,z,mix(x,tx,q),mix(z,tz,q)))l=q else h=q
                }
                x=mix(x,tx,l);z=mix(z,tz,l)
                assertTrue(walkable(i,x,z))
                for(k in 0..11)evaluate(x,z,direction+k*TAU/12,k%5)
                points++
            }
        }
        println("Skin collision audit: $poses poses, $probes samples against $samples mesh points. Hits $collisions")
        assertTrue(poses>35000&&probes>780000)
        assertTrue(collisions.toString(),collisions.isEmpty())
    }
}
