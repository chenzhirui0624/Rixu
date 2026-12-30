package cn.rixu.daily

import kotlin.math.*

/** Collision geometry is shared with the joystick, minimap and follower. Each map only builds
 * 5,329 bytes of links once. Diagonals across the corner of a wall are never neighbours. */
internal object TrailFinder {
    private const val N=73
    private const val S=4
    private const val C=N/2
    private const val TOTAL=N*N
    private val dirs=intArrayOf(-N,1,N,-1,N+1,N-1,-N-1,-N+1)
    private fun coord(k:Int)=(k-C)/S.toFloat()
    private fun num(x:Float)=((x.coerceIn(-9f,9f)*S).roundToInt()+C).coerceIn(0,N-1)
    private fun x(k:Int)=coord(k%N)
    private fun z(k:Int)=coord(k/N)
    // A shortcut tangent to a stall corner can be valid as one line yet land
    // a few ulps inside it when the traveller advances in short steps. Reserve
    // a small planning-only margin. Sweeps always check the original obstacles.
    private const val ROUTE_PAD=.006f
    private val reserved by lazy { obstacles.map{map->
        map.map{it.copy(halfX=it.halfX+ROUTE_PAD,halfZ=it.halfZ+ROUTE_PAD)}
    }}
    const val GRID_BYTES=TOTAL
    private val grids=java.util.concurrent.atomic.AtomicReferenceArray<ByteArray>(places.size)
    fun prepare(area:Int,fromModel:ByteArray?=null):ByteArray{
        grids.get(area)?.let{return it}
        val grid=fromModel?:build(area)
        require(grid.size==TOTAL)
        if(grids.compareAndSet(area,null,grid))return grid
        return checkNotNull(grids.get(area))
    }
    private fun build(area:Int):ByteArray{
        val expanded=reserved[area]
        val free=BooleanArray(TOTAL){k->walkable(area,x(k),z(k))&&expanded.none{it.blocks(x(k),z(k))}}
        return ByteArray(TOTAL){k->
            if(!free[k])return@ByteArray 0
            var bits=0
            for(d in dirs.indices){
                val j=k+dirs[d]
                if(!free[j])continue
                if(d>=4&&(!free[k/N*N+j%N]||!free[j/N*N+k%N]))continue
                if(!lineOpen(area,x(k),z(k),x(j),z(j),true))continue
                bits=bits or (1 shl d)
            }
            bits.toByte()
        }
    }
    /** A saved pose may lie inside a new obstacle or on an isolated piece of land
     * after a map change. Keep valid float positions exact. If necessary approach
     * the old point from the entrance, or go back to the entrance itself. */
    fun landing(area:Int,px:Float,pz:Float):V{
        val place=places[area]
        val start=V(place.spawnX,0f,place.spawnZ)
        prepare(area)
        if(!px.isFinite()||!pz.isFinite()||abs(px)>10f||abs(pz)>10f)return start
        if(px==start.x&&pz==start.z)return start
        if(walkable(area,px,pz)){
            val last=find(area,px,pz,start.x,start.z).lastOrNull()
            if(last!=null&&hypot(last.x-start.x,last.z-start.z)<.05f)return V(px,0f,pz)
        }
        val nearby=find(area,start.x,start.z,px,pz).lastOrNull()?:return start
        return if(hypot(nearby.x-px,nearby.z-pz)<=1.85f)nearby else start
    }
    fun clear(area:Int,sx:Float,sz:Float,tx:Float,tz:Float):Boolean{
        return walkable(area,tx,tz)&&lineOpen(area,sx,sz,tx,tz)
    }
    private fun routeClear(area:Int,sx:Float,sz:Float,tx:Float,tz:Float)=
        walkable(area,tx,tz)&&lineOpen(area,sx,sz,tx,tz,true)
    private fun lineOpen(area:Int,sx:Float,sz:Float,tx:Float,tz:Float,planning:Boolean=false):Boolean{
        if(area==2||area==7){
            val bank=if(area==2)2.28f else 1.16f
            val edge=if(area==2).54f else .66f
            if(min(sz,tz)<bank&&max(sz,tz)>=bank&&abs(mix(sx,tx,(bank-sz)/(tz-sz)))>edge)return false
        }
        val solids=obstacles[area]
        val padded=if(planning)reserved[area]else solids
        for(i in solids.indices){
            val wall=padded[i]
            if(!wall.crosses(sx,sz,tx,tz))continue
            // A saved position or a point selected by hand may be inside the
            // margin. Permit a legal connector there, never inside the wall.
            if(planning&&(wall.blocks(sx,sz)||wall.blocks(tx,tz))&&!solids[i].crosses(sx,sz,tx,tz))continue
            return false
        }
        return true
    }
    private class Work {
        val queue=IntArray(TOTAL)
        val parent=IntArray(TOTAL)
    }
    private val storage=ThreadLocal<Work>()
    fun find(area:Int,sx:Float,sz:Float,tx:Float,tz:Float):List<V>{
        if(area !in places.indices||!tx.isFinite()||!tz.isFinite()||!walkable(area,sx,sz))return emptyList()
        val gx=tx.coerceIn(-10f,10f);val gz=tz.coerceIn(-10f,10f)
        if(routeClear(area,sx,sz,gx,gz))return listOf(V(gx,0f,gz))
        val links=prepare(area)
        val openTarget=walkable(area,gx,gz)
        val work=storage.get()?:Work().also{storage.set(it)}
        val q=work.queue;val prev=work.parent;prev.fill(-1)
        var head=0;var tail=0
        var best=Float.MAX_VALUE;var pick=-1
        val a=num(sx);val b=num(sz)
        for(j in max(1,b-2)..min(N-2,b+2))for(i in max(1,a-2)..min(N-2,a+2)){
            val k=j*N+i
            if(links[k].toInt()!=0&&routeClear(area,sx,sz,x(k),z(k))){
                q[tail++]=k;prev[k]=k
            }
        }
        while(head<tail){
            val k=q[head++]
            val d=(x(k)-gx).squared()+(z(k)-gz).squared()
            // Enter a tight gap from a legal float segment just as we do
            // when leaving it. Two blocked orthogonal neighbours can make a
            // clear diagonal unreachable through grid links alone.
            if(openTarget&&d<=.78125f&&lineOpen(area,x(k),z(k),gx,gz,true)){
                pick=k;best=0f;break
            }
            if(d<best){pick=k;best=d}
            if(!openTarget&&d<.016f)break
            val bits=links[k].toInt()
            for(i in dirs.indices){
                if(bits and (1 shl i)==0)continue
                val next=k+dirs[i]
                if(prev[next]<0){prev[next]=k;q[tail++]=next}
            }
        }
        if(pick<0)return emptyList()
        // Reverse into the same scratch array, then string-pull from the actual float start.
        var k=pick;var size=0
        while(true){q[size++]=k;if(prev[k]==k)break;k=prev[k]}
        var px=sx;var pz=sz
        val path=ArrayList<V>(8)
        while(size>0){
            var end=size-1
            while(end>0&&routeClear(area,px,pz,x(q[end-1]),z(q[end-1])))end--
            val at=q[end]
            if(!routeClear(area,px,pz,x(at),z(at)))break
            px=x(at);pz=z(at);path.add(V(px,0f,pz));size=end
        }
        if(best<.15f&&routeClear(area,px,pz,gx,gz))path.add(V(gx,0f,gz))
        return path
    }
}


/** Swept test. Testing just the endpoints lets a moving body cut through corners. */
internal fun Solid.crosses(sx:Float,sz:Float,tx:Float,tz:Float):Boolean{
    val ax=sx-x;val az=sz-z
    val bx=tx-x;val bz=tz-z
    if(min(ax,bx)>=halfX||max(ax,bx)<=-halfX||min(az,bz)>=halfZ||max(az,bz)<=-halfZ)return false
    if(round){
        val xx=ax/halfX;val zz=az/halfZ
        val dx=(tx-sx)/halfX;val dz=(tz-sz)/halfZ
        val len=dx*dx+dz*dz
        val u=if(len<1e-12f)0f else (-(xx*dx+zz*dz)/len).coerceIn(0f,1f)
        return (xx+dx*u).squared()+(zz+dz*u).squared()<1f
    }
    if(ax==bx||az==bz)return true
    val a=(-halfX-ax)/(bx-ax);val b=(halfX-ax)/(bx-ax)
    val c=(-halfZ-az)/(bz-az);val d=(halfZ-az)/(bz-az)
    return max(min(a,b),min(c,d))<min(max(a,b),max(c,d))
}

