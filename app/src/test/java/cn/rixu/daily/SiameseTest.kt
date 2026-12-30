package cn.rixu.daily

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

class SiameseTest{
    private fun bytes(name:String)=File("src/main/assets/garden/$name.rxm").readBytes()
    private val levels=listOf("siam","siam_lite")
    private fun skin(name:String)=FurSurface.read(ByteBuffer.wrap(bytes(name)))

    @Test fun bothCoatsAreClosedSingleOrientedSurfaces(){
        for(name in levels){
            val skin=skin(name)
            assertTrue(skin.shellPoints>=4000)
            val parent=IntArray(skin.shellPoints){it}
            fun root(i:Int):Int{
                var k=i
                while(parent[k]!=k){
                    parent[k]=parent[parent[k]]
                    k=parent[k]
                }
                return k
            }
            val elements=skin.elements.asShortBuffer()
            fun id(i:Int)=elements.get(i).toInt() and 65535
            val edges=HashSet<Int>(skin.shellIndices)
            for(i in 0 until skin.indices)assertTrue(id(i)<skin.count)
            for(i in 0 until skin.shellIndices){
                val a=id(i);val b=id(if(i%3==2)i-2 else i+1)
                assertTrue(a!=b&&a<skin.shellPoints&&b<skin.shellPoints)
                parent[root(a)]=root(b)
                assertTrue("repeated oriented edge",edges.add(a*65536+b))
            }
            for(e in edges)assertTrue("boundary",((e shl 16) or (e ushr 16)) in edges)
            assertTrue(parent.indices.all{root(it)==root(0)})
            assertEquals(2,skin.shellPoints-edges.size/2+skin.shellIndices/3)
            for(i in 0 until skin.count){
                val base=32*i
                val p=skin.data
                for(j in 0..2)assertTrue(abs(p.getFloat(base+j*4))<=2.5f)
                var sum=0;var last=255
                for(j in 0..3){
                    val k=p.get(base+20+j).toInt() and 255
                    val w=p.get(base+24+j).toInt() and 255
                    assertTrue(k<CatSkeleton.COUNT)
                    assertTrue(w<=last)
                    if(i<skin.shellPoints)assertTrue(k<24||w==0)
                    sum+=w;last=w
                }
                assertEquals(255,sum)
            }
            val damaged=bytes(name)
            damaged[333]=(damaged[333].toInt() xor 19).toByte()
            assertTrue(runCatching{FurSurface.read(ByteBuffer.wrap(damaged))}.isFailure)
            println("$name: V=${skin.shellPoints} E=${edges.size/2} F=${skin.shellIndices/3} components=1, boundary=0")
        }
    }

    private fun motions(sample:(String,Int,CatSkeleton)->Unit){
        val size=catScale(7)
        val rig=CatSkeleton()
        val motion=CatMotion()
        var t=0f
        for(action in listOf("still","walk","turn","run","sprint","jump","love","food","nap","nod","pose","tuck","curl","nap_tuck","nap_curl","eat_tuck","moving_curl","moving_tuck","switch")){
            motion.reset()
            var phase=0f
            val steps=if(action=="switch")100 else 30
            var a=0f;var x=0f;var z=4.5f
            for(i in 0 until steps){
                val dt=when(i%6){0->1/60f;1->1/15f;2->1/90f;3->1/24f;4->1/30f;else->1/48f}
                val run=when(action){"run","sprint","moving_tuck","moving_curl"->1f;"walk"->.52f;"switch"->if(i%23 in 10..16)1f else 0f;else->0f}
                val bend=when(action){"turn","sprint","moving_curl","moving_tuck","switch"->sin(i*.37f);else->0f}
                val travel=dt*run*if(action=="sprint")4.12f else 3.36f
                a+=dt*bend*9f
                x+=travel*sin(a);z+=travel*cos(a)
                phase+=travel*TAU/(size*CAT_CYCLE);t+=dt
                val near=when{action.endsWith("tuck")->1.32f;action.endsWith("curl")-> -1.32f;else->40f}
                val tag=when{action.startsWith("nap")->"nap";action.startsWith("eat")->"food"
                    action=="switch"->listOf("love","food","nap","jump","nod")[(i/6)%5];else->action}
                if(i==0||action=="switch"&&i%6==0)motion.start(tag,.62f)
                motion.animate(7,x,z,a,floorAt(7,x,z),size,t,dt,phase,run,bend,tag,2.1f,false,false,
                    x+near*sin(a),z+near*cos(a))
                rig.update(motion,0f,0f,0f,0f,1f)
                sample(action,i,rig)
            }
        }
    }

    @Test fun walkTurnAndPetUseTheActualMovingSurface(){
        val dump=System.getenv("RIXU_POSE_AUDIT")=="yes"
        val report=File("build/reports/siamese")
        if(dump)report.mkdirs()
        val frames=if(dump)File(report,"poses.bin").outputStream().buffered()else null
        val details=if(dump)File(report,"poses.txt").bufferedWriter()else null
        val out=ByteBuffer.allocate(CatSkeleton.COUNT*64).order(ByteOrder.LITTLE_ENDIAN)
        var count=0L;var minY=100f;var maxSpan=0f
        val cats=levels.map{SoftwareSkin(skin(it))}
        try{
            motions{action,i,rig->
                if(dump){
                    out.asFloatBuffer().put(rig.bones)
                    frames!!.write(out.array())
                    details!!.appendLine("$action $i ${rig.blink}")
                }
                for(c in cats){
                    c.pose(rig)
                    val v=c.vertices
                    for(j in 0 until c.skin.shellPoints){
                        val x=Float.fromBits(v[5*j]);val y=Float.fromBits(v[5*j+1]);val z=Float.fromBits(v[5*j+2])
                        minY=min(y,minY)
                        maxSpan=max(maxSpan,max(abs(x),max(y,abs(z))))
                        count++
                    }
                }
            }
        }finally{frames?.close();details?.close()}
        println("Animated vertices=$count range=$minY..$maxSpan")
        assertTrue(minY>=-.001f&&maxSpan<2.55f)
    }
}
