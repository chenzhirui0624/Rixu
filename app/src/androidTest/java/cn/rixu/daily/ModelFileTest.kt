package cn.rixu.daily

import android.os.Debug
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class ModelFileTest{
    @Test fun packagedGeometryAndNavigationOnAndroid(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val assets=inst.targetContext.assets
        for(light in listOf(false,true)){
            val fur=FurSurface.load(assets,light)
            assertTrue(fur.data.isDirect&&fur.elements.isDirect)
            val index=fur.elements.asShortBuffer()
            for(group in fur.limits.indices){
                val first=if(group==0)0 else fur.limits[group-1]
                val start=if(group==0)0 else fur.ends[group-1]
                val end=fur.ends[group]
                for(i in first until fur.limits[group]){
                    val v=index.get(i).toInt() and 65535
                    assertTrue(v in start until end)
                }
            }
            Log.i("RixuQA","cat lite=$light shell=${fur.shellIndices/3} standard=${fur.limits[1]/3} slots=${fur.limits.size}")
        }
        val maps=ModelFiles(assets)
        val space=GeometrySpace(48000)
        var bytes=0;var vertices=0;var difference=0f
        var changed=0;var normalChanges=0
        fun cpu()=Debug.threadCpuTimeNanos()
        fun timer()=System.nanoTime()
        val areas=places.indices
        for(key in 0 until ModelFile.FIRST_LOCAL+locals.size){
            val scene=key in areas
            val now=timer();val c0=cpu()
            val file=requireNotNull(maps.get(key)){"Missing packaged model $key"}
            assertSame(file,maps.get(key))
            val prepare=when{
                key==ModelFile.CAT->CatModel(RigParts(file,true))
                key>=ModelFile.FIRST_LOCAL->NeighborArt(key-ModelFile.FIRST_LOCAL,RigParts(file,true))
                else->Landscape(file,file.primary,if(key>=6)Weather(key,RigParts(file,false))else null)
            }
            val readCpu=cpu()-c0;val elapsed=timer()-now
            val generated=timer();val c1=cpu()
            val source=if(scene)GardenArt(key,space).apply{buildScene()}else Geo(if(key==ModelFile.CAT)9200 else 3600)
            val fixed=source.size
            val parts=RigParts(source,!scene)
            when{
                key==ModelFile.CAT->CatModel(parts)
                key>=ModelFile.FIRST_LOCAL->NeighborArt(key-ModelFile.FIRST_LOCAL,parts)
                key>=6->Weather(key,parts)
            }
            val data=source.freeze()
            val blocks=if(scene)data.partition(fixed)else null
            val buildCpu=cpu()-c1;val buildTime=timer()-generated
            assertEquals(data.bytes,file.bytes)
            assertEquals(data.size,file.size)
            if(scene){
                assertTrue(prepare is Landscape)
                assertEquals(fixed,file.primary)
                assertArrayEquals(checkNotNull(blocks).bounds,file.bounds,.0001f)
                assertArrayEquals("Movement links $key",TrailFinder.prepare(key),file.links)
            }
            val original=file.attributes.asIntBuffer()
            var local=0f
            for(i in data.data.indices){
                val a=data.data[i];val b=original.get(i)
                if(a==b)continue
                when(i%5){
                    3->{
                        for(j in 0..2)assertTrue(abs((a shr (j*8)).toByte()-(b shr (j*8)).toByte())<=1)
                        normalChanges++
                    }
                    4->assertEquals("Material $key/$i",a,b)
                    else->{local=maxOf(local,abs(Float.fromBits(a)-Float.fromBits(b)));changed++}
                }
            }
            assertTrue("Position difference $key: $local",local<=.00002f)
            difference=maxOf(difference,local)
            val faces=ShortArray(data.faces.size)
            file.elements.asShortBuffer().get(faces)
            assertArrayEquals(data.faces,faces)
            vertices+=data.vertices;bytes+=file.bytes
            Log.i("RixuQA","model key=$key bytes=${file.bytes} readUs=${elapsed/1000} buildUs=${buildTime/1000} readCpuUs=${readCpu/1000} buildCpuUs=${buildCpu/1000}")
        }
        Log.i("RixuQA","verifiedModels count=${ModelFile.FIRST_LOCAL+locals.size} bytes=$bytes vertices=$vertices positionDiff=$difference changed=$changed normals=$normalChanges")
    }
}
