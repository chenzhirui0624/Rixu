package cn.rixu.daily

import android.content.res.AssetManager
import android.opengl.GLES30 as G
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.zip.CRC32
import kotlin.math.max
import kotlin.math.sqrt

/** Immutable 32 byte bind vertices, including four normalised influences
 * and a two-coordinate eyelid target. Each worn item uses an index range. */
internal class FurSurface private constructor(buffer:ByteBuffer){
    companion object{
        fun read(raw:ByteBuffer):FurSurface{
            require(raw.remaining() in 32..1_500_000&&ByteOrder.nativeOrder()==ByteOrder.LITTLE_ENDIAN)
            val data=raw.slice().order(ByteOrder.LITTLE_ENDIAN)
            val expected=data.int
            require(CRC32().apply{update(data.duplicate())}.value.toInt()==expected)
            return FurSurface(data)
        }
        fun load(assets:AssetManager,lite:Boolean):FurSurface{
            val file=if(lite)"garden/siam_lite.rxm" else "garden/siam.rxm"
            val bytes=try{
                assets.openFd(file).use{fd->
                    fd.createInputStream().use{it.channel.map(FileChannel.MapMode.READ_ONLY,fd.startOffset,fd.length)}
                }
            }catch(_:Exception){
                // Some installers re-compress files. Do not depend on mapping.
                val original=assets.open(file).use{it.readBytes()}
                ByteBuffer.allocateDirect(original.size).apply{put(original);rewind()}
            }
            return read(bytes)
        }
    }
    init{require(buffer.int==0x3255414d)}
    val count=buffer.int
    val indices=buffer.int
    val shellPoints=buffer.int
    val shellIndices=buffer.int
    private val groups=buffer.int.also{require(it==14)}
    val ends=IntArray(groups)
    val limits=IntArray(groups)
    val data:ByteBuffer
    val elements:ByteBuffer
    init{
        require(buffer.int==CatSkeleton.COUNT&&count in 1..65535&&indices in 3..300000)
        require(shellPoints in 1..count&&shellIndices in 3..indices&&shellIndices%3==0)
        for(i in 0 until groups){
            ends[i]=buffer.int;limits[i]=buffer.int
            require(ends[i]>(if(i==0)shellPoints else ends[i-1]))
            require(limits[i]>(if(i==0)shellIndices else limits[i-1])&&limits[i]%3==0)
        }
        require(ends.last()==count&&limits.last()==indices)
        require(buffer.remaining()==count*32+indices*2)
        val start=buffer.position()
        val end=buffer.limit()
        buffer.limit(start+count*32)
        data=buffer.slice().order(ByteOrder.LITTLE_ENDIAN)
        buffer.limit(end);buffer.position(start+count*32)
        elements=buffer.slice().order(ByteOrder.LITTLE_ENDIAN)
    }
}

/** Used when a driver cannot index a vertex shader matrix array. This also
 * gives the JVM tests a direct way to inspect the animated mesh vertices.
 * Scratch arrays are owned by the renderer, never allocated per pose. */
