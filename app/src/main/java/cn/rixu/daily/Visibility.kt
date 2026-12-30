package cn.rixu.daily

import kotlin.math.*

/** Clip planes from the exact off-axis view-projection matrix used by the
 * renderer (including portraits and dialogue). Box tests are conservative. */
internal class ViewVolume{
    private val plane=FloatArray(24)
    fun update(m:FloatArray){
        for(p in 0..5){
            val offset=p/2
            val sign=if((p and 1)==0)1f else -1f
            for(i in 0..3)plane[4*p+i]=m[i*4+3]+sign*m[i*4+offset]
        }
    }
    fun sees(a:FloatArray,k:Int):Boolean{
        for(i in 0..20 step 4){
            val px=plane[i];val py=plane[i+1];val pz=plane[i+2]
            val x=if(px>0f)a[k+3]else a[k]
            val y=if(py>0f)a[k+4]else a[k+1]
            val z=if(pz>0f)a[k+5]else a[k+2]
            if(px*x+py*y+pz*z+plane[i+3]<-.0001f)return false
        }
        return true
    }
}

/** Divide the original index stream into contiguous blocks on the terrain
 * worker. Retain draw order and visibility fades exactly. Drawn ranges never
 * span clipped geometry unless doing so saves a disproportionately small draw. */
internal class LandscapeBlocks(val count:Int,val bounds:FloatArray){
    companion object{
        const val PAGE=3*276
    }
    val blocks=(count+PAGE-1)/PAGE
    init{require(bounds.size==blocks*6)}
    private val hidden=IntArray((blocks+1)*2)
    private var next=0
    private var end=0
    var skipped=0;private set
    var calls=0;private set
    constructor(data:IntArray,short:ShortArray,wide:IntArray?,count:Int):
            this(count,FloatArray(((count+PAGE-1)/PAGE)*6)){
        val little=java.nio.ByteOrder.nativeOrder()==java.nio.ByteOrder.LITTLE_ENDIAN
        for(p in 0 until blocks){
            var loX=Float.MAX_VALUE;var loY=loX;var loZ=loX
            var hiX=-loX;var hiY=hiX;var hiZ=hiX
            var flexible=false
            for(i in p*PAGE until min((p+1)*PAGE,count)){
                val v=(wide?.get(i)?: (short[i].toInt() and 65535))*5
                val x=Float.fromBits(data[v]);val y=Float.fromBits(data[v+1]);val z=Float.fromBits(data[v+2])
                if(x<loX)loX=x;if(y<loY)loY=y;if(z<loZ)loZ=z
                if(x>hiX)hiX=x;if(y>hiY)hiY=y;if(z>hiZ)hiZ=z
                val tint=data[v+4]
                if((if(little)tint ushr 24 else tint and 255)>=7)flexible=true
            }
            val j=p*6
            // Sway, ripples and flexible vegetation move relative to their bind pose.
            val border=if(flexible)max(.58f,hiY*1.1f)else .095f
            bounds[j]=loX-border;bounds[j+3]=hiX+border
            bounds[j+1]=if(flexible)min(loY,-.08f)else loY-.085f;bounds[j+4]=hiY+.085f
            bounds[j+2]=loZ-border;bounds[j+5]=hiZ+border
        }
    }
    fun mark(volume:ViewVolume?,minimum:Int){
        next=0;end=0;calls=0;skipped=0
        if(volume==null)return
        var from=-1
        for(p in 0..blocks){
            if(p<blocks&&!volume.sees(bounds,p*6)){
                if(from<0)from=p*PAGE
            }else if(from>=0){
                val to=min(count,p*PAGE)
                if(to-from>=minimum||from==0||to==count){
                    hidden[end++]=from;hidden[end++]=to
                    skipped+=to-from
                }
                from=-1
            }
        }
    }
    /** Calls proceed monotonically, including ranges separated by faded or
     * fully hidden foreground pieces. No temporary lists in the frame loop. */
    inline fun visible(first:Int,until:Int,draw:(Int,Int)->Unit){
        var start=first
        while(next<end&&start<until){
            val cut=hidden[next]
            if(cut>=until)break
            val resume=hidden[next+1]
            if(start<cut){draw(start,cut-start);calls++}
            if(resume>start)start=resume
            if(resume<=until)next+=2
        }
        if(start<until){draw(start,until-start);calls++}
    }
}
