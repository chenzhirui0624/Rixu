package cn.rixu.daily

import android.opengl.GLES30 as G
import java.nio.*
import kotlin.math.*

internal const val PI=3.14159265359f
internal const val TAU=6.28318530718f
internal fun mix(a:Float,b:Float,t:Float)=a+(b-a)*t
internal fun mixColor(a:Int,b:Int,t:Float):Int{
    val f=t.coerceIn(0f,1f)
    val r=((a shr 16 and 255)*(1f-f)+(b shr 16 and 255)*f+.5f).toInt()
    val g=((a shr 8 and 255)*(1f-f)+(b shr 8 and 255)*f+.5f).toInt()
    val z=((a and 255)*(1f-f)+(b and 255)*f+.5f).toInt()
    return (r shl 16) or (g shl 8) or z
}
internal data class V(val x:Float,val y:Float,val z:Float) {
    operator fun plus(v:V)=V(x+v.x,y+v.y,z+v.z)
    operator fun minus(v:V)=V(x-v.x,y-v.y,z-v.z)
    operator fun times(f:Float)=V(x*f,y*f,z*f)
    fun cross(v:V)=V(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x)
    fun unit()=this*(1f/sqrt(x*x+y*y+z*z).coerceAtLeast(.00001f))
}
private val nativeLE=ByteOrder.nativeOrder()==ByteOrder.LITTLE_ENDIAN
private val stageBuffer=ThreadLocal<ByteBuffer>()
private fun staging(bytes:Int):ByteBuffer{
    val old=stageBuffer.get()
    if(old!=null&&old.capacity()>=bytes){old.clear();return old}
    return ByteBuffer.allocateDirect((bytes+65535) and 65535.inv()).order(ByteOrder.nativeOrder()).also{if(bytes<=3*1024*1024)stageBuffer.set(it)}
}
private val UP=V(0f,1f,0f)
private class Arc(val n:Int){
    val sn=FloatArray(n+1){sin(it*TAU/n)}
    val cs=FloatArray(n+1){cos(it*TAU/n)}
}
private val trig=Array(81){Arc(it.coerceAtLeast(1))}

