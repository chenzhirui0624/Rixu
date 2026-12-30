package cn.rixu.daily

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import org.junit.Assert.*
import org.junit.Test

/**
 * Single source of geometry: the same recipes as the on-device fallback.
 * RIXU_BAKE_MODELS=yes enables an explicit offline regeneration. Normal test
 * runs are read-only and catch stale geometry, ranges, bounds and walk grids.
 */
class PackagedModelsTest {
    private data class Draft(val batch:PackedGeometry,val fixed:Int,val rig:List<RigPiece>,val grid:ByteArray)
    private fun draft(key:Int):Draft{
        val pieces=ArrayList<RigPiece>()
        val scene=key in places.indices
        val source=if(scene)GardenArt(key,GeometrySpace(48000)).apply{buildScene()}else Geo(9200)
        val primary=source.size
        val rig=RigParts(source,!scene,record={pieces.add(it)})
        when{
            key==ModelFile.CAT->CatModel(rig)
            key>=ModelFile.FIRST_LOCAL->NeighborArt(key-ModelFile.FIRST_LOCAL,rig)
            key>=6->Weather(key,rig)
        }
        return Draft(source.freeze(),if(scene)primary else source.size,pieces,if(scene)TrailFinder.prepare(key)else byteArrayOf())
    }
    private fun encode(key:Int,src:Draft):ByteArray{
        check(ByteOrder.nativeOrder()==ByteOrder.LITTLE_ENDIAN)
        val buffer=ByteBuffer.allocate(ModelFile.MAX_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        val g=src.batch
        val bounds=if(src.grid.isNotEmpty())g.partition(src.fixed).bounds else floatArrayOf()
        val header=intArrayOf(ModelFile.MAGIC,key,g.vertices,g.size,src.fixed,if(g.wide==null)2 else 4,
            g.sections.size,bounds.size,src.rig.size,src.grid.size,LandscapeBlocks.PAGE)
        buffer.putInt(0) // Store the CRC up front; ZIP entries then have distinct checksums.
        for(v in header)buffer.putInt(v)
        for(c in g.sections){
            buffer.putInt(c.first);buffer.putInt(c.end)
            buffer.putFloat(c.x);buffer.putFloat(c.z);buffer.putFloat(c.rx);buffer.putFloat(c.rz);buffer.putFloat(c.h)
            buffer.putInt(if(c.canopy)1 else 0)
        }
        for(v in bounds)buffer.putFloat(v)
        for(r in src.rig){
            buffer.putInt(r.first);buffer.putInt(r.count);buffer.putInt(r.slot);buffer.putInt(r.copies)
        }
        buffer.put(src.grid)
        while(buffer.position()%4!=0)buffer.put(0)
        for(v in g.data)buffer.putInt(v)
        for(v in g.faces)buffer.putShort(v)
        g.wide?.let{for(v in it)buffer.putInt(v)}
        buffer.putInt(0,CRC32().apply{update(buffer.array(),4,buffer.position()-4)}.value.toInt())
        return buffer.array().copyOf(buffer.position())
    }
    private fun direct(raw:ByteArray):ByteBuffer=ByteBuffer.allocateDirect(raw.size+19).apply{
        position(19);put(raw);position(19)
    }.asReadOnlyBuffer()
    @Test fun geometryMatchesRecipesAndAllAnimatedSections(){
        val bake=System.getenv("RIXU_BAKE_MODELS")=="yes"
        val keys=0 until ModelFile.FIRST_LOCAL+locals.size
        check(places.size==ModelFile.CAT&&locals.size==6)
        var total=0L;var verts=0;var tris=0;var joints=0
        for(key in keys){
            val d=draft(key)
            val contents=encode(key,d)
            val file=File("src/main/assets",ModelFile.path(key))
            val packed=ModelFile.read(key,direct(contents))
            assertEquals(d.batch.bytes,packed.bytes)
            assertEquals(d.fixed,packed.primary)
            assertEquals(d.rig.size,packed.pieces)
            assertArrayEquals(d.grid,packed.links)
            val data=IntArray(packed.attributes.limit()/4)
            packed.attributes.asIntBuffer().get(data)
            assertArrayEquals(d.batch.data,data)
            val faces=ShortArray(packed.elements.limit()/2)
            packed.elements.asShortBuffer().get(faces)
            assertArrayEquals(d.batch.faces,faces)
            if(key in places.indices){
                assertArrayEquals(d.batch.partition(d.fixed).bounds,packed.partition(d.fixed).bounds,0f)
                if(key>=6)Weather(key,RigParts(packed,false))
            }else{
                val saved=RigParts(packed,true)
                if(key==ModelFile.CAT)CatModel(saved)else NeighborArt(key-ModelFile.FIRST_LOCAL,saved)
                saved.detach()
            }
            if(bake){file.parentFile!!.mkdirs();file.writeBytes(contents)}
            assertArrayEquals("Regenerate ${file.name} with RIXU_BAKE_MODELS=yes",contents,file.readBytes())
            total+=file.length();verts+=d.batch.vertices;tris+=d.batch.size/3;joints+=d.rig.size
        }
        assertTrue(total<12*1024*1024)
        println("Mapped models: ${keys.count()} files, $total bytes, $verts vertices, $tris triangles, $joints moving ranges")
    }

    @Test fun rejectWrongKeyShortDataAndModifiedBlocks(){
        val data=encode(0,draft(0))
        fun rejects(key:Int,raw:ByteArray){
            assertTrue(runCatching{ModelFile.read(key,direct(raw))}.isFailure)
        }
        rejects(1,data)
        rejects(0,byteArrayOf())
        rejects(0,data.copyOf(data.size-1))
        for(place in listOf(0,36,data.size/2,data.lastIndex)){
            val copy=data.copyOf()
            copy[place]=(copy[place].toInt() xor 1).toByte()
            rejects(0,copy)
        }
    }
}
