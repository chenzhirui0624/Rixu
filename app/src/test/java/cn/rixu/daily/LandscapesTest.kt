package cn.rixu.daily

import org.junit.Test
import org.junit.Assert.*

class LandscapesTest {
    @Test fun sharedPolesAndConeTipsKeepTheirWindingAndArea(){
        val theData=Geo::class.java.getDeclaredField("data").apply{isAccessible=true}
        val theFaces=Geo::class.java.getDeclaredField("faces").apply{isAccessible=true}
        for(n in listOf(3,4,7,8,9,14,19,40)){
            for(kind in 0..3){
                val bands=2+n/2
                val mesh=Geo(8)
                if(kind==0){
                    mesh.o(0f,0f,0f,.47f,1.2f,.77f,0xffccaa,n,bands,yaw=.5f,roll=-.3f,tilt=.7f)
                    assertEquals(2+n*(bands-1),mesh.vertices)
                    assertEquals(6*n*(bands-1),mesh.size)
                }else{
                    mesh.tube(V(0f,-.7f,0f),V(0f,.7f,0f),if(kind==2)0f else .5f,
                        if(kind==1)0f else .58f,0xffccaa,n)
                    assertEquals((if(kind==3)6 else 3)*(2*n-2),mesh.size)
                }
                val data=theData.get(mesh) as IntArray
                val indices=theFaces.get(mesh) as ShortArray
                fun p(k:Int):V{
                    val idx=indices[k].toInt() and 65535
                    assertTrue(idx in 0 until mesh.vertices)
                    val i=5*idx
                    return V(Float.fromBits(data[i]),Float.fromBits(data[i+1]),Float.fromBits(data[i+2]))
                }
                for(i in 0 until mesh.size step 3){
                    val a=p(i);val b=p(i+1);val c=p(i+2)
                    val nrm=(b-a).cross(c-a)
                    assertTrue(nrm.x*nrm.x+nrm.y*nrm.y+nrm.z*nrm.z>1e-14f)
                    if(kind==0)assertTrue(a.x*nrm.x+a.y*nrm.y+a.z*nrm.z>0f)
                }
            }
        }
    }

    @Test fun everyStaticBatchFitsOneHandoffAndKeepsOriginalTopology(){
        val work=GeometrySpace(100)
        var total=0L;var weatherBytes=0L
        for(i in places.indices){
            val art=GardenArt(i,work).apply{buildScene()}
            val packet=art.freeze()
            assertEquals(art.vertices,packet.vertices);assertEquals(art.size,packet.size)
            assertEquals(art.vertices*20+art.size*(if(art.vertices<=65536)2 else 4),packet.bytes)
            assertTrue("scene $i, ${packet.bytes} bytes",packet.bytes in 1..(1536*1024))
            total+=packet.bytes
            if(i>=6){Weather(i,art);weatherBytes+=art.freeze().bytes-packet.bytes}
        }
        assertTrue("GPU residency",total+weatherBytes<=8L*1024L*1024L)
        println("World: $total static + $weatherBytes animated = ${total+weatherBytes} bytes of geometry across ${places.size} areas")
        // Wide-index promotion must retain all triangles. A new batch using the
        // same scratch space returns to compact indices.
        val g=Geo(2)
        repeat(65538){g.vertex(it.toFloat(),1f,0f,0f,1f,0f,JADE)}
        g.tri(1,2,65535);g.tri(3,65536,65537)
        assertEquals(65538*20+6*4,g.freeze().bytes)
        val small=Geo(3,work).apply{box(0f,0f,0f,1f,1f,1f,OAK)}
        assertEquals(small.vertices*20+small.size*2,small.freeze().bytes)
    }
    @Test fun quickChangesAndPauseNeverWaitOnStaleWork(){
        val shelf=Landscapes()
        fun await(i:Int):Landscape{
            val end=System.nanoTime()+4_000_000_000L
            while(System.nanoTime()<end){
                val item=shelf.take(i)
                if(item!=null)return item
                Thread.sleep(1)
            }
            error("missed area $i")
        }
        try{
            for(compact in listOf(true,false,true)){
                shelf.start(0,compact);shelf.contextCreated(0)
                val maxBytes=(if(compact)1536 else 3072)*1024
                for(i in listOf(0,7,2,6,10,4,9,1,5,11,8,0,3)){
                    repeat(32){shelf.predict((it*5+i)%places.size)}
                    val p=await(i)
                    assertEquals(GardenArt(i).apply{buildScene()}.size,p.size)
                    assertEquals(i>=6,p.weather!=null)
                    assertEquals(i>=6,p.mesh.size>p.size)
                    shelf.displayed(i,1 shl i,true)
                    assertTrue(shelf.bytes() in 0..maxBytes)
                    assertFalse(shelf.ready(i))
                    assertTrue(shelf.installed(i))
                    val preview=(i+4)%12
                    shelf.changes((1 shl i) or (1 shl preview),false,0)
                    assertTrue(shelf.installed(i)&&shelf.installed(preview))
                    shelf.changes(1 shl i,false,0)
                    assertFalse(shelf.installed(preview))
                }
                shelf.predict(4);shelf.stop()
                assertEquals(0,shelf.bytes())
            }
        }finally{shelf.stop(permanent=true)}
    }
}