internal class SoftwareSkin(val skin:FurSurface){
    private val source=IntArray(skin.count*8).also{skin.data.asIntBuffer().get(it)}
    val vertices=IntArray(skin.count*5)
    private val blend=FloatArray(16)
    fun pose(skeleton:CatSkeleton,neck:Int=1,hat:Int=0){
        if(neck==1)apply(skeleton,0,skin.ends[1])else{
            apply(skeleton,0,skin.ends[0])
            apply(skeleton,skin.ends[neck-1],skin.ends[neck])
        }
        if(hat>0)apply(skeleton,skin.ends[hat-1],skin.ends[hat])
    }
    private fun apply(skeleton:CatSkeleton,lo:Int,hi:Int){
        val transforms=skeleton.bones
        val blink=skeleton.blink/32767f
        var i=lo*8;var dst=lo*5
        while(i<hi*8){
            val ids=source[i+5];val weights=source[i+6]
            val first=(ids and 255)*16
            val out=vertices
            out[dst+4]=source[i+4]
            if(transforms[first+15]==0f){
                out[dst]=0;out[dst+1]=0;out[dst+2]=0;out[dst+3]=127
                dst+=5;i+=8;continue
            }
            val x=Float.fromBits(source[i])
            val y=Float.fromBits(source[i+1])+source[i+7].toShort()*blink
            val z=Float.fromBits(source[i+2])+(source[i+7] shr 16)*blink
            val n=source[i+3]
            val nx=n.toByte().toFloat();val ny=(n shr 8).toByte().toFloat();val nz=(n shr 16).toByte().toFloat()
            val a:FloatArray;val off:Int
            if(weights==255){a=transforms;off=first}
            else{
                val v=(weights and 255)/255f
                for(j in 0..15)blend[j]=transforms[first+j]*v
                for(k in 1..3){
                    val w=((weights ushr (k*8)) and 255)/255f
                    if(w==0f)break
                    val start=((ids ushr (k*8)) and 255)*16
                    for(j in 0..15)blend[j]+=transforms[start+j]*w
                }
                a=blend;off=0
            }
            for(k in 0..2){
                val j=off+k
                out[dst+k]=(x*a[j]+y*a[j+4]+z*a[j+8]+a[j+12]).toRawBits()
            }
            val u=a[off]*nx+a[off+4]*ny+a[off+8]*nz
            val v=a[off+1]*nx+a[off+5]*ny+a[off+9]*nz
            val w=a[off+2]*nx+a[off+6]*ny+a[off+10]*nz
            val factor=127f/max(.001f,sqrt(u*u+v*v+w*w))
            out[dst+3]=((u*factor).toInt() and 255) or (((v*factor).toInt() and 255) shl 8) or
                (((w*factor).toInt() and 255) shl 16)
            i+=8;dst+=5
        }
    }
}

internal class FurDraw(surface:FurSurface,hardware:Boolean){
    private val ids=nextMeshIds()
    private val normalCount=surface.indices
    private val limits=surface.limits
    private val fallback=if(hardware)null else SoftwareSkin(surface)
    private val buffer=fallback?.let{ByteBuffer.allocateDirect(surface.count*20).order(ByteOrder.nativeOrder()).asIntBuffer()}
    init{
        G.glBindVertexArray(ids[0]);G.glBindBuffer(G.GL_ARRAY_BUFFER,ids[1])
        val stride=if(hardware)32 else 20
        if(hardware)G.glBufferData(G.GL_ARRAY_BUFFER,surface.count*stride,surface.data,G.GL_STATIC_DRAW)
        else G.glBufferData(G.GL_ARRAY_BUFFER,surface.count*stride,null,G.GL_STREAM_DRAW)
        G.glBindBuffer(G.GL_ELEMENT_ARRAY_BUFFER,ids[2])
        G.glBufferData(G.GL_ELEMENT_ARRAY_BUFFER,normalCount*2,surface.elements,G.GL_STATIC_DRAW)
        for(k in 0..if(hardware)5 else 2)G.glEnableVertexAttribArray(k)
        G.glVertexAttribPointer(0,3,G.GL_FLOAT,false,stride,0)
        G.glVertexAttribPointer(1,4,G.GL_BYTE,true,stride,12)
        G.glVertexAttribPointer(2,4,G.GL_UNSIGNED_BYTE,false,stride,16)
        if(hardware){
            G.glVertexAttribPointer(3,4,G.GL_UNSIGNED_BYTE,false,stride,20)
            G.glVertexAttribPointer(4,4,G.GL_UNSIGNED_BYTE,true,stride,24)
            G.glVertexAttribPointer(5,2,G.GL_SHORT,true,stride,28)
        }
        G.glBindVertexArray(0)
    }
    private fun piece(idx:Int){
        val start=limits[idx-1]
        G.glDrawElements(G.GL_TRIANGLES,limits[idx]-start,G.GL_UNSIGNED_SHORT,start*2)
    }
    fun draw(skeleton:CatSkeleton,neck:Int,hat:Int){
        G.glBindVertexArray(ids[0])
        if(fallback!=null){
            fallback.pose(skeleton,neck,hat)
            val data=checkNotNull(buffer)
            data.clear();data.put(fallback.vertices);data.rewind()
            G.glBindBuffer(G.GL_ARRAY_BUFFER,ids[1])
            G.glBufferData(G.GL_ARRAY_BUFFER,data.capacity()*4,data,G.GL_STREAM_DRAW)
        }
        G.glDrawElements(G.GL_TRIANGLES,limits[if(neck==1)1 else 0],G.GL_UNSIGNED_SHORT,0)
        if(neck>1)piece(neck)
        if(hat>0)piece(hat)
        G.glBindVertexArray(0)
    }
}
