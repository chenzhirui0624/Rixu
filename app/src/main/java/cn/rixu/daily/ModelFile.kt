package cn.rixu.daily

import android.content.res.AssetManager
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.zip.CRC32

/**
 * A file is an immutable bind pose. No player data, matrices, progress, crops
 * or movable furniture are stored here. Only the bytes the GPU used to receive
 * after generating this particular batch on device, and small lookup tables.
 */
internal class ModelFile private constructor(val key:Int,source:ByteBuffer):GeometryBatch{
    companion object{
        const val MAGIC=0x314d5852 // RXM1, little endian
        const val CAT=12
        const val FIRST_LOCAL=13
        const val MAX_SIZE=2*1024*1024
        fun path(key:Int)="garden/mesh_$key.rxm"
        fun read(key:Int,file:ByteBuffer):ModelFile{
            require(file.isDirect&&file.remaining() in 48..MAX_SIZE&&
                ByteOrder.nativeOrder()==ByteOrder.LITTLE_ENDIAN)
            val view=file.slice().order(ByteOrder.LITTLE_ENDIAN)
            val expected=view.int
            val crc=CRC32().apply{update(view.duplicate())}
            require(crc.value.toInt()==expected)
            return ModelFile(key,view)
        }
    }

    override val size:Int
    override val bytes:Int
    val primary:Int
    val pieces:Int
    val links:ByteArray
    val bounds:FloatArray
    val ranges:IntArray
    val attributes:ByteBuffer
    val elements:ByteBuffer
    private val covers:Array<Foreground>
    private val short:Boolean

    init{
        require(source.int==MAGIC&&source.int==key)
        val count=source.int
        size=source.int
        primary=source.int
        val step=source.int
        val foreground=source.int
        val n=source.int
        pieces=source.int
        val grid=source.int
        val page=source.int
        require(page==LandscapeBlocks.PAGE)
        require(count in 1..100_000&&size in 3..600_000&&size%3==0)
        require(primary in 3..size&&primary%3==0)
        require(step==4||step==2&&count<=65536)
        short=step==2
        val map=key in places.indices
        require(foreground in 0..2048&&pieces in 0..256)
        require(n==if(map)((primary+page-1)/page)*6 else 0)
        require(grid==if(map)TrailFinder.GRID_BYTES else 0)
        require(map||(pieces>0&&primary==size&&foreground==0))
        val pad=(4-grid%4)%4
        bytes=count*20+size*step
        require(source.remaining()==foreground*32+n*4+pieces*16+grid+pad+bytes)
        var last=0
        covers=Array(foreground){
            val first=source.int
            val end=source.int
            require(first in last until end&&end<=primary&&end%3==0&&first%3==0)
            last=end
            Foreground(first,end,source.float,source.float,source.float,source.float,source.float,source.int!=0)
        }
        bounds=FloatArray(n){source.float}
        ranges=IntArray(pieces*4){source.int}
        last=if(map)primary else 0
        for(i in ranges.indices step 4){
            val first=ranges[i];val length=ranges[i+1]
            val slot=ranges[i+2];val copies=ranges[i+3]
            require(first==last&&length in 0..size&&length%3==0&&copies in 1..128&&slot>=0)
            last=first+length*copies
        }
        require(last==size)
        links=ByteArray(grid)
        source.get(links)
        source.position(source.position()+pad)
        val start=source.position()
        source.limit(start+count*20)
        attributes=source.slice().order(ByteOrder.LITTLE_ENDIAN)
        source.limit(start+bytes)
        source.position(start+count*20)
        elements=source.slice().order(ByteOrder.LITTLE_ENDIAN)
    }

    fun piece(rig:RigParts,index:Int,slot:Int,copies:Int):RigPiece{
        val k=index*4
        require(index<pieces&&ranges[k+2]==slot&&ranges[k+3]==copies)
        return RigPiece(rig,ranges[k],ranges[k+1],slot,copies)
    }

    override fun partition(primaryCount:Int):LandscapeBlocks{
        require(primaryCount==primary)
        // Every live mesh owns its culling state; the extents are read-only.
        return LandscapeBlocks(primary,bounds)
    }

    override fun upload(primaryCount:Int):Mesh{
        require(primaryCount==primary)
        val visible=Array(covers.size){i->
            val c=covers[i]
            Foreground(c.first,c.end,c.x,c.z,c.rx,c.rz,c.h,c.canopy)
        }
        return uploadBatch(attributes.limit(),elements.limit(),short,primary,visible,
            {attributes.duplicate()},{elements.duplicate()})
    }
}

/** Map each uncompressed, signed asset at most once per surface. Keep no open
 * file descriptor. Under memory pressure Android may reclaim these clean pages.
 * Missing/incompatible data uses the original geometry builder, per model. */
internal class ModelFiles(assets:AssetManager){
    private val mapped=Array(ModelFile.FIRST_LOCAL+locals.size){key->lazy{
        try{
            assets.openFd(ModelFile.path(key)).use{fd->
                require(fd.length in 48L..ModelFile.MAX_SIZE.toLong())
                fd.createInputStream().use{stream->
                    val bytes=stream.channel.map(FileChannel.MapMode.READ_ONLY,fd.startOffset,fd.length)
                    ModelFile.read(key,bytes)
                }
            }
        }catch(e:Exception){
            Log.w("RixuView","Using generated model $key",e)
            null
        }
    }}
    fun get(key:Int):ModelFile?=mapped[key].value
}