/** Packed position, normal, RGB and surface class. One VBO and one index buffer per batch. */
internal class GeometrySpace(points:Int) {
    var data=IntArray(points*5)
    var faces=ShortArray(points*5)
}
internal open class Geo(points:Int=1200,private val space:GeometrySpace=GeometrySpace(points)) {
    private var data=space.data
    private var faces=space.faces
    private var wide:IntArray?=null
    var vertices=0;private set
    var size=0;private set
    private val sections=ArrayList<Foreground>()
    /** Record an opaque prop as one range. The camera hides the whole range when the prop
     * would be between the lens and the animal. Keep the baked ground shadow. */
    fun cover(begin:Int,x:Float,z:Float,rx:Float,rz:Float,h:Float,canopy:Boolean=false){
        if(size<=begin)return
        check(sections.isEmpty()||sections.last().end<=begin)
        sections+=Foreground(begin,size,x,z,rx,rz,h,canopy)
    }
    var fx=0f
    var ox=0f;var oy=0f;var oz=0f
    fun offset(x:Float=0f,y:Float=0f,z:Float=0f){ox=x;oy=y;oz=z}
    fun vertex(x:Float,y:Float,z:Float,nx:Float,ny:Float,nz:Float,tint:Int,extra:Float=fx):Int{
        // 20 bytes per vertex: float3, signed normalized xyz + padding, RGB + material.
        var i=vertices*5
        if(i+5>data.size){data=data.copyOf(data.size*2);space.data=data}
        data[i++]=(x+ox).toRawBits();data[i++]=(y+oy).toRawBits();data[i++]=(z+oz).toRawBits()
        val scale=127f/sqrt((nx*nx+ny*ny+nz*nz).coerceAtLeast(1e-14f))
        val norm=((nx*scale).toInt() and 255) or (((ny*scale).toInt() and 255) shl 8) or (((nz*scale).toInt() and 255) shl 16)
        val rgba=((tint shr 16) and 255) or (tint and 0xff00) or ((tint and 255) shl 16) or (extra.toInt() shl 24)
        data[i++]=if(nativeLE)norm else Integer.reverseBytes(norm)
        data[i]=if(nativeLE)rgba else Integer.reverseBytes(rgba)
        return vertices++
    }
    // The fourth normal byte used to be padding. It is a rigid joint number,
    // so animated parts still need only 20 bytes per vertex.
    fun joint(firstVertex:Int,index:Int){
        require(index in 0 until JOINT_LIMIT)
        val bits=if(nativeLE)index shl 24 else index
        for(i in firstVertex until vertices){
            val k=i*5+3
            data[k]=data[k] or bits
        }
    }
    fun tri(a:Int,b:Int,c:Int){
        if(wide==null&&(a or b or c)<65536){
            if(size+3>faces.size){faces=faces.copyOf(faces.size*2);space.faces=faces}
            faces[size++]=a.toShort();faces[size++]=b.toShort();faces[size++]=c.toShort()
        }else{
            var indices=wide?:IntArray(faces.size){faces[it].toInt() and 65535}
            if(size+3>indices.size)indices=indices.copyOf(indices.size*2)
            wide=indices
            indices[size++]=a;indices[size++]=b;indices[size++]=c
        }
    }
    fun patch(a:Int,b:Int,c:Int,d:Int){tri(a,b,c);tri(a,c,d)}
    private fun point(v:V,n:V,col:Int)=vertex(v.x,v.y,v.z,n.x,n.y,n.z,col)
    fun triangle(a:V,b:V,c:V,tint:Int,n:V=(b-a).cross(c-a).unit()){
        tri(point(a,n,tint),point(b,n,tint),point(c,n,tint))
    }
    fun plane(a:V,b:V,c:V,d:V,tint:Int,n:V=(b-a).cross(c-a).unit(),low:Int=tint){
        patch(point(a,n,low),point(b,n,low),point(c,n,tint),point(d,n,tint))
    }
    fun floor(x:Float,y:Float,z:Float,w:Float,d:Float,tint:Int){
        plane(V(x-w/2,y,z-d/2),V(x-w/2,y,z+d/2),V(x+w/2,y,z+d/2),V(x+w/2,y,z-d/2),tint,UP)
    }
    /** Dimensions are full widths for a box. Roll tilts a roof around the front-to-back axis. */
    fun box(x:Float,y:Float,z:Float,w:Float,h:Float,d:Float,tint:Int,yaw:Float=0f,roll:Float=0f){
        val co=cos(yaw);val si=sin(yaw);val c=cos(roll);val s=sin(roll)
        val i=V(co*c,s,-si*c);val j=V(-co*s,c,si*s);val k=V(si,0f,co)
        val a=i*(w*.5f);val b=j*(h*.5f);val v=k*(d*.5f)
        val mid=V(x,y,z);val l=mid-a;val r=mid+a
        val p=l-b-v;val q=r-b-v;val t=l+b-v;val u=r+b-v
        val p2=l-b+v;val q2=r-b+v;val t2=l+b+v;val u2=r+b+v
        val low=mixColor(tint,0x472323,.085f)
        plane(p2,q2,u2,t2,tint,k,low);plane(q,p,t,u,tint,k*(-1f),low)
        plane(q2,q,u,u2,tint,i,low);plane(p,p2,t2,t,tint,i*(-1f),low)
        plane(t2,u2,u,t,tint,j);plane(p,q,q2,p2,low,j*(-1f))
    }
    /** Radii. Smooth latitude rings with hand-tinted lower vertices. */
    fun o(x:Float,y:Float,z:Float,w:Float,h:Float,d:Float,col:Int,n:Int=9,bands:Int=(n/2+1).coerceAtLeast(3),
          yaw:Float=0f,roll:Float=0f,low:Int=-1,tilt:Float=0f,mask:Boolean=false,firstBand:Int=0) {
        val start=vertices;val table=trig[n]
        val bottom=if(low==-1)mixColor(col,0x48212b,.18f)else low
        val c=cos(yaw);val s=sin(yaw);val cr=cos(roll);val sr=sin(roll)
        val ct=cos(tilt);val st=sin(tilt)
        val iw=1f/w;val ih=1f/h;val id=1f/d
        // Distant hills stop at the first ring completely under the terrain.
        for(i in firstBand..bands){
            val angle=PI*(i.toFloat()/bands-.5f)
            // All meridians meet at the same pole with the same normal,
            // material and tint. Store it once and use a triangle fan at each
            // end. The intermediate rings keep their original winding.
            val pole=i==0||i==bands
            val sy=sin(angle);val radius=if(pole)0f else cos(angle)
            val color=mixColor(bottom,col,(sy+.96f)*.69f)
            for(j in 0 until (if(pole)1 else n)){
                val sx=table.sn[j]*radius;val sz=table.cs[j]*radius
                val dx=sx*w;val dy=sy*h*ct-sz*d*st;val dz=sz*d*ct+sy*h*st
                val x0=dx*cr-dy*sr;val y0=dx*sr+dy*cr
                val a=sx*iw;val b=sy*ih*ct-sz*id*st;val e=sz*id*ct+sy*ih*st
                val nx=a*cr-b*sr;val ny=a*sr+b*cr
                val coat=if(!mask)color else {
                    val m=if(sz<=0f)0f else ((.97f-sqrt((sx*1.04f).squared()+((sy+.09f)*1.26f).squared()))*3.7f).coerceIn(0f,1f)
                    mixColor(color,mixColor(0x755042,0x392327,(.92f-abs(sx)*.68f-abs(sy)*.42f)),m*m*(3f-2*m))
                }
                vertex(x+x0*c+dz*s,y+y0,z+dz*c-x0*s,nx*c+e*s,ny,e*c-nx*s,coat)
                if(!pole&&i>firstBand){
                    val t=vertices-1;val u=if(j+1==n)t-n+1 else t+1
                    if(i==1)tri(start,u,t)
                    else{tri(t-n,u-n,u);tri(t-n,u,t)}
                }
            }
            if(i==bands&&i>1){
                val tip=vertices-1
                for(j in 0 until n){
                    val t=tip-n+j
                    tri(t,if(j+1==n)tip-n else t+1,tip)
                }
            }
        }
    }
    fun ball(x:Float,y:Float,z:Float,r:Float,c:Int,n:Int=8)=o(x,y,z,r,r,r,c,n)
    fun tube(a:V,b:V,r:Float,s:Float,tint:Int,n:Int=8,cap:Boolean=true,lower:Int=-1){
        val axis=b-a;val len=sqrt(axis.x*axis.x+axis.y*axis.y+axis.z*axis.z)
        if(len<.0001f)return
        val up=axis*(1f/len)
        val right=up.cross(if(abs(up.z)>.88f)UP else V(0f,0f,1f)).unit()
        val forward=right.cross(up)
        val low=if(lower==-1)mixColor(tint,0x4b222b,.1f)else lower
        val arc=trig[n]
        val start=vertices
        for(i in 0 until n){
            val p=right*arc.sn[i]+forward*arc.cs[i]
            val normal=p+up*((r-s)/len)
            point(a+p*r,normal,low);point(b+p*s,normal,tint)
            val k=start+2*i;val next=if(i==n-1)start else k+2
            if(r!=0f)tri(k,next,next+1)
            if(s!=0f)tri(k,next+1,k+1)
        }
        if(!cap)return
        val start2=vertices
        if(r<=0f||s<=0f){
            if(r<=0f&&s<=0f)return
            val lowEnd=r>0f
            val origin=if(lowEnd)a else b
            val normal=if(lowEnd)up*(-1f)else up
            val radius=if(lowEnd)r else s
            for(i in 0 until n){
                val p=right*arc.sn[i]+forward*arc.cs[i]
                val k=point(origin+p*radius,normal,if(lowEnd)low else tint)
                if(i>=2){
                    if(lowEnd)tri(start2,k,k-1)else tri(start2,k-1,k)
                }
            }
            return
        }
        for(i in 0 until n){
            val p=right*arc.sn[i]+forward*arc.cs[i]
            point(a+p*r,up*(-1f),low);point(b+p*s,up,tint)
            if(i>=2){
                val k=start2+2*i
                if(r>0f)tri(start2,k,k-2)
                if(s>0f)tri(start2+1,k-1,k+1)
            }
        }
    }
    fun twig(x:Float,y:Float,z:Float,x2:Float,y2:Float,z2:Float,r:Float,c:Int,n:Int=6,end:Float=r)=tube(V(x,y,z),V(x2,y2,z2),r,end,c,n,false)
    fun cyl(x:Float,y:Float,z:Float,r:Float,h:Float,c:Int,n:Int=12,top:Float=r)=tube(V(x,y,z),V(x,y+h,z),r,top,c,n)
    fun disk(x:Float,y:Float,z:Float,w:Float,d:Float,c:Int,n:Int=16,angle:Float=0f,center:Int=c) {
        // Triangulate flat opaque disks from an existing rim vertex.
        // Deformed surfaces and radial gradients still need the center.
        val flat=c==center&&fx==0f&&n>=3
        val t=if(flat)vertices else vertex(x,y,z,0f,1f,0f,center)
        val arc=trig[n];val co=cos(angle);val si=sin(angle)
        for(i in 0 until n){
            val px=w*arc.sn[i];val pz=d*arc.cs[i]
            val k=vertex(x+px*co+pz*si,y,z+pz*co-px*si,0f,1f,0f,c)
            if(flat){if(i>=2)tri(t,k-1,k)}else tri(t,k,if(i+1==n)t+1 else k+1)
        }
    }
    fun ring(x:Float,y:Float,z:Float,r:Float,w:Float,c:Int,n:Int=24,scale:Float=1f){
        val start=vertices;val arc=trig[n]
        for(i in 0 until n){
            val a=arc.sn[i];val b=arc.cs[i]*scale
            vertex(x+r*a,y,z+r*b,0f,1f,0f,c);vertex(x+(r-w)*a,y,z+(r-w)*b,0f,1f,0f,c)
            val k=start+i*2;val next=if(i==n-1)start else k+2
            patch(k,next,next+1,k+1)
        }
    }
    fun ribbon(points:List<V>,width:Float,tint:Int,slim:Float=.96f){
        val start=vertices
        points.forEachIndexed{i,p->
            val tangent=(points[minOf(points.lastIndex,i+1)]-points[maxOf(0,i-1)]).unit()
            val side=tangent.cross(UP)*width
            point(p+side,UP,mixColor(tint,0x795331,.13f))
            point(p,UP,tint)
            point(p-side*slim,UP,mixColor(tint,0x795331,.12f))
            if(i>0){val k=start+3*i;patch(k-3,k,k+1,k-2);patch(k-2,k+1,k+2,k-1)}
        }
    }
    // Owned snapshots may be handed off once to the GL thread. Small dynamic meshes
    // upload directly from their scratch buffer and never take the extra copy.
    fun freeze():PackedGeometry{
        val indices=wide?.copyOf(size)
        return PackedGeometry(data.copyOf(vertices*5),if(indices==null)faces.copyOf(size)else shortArrayOf(),
            indices,sections.toTypedArray())
    }
    fun upload():Mesh=uploadGeometry(data,vertices,faces,wide,size,sections.toTypedArray())
}
internal interface GeometryBatch{
    val size:Int
    val bytes:Int
    fun partition(primaryCount:Int):LandscapeBlocks
    fun upload(primaryCount:Int=size):Mesh
}
internal class PackedGeometry(val data:IntArray,val faces:ShortArray,val wide:IntArray?,
                              val sections:Array<Foreground>):GeometryBatch{
    val vertices get()=data.size/5
    override val size get()=wide?.size?:faces.size
    override val bytes get()=data.size*4+faces.size*2+(wide?.size?:0)*4
    override fun partition(primaryCount:Int)=LandscapeBlocks(data,faces,wide,primaryCount)
    override fun upload(primaryCount:Int):Mesh=uploadGeometry(data,vertices,faces,wide,size,sections,primaryCount)
}
/** Reserve only names, never backing storage. Drivers may have to flush a
 * pending frame to return each glGen* result. Amortize these round trips over
 * the whole town and reset the pool on every GL context change. */
