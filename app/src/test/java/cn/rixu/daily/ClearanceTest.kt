package cn.rixu.daily

import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

/** Check the actual packed scene meshes, independently of collisions used to
 * plan routes. Includes grown crops, festival props, all built-in furniture. */
class ClearanceTest{
    private fun Geo.packed(key:String):IntArray{
        fun field(name:String)=Geo::class.java.getDeclaredField(name).apply{isAccessible=true}.get(this)
        if(key=="faces"){
            val wide=field("wide") as? IntArray
            if(wide!=null)return wide
            val shorts=field("faces") as ShortArray
            return IntArray(size){shorts[it].toInt() and 65535}
        }
        return field(key) as IntArray
    }
    @Test fun worldGeometry(){
        val t=now()-1_000_000L
        val loaded=Pet().copy(unlocked=furnishings.keys+outfits+decorItems,active=furnishings.keys,plots=seeds.map{Crop(it.name,t,t)},
            town=Town(story=30,home=3,landmark=1,stamps=places.indices.toSet(),decor=listOf("晶簇盆景","风帆模型","花田风车")))
        var checks=0
        val verdict=mutableListOf<String>()
        for(i in places.indices){
            val hits=mutableMapOf<String,Int>()
            val top=mutableMapOf<String,String>()
            val raw=HashSet<Long>()
            val batches=mutableListOf<Geo>(GardenArt(i).apply{buildScene()})
            val visitor=loaded.visit(i)
            batches+=Geo().apply{extras(visitor,i)}
            if(i==0)for(k in decorItems.indices){
                val layout=List(3){decorItems[(k+it)%decorItems.size]}
                val variety=visitor.copy(town=visitor.town.copy(decor=layout))
                batches+=Geo().apply{extras(variety,i)}
            }
            if(i==3)for(k in seeds.indices){
                val variety=visitor.copy(plots=List(6){Crop(seeds[(k+it)%seeds.size].name,t,t)})
                batches+=Geo().apply{extras(variety,i)}
            }
            for((shell,mesh) in batches.withIndex()){
                val vertices=mesh.packed("data")
                val index=mesh.packed("faces")
                fun pos(k:Int)=V(Float.fromBits(vertices[k]),Float.fromBits(vertices[k+1]),Float.fromBits(vertices[k+2]))
                for(f in 0 until mesh.size step 3){
                    val packed=vertices[index[f]*5+4]
                    val kind=if(java.nio.ByteOrder.nativeOrder()==java.nio.ByteOrder.LITTLE_ENDIAN)packed ushr 24 else packed and 255
                    val a=pos(index[f]*5);val b=pos(index[f+1]*5);val c=pos(index[f+2]*5)
                    if(maxOf(a.y,b.y,c.y)<.201f||minOf(a.y,b.y,c.y)>2.26f)continue
                    if(minOf(a.x,b.x,c.x)>8.76f||maxOf(a.x,b.x,c.x)< -8.76f)continue
                    if(minOf(a.z,b.z,c.z)>8.76f||maxOf(a.z,b.z,c.z)< -8.76f)continue
                    val v=b-a;val w=c-a
                    val step=ceil(maxOf(abs(v.x),abs(v.z),abs(v.y),abs(w.x),abs(w.z),abs(w.y))/.078f).toInt().coerceIn(1,226)
                    for(m in 0..step)for(j in 0..step-m){
                        val x=a.x+(m*v.x+j*w.x)/step;val y=a.y+(m*v.y+j*w.y)/step;val z=a.z+(m*v.z+j*w.z)/step
                        if(y !in .201f..2.26f)continue
                        // Soft ground cover and low floating motes yield to the paws.
                        if(y<.445f&&(kind==7||kind==8))continue
                        val bin=(((x+20)*20).roundToLong() shl 26) or (((z+20)*20).roundToLong() shl 10) or (y*15).roundToLong()
                        if(!raw.add(bin))continue
                        // Include the ears and hat at the apex of a jump.
                        val r=when { y<.445f->.64f; y>1.76f->.557f; else->.715f }
                        var margin=-1
                        checks++
                        if(walkable(i,x,z))margin=0
                        else for(k in 0..15){
                            if(walkable(i,x+r*sin(k*TAU/16),z+r*cos(k*TAU/16))){margin=1;break}
                        }
                        if(margin<0)continue
                        val cell="$shell/$margin/${(x).roundToInt()},${(z).roundToInt()}"
                        hits[cell]=1+(hits[cell]?:0)
                        if(cell !in top)top[cell]="${(x*100).roundToInt()},${(y*100).roundToInt()},${(z*100).roundToInt()} #${Integer.toHexString(Integer.reverseBytes(vertices[index[f]*5+4]) ushr 8)} f=$f"
                    }
                }
            }
            val summary=hits.entries.sortedByDescending{it.value}.joinToString(" "){"${it.key}:${it.value}"}
            println("Mesh $i ${raw.size} samples ${hits.values.sum()} hits / $summary")
            hits.entries.sortedByDescending{it.value}.forEach{println("mark $i ${it.key} ${it.value} ${top[it.key]}")}
            if(hits.isNotEmpty())verdict+="$i $summary"
        }
        println("Samples = $checks")
        assertTrue(checks>700_000)
        assertTrue("obstructions ${verdict.size}",verdict.isEmpty())
    }
}