private class MeshNames{
    private val vaos=IntArray(96)
    private val buffers=IntArray(vaos.size*2)
    private var pos=vaos.size
    fun next():IntArray{
        if(pos==vaos.size){
            G.glGenVertexArrays(vaos.size,vaos,0)
            G.glGenBuffers(buffers.size,buffers,0)
            pos=0
        }
        val i=pos++
        return intArrayOf(vaos[i],buffers[i*2],buffers[i*2+1])
    }
}
private val currentMeshNames=ThreadLocal<MeshNames>()
internal fun beginMeshes(){currentMeshNames.set(MeshNames())}
internal fun nextMeshIds()=checkNotNull(currentMeshNames.get()).next()
private fun uploadGeometry(data:IntArray,vertices:Int,faces:ShortArray,wide:IntArray?,size:Int,
                           sections:Array<Foreground>,primaryCount:Int=size):Mesh{
    val vBytes=vertices*20
    val iBytes=size*if(wide==null)2 else 4
    val buf=staging(maxOf(vBytes,iBytes,4))
    return uploadBatch(vBytes,iBytes,wide==null,primaryCount,sections,{
        buf.asIntBuffer().put(data,0,vertices*5)
        buf
    },{
        if(wide==null)buf.asShortBuffer().put(faces,0,size)
        else buf.asIntBuffer().put(wide,0,size)
        buf
    })
}
// Both paths use exactly the same attribute and element formats. Mapped
// batches pass their two read-only slices straight to the driver.
internal inline fun uploadBatch(vBytes:Int,iBytes:Int,short:Boolean,primaryCount:Int,sections:Array<Foreground>,
                                vertices:()->ByteBuffer,indices:()->ByteBuffer):Mesh{
        val ids=nextMeshIds()
        G.glBindVertexArray(ids[0]);G.glBindBuffer(G.GL_ARRAY_BUFFER,ids[1])
        G.glBufferData(G.GL_ARRAY_BUFFER,vBytes,vertices(),G.GL_STATIC_DRAW)
        G.glBindBuffer(G.GL_ELEMENT_ARRAY_BUFFER,ids[2])
        G.glBufferData(G.GL_ELEMENT_ARRAY_BUFFER,iBytes,indices(),G.GL_STATIC_DRAW)
        for(i in 0..2)G.glEnableVertexAttribArray(i)
        G.glVertexAttribPointer(0,3,G.GL_FLOAT,false,20,0)
        G.glVertexAttribPointer(1,4,G.GL_BYTE,true,20,12)
        G.glVertexAttribPointer(2,4,G.GL_UNSIGNED_BYTE,false,20,16)
        G.glBindVertexArray(0)
        return Mesh(ids,primaryCount,if(short)G.GL_UNSIGNED_SHORT else G.GL_UNSIGNED_INT,vBytes+iBytes,sections)
}
internal class Foreground(val first:Int,val end:Int,val x:Float,val z:Float,val rx:Float,val rz:Float,val h:Float,val canopy:Boolean=false){
    var opacity=-1f
    fun obscures(px:Float,pz:Float,sx:Float,sz:Float,reach:Float,rise:Float):Boolean{
        val dx=x-px;val dz=z-pz
        val along=dx*sx+dz*sz;val across=abs(dx*sz-dz*sx)
        // A tall crown can screen the player's head even when its trunk is
        // slightly behind them. Test the raised sightline separately.
        if(canopy){
            val r=max(rx,rz)
            val near=if(opacity<.5f).96f else .85f
            if(rise>.68f&&along>=-r*near&&along<=r+.51f&&across<r+.40f)return true
        }
        // Thin walls form a cutaway when the camera is outside the room.
        // Check the actual plane instead of fading a wall parallel to the ray.
        if(rx>=3f&&rz<.61f||rz>=3f&&rx<.61f){
            val side=rz>rx
            val dir=if(side)sx else sz
            if(abs(dir)<.001f)return false
            val t=(if(side)dx else dz)/dir
            val sideDist=if(side)abs(dz-t*sz) else abs(dx-t*sx)
            return t>.15f&&t<reach+.48f&&sideDist<max(rx,rz)+.54f&&h>.42f+rise*max(0f,t-.63f)
        }
        val width=rx*abs(sz)+rz*abs(sx)
        val depth=rx*abs(sx)+rz*abs(sz)
        val overlap=along>.36f&&across<width+(if(opacity<.5f).91f else .71f)
        return overlap&&along-depth<reach+.6f&&h>.58f+rise*max(0f,along-depth-.42f)
    }
    fun update(hide:Boolean,dt:Float){
        val goal=if(hide)0f else 1f
        opacity=if(opacity<0)goal else if(hide)max(0f,opacity-dt*9.7f)else min(1f,opacity+dt*6.37f)
    }
}
internal class Mesh(val ids:IntArray,val count:Int,private val indexType:Int,val bytes:Int,private val covers:Array<Foreground>){
    private val stride=if(indexType==G.GL_UNSIGNED_SHORT)2 else 4
    var blocks:LandscapeBlocks?=null
    fun resetFade(){for(part in covers)part.opacity=-1f}
    private fun render(first:Int,until:Int){
        val regions=blocks
        if(regions==null)G.glDrawElements(G.GL_TRIANGLES,until-first,indexType,first*stride)
        else regions.visible(first,until){at,n->G.glDrawElements(G.GL_TRIANGLES,n,indexType,at*stride)}
    }
    fun view(mask:Int,px:Float,pz:Float,ex:Float,ey:Float,ez:Float,dt:Float,bx:Float,bz:Float){
        G.glBindVertexArray(ids[0])
        val dx=ex-px;val dz=ez-pz
        val len=hypot(dx,dz).coerceAtLeast(.01f)
        val slope=(ey-.79f)/len
        val two=bx.isFinite()
        val dx2=ex-bx;val dz2=ez-bz
        val second=if(two)hypot(dx2,dz2).coerceAtLeast(.01f)else 1f
        val slope2=(ey-.75f)/second
        var first=0
        for(part in covers){
            val hide=part.obscures(px,pz,dx/len,dz/len,len,slope)||
                (two&&part.obscures(bx,bz,dx2/second,dz2/second,second,slope2))
            part.update(hide,dt)
            if(part.opacity>=1f)continue
            if(first<part.first)render(first,part.first)
            if(part.opacity>.01f){
                G.glUniform1f(mask,-part.opacity)
                render(part.first,part.end)
                G.glUniform1f(mask,1f)
            }
            first=part.end
        }
        if(first<count)render(first,count)
    }
    fun draw(){
        G.glBindVertexArray(ids[0])
        G.glDrawElements(G.GL_TRIANGLES,count,indexType,0)
    }
    fun drawPart(first:Int,n:Int,bind:Boolean){
        if(bind)G.glBindVertexArray(ids[0])
        G.glDrawElements(G.GL_TRIANGLES,n,indexType,first*stride)
    }
    fun dispose(){G.glDeleteVertexArrays(1,ids,0);G.glDeleteBuffers(2,ids,1)}
}


/** A character's parts share one VAO, vertex buffer and index buffer. Each
 * joint still gets its own transform. Construction is pure CPU work. */
internal const val JOINT_LIMIT=32
internal class RigParts(source:Geo?,private val character:Boolean=false,
                        private var model:ModelFile?=null,private val record:((RigPiece)->Unit)?=null){
    constructor(points:Int):this(Geo(points),true)
    constructor(saved:ModelFile,character:Boolean):this(null,character,saved)
    private var cursor=0
    private var draft:Geo?=source
    private var geometry:Mesh?=null
    var slots=0;private set
    fun part(copies:Int=1,build:Geo.()->Unit):RigPiece{
        model?.let{saved->
            val piece=saved.piece(this,cursor++,slots,copies)
            if(character)slots+=copies
            return piece
        }
        val source=checkNotNull(draft)
        val first=source.size
        val index=slots
        var count=0
        repeat(copies){
            val start=source.vertices
            val startIndex=source.size
            source.fx=0f;source.offset()
            source.build()
            if(character)source.joint(start,slots++)
            if(it==0)count=source.size-startIndex else check(count==source.size-startIndex)
        }
        val piece=RigPiece(this,first,count,index,copies)
        record?.invoke(piece)
        return piece
    }
    fun render()=checkNotNull(geometry).draw()
    fun upload(){
        model?.let{
            check(cursor==it.pieces)
            geometry=it.upload()
            model=null
            return
        }
        val source=draft?:return
        geometry=source.upload()
        draft=null
    }
    /** Appended animated ranges belong to the terrain's allocation. */
    fun detach(){model?.let{check(cursor==it.pieces)};model=null;draft=null}
    fun attach(shared:Mesh){check(draft==null&&geometry==null);geometry=shared}
    fun draw(first:Int,count:Int,bind:Boolean)=checkNotNull(geometry).drawPart(first,count,bind)
    fun dispose(){geometry?.dispose();geometry=null}
}
internal class RigPiece(val rig:RigParts,val first:Int,val count:Int,val slot:Int,val copies:Int)

