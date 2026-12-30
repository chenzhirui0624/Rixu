package cn.rixu.daily

import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** All static triangles are first. Animated ranges share the same allocation
 * but are excluded from the static world and its baked shadow map. */
internal class Landscape(val mesh:GeometryBatch,val size:Int,val weather:Weather?){
    val bytes get()=mesh.bytes
    private val blocks=mesh.partition(size)
    fun upload()=mesh.upload(size).also{it.blocks=blocks;weather?.attach(it)}
}

/**
 * One producer, one hand-off. No Activity, GL object or player state is retained by the worker.
 * Only indices and vertex bytes cross the boundary. OpenGL work stays on the context thread.
 * A missed prediction never blocks the UI or the renderer. They can keep showing the old area.
 */
internal class Landscapes(private val models:ModelFiles?=null) {
    companion object {
        private const val MIB=1024*1024
        private val scratch=ThreadLocal<GeometrySpace>()
        private fun generate(area:Int):Landscape{
            TrailFinder.prepare(area)
            val buffers=scratch.get()?:GeometrySpace(48000).also{scratch.set(it)}
            val source=GardenArt(area,buffers).apply{buildScene()}
            val fixed=source.size
            val weather=if(area>=6)Weather(area,source)else null
            return Landscape(source.freeze(),fixed,weather)
        }
    }
    private fun build(area:Int):Landscape{
        val file=models?.get(area)?:return generate(area)
        return try{
            val weather=if(area>=6)Weather(area,RigParts(file,false))else null
            TrailFinder.prepare(area,file.links)
            Landscape(file,file.primary,weather)
        }catch(e:RuntimeException){
            android.util.Log.w("RixuView","Rebuilding area $area",e)
            generate(area)
        }
    }

    fun cat():CatModel{
        val file=models?.get(ModelFile.CAT)?:return CatModel()
        return try{CatModel(RigParts(file,true))}catch(e:RuntimeException){
            android.util.Log.w("RixuView","Rebuilding cat",e)
            CatModel()
        }
    }

    fun residentArt(id:Int):NeighborArt{
        val file=models?.get(ModelFile.FIRST_LOCAL+id)?:return NeighborArt(id)
        return try{NeighborArt(id,RigParts(file,true))}catch(e:RuntimeException){
            android.util.Log.w("RixuView","Rebuilding resident $id",e)
            NeighborArt(id)
        }
    }
    private val prepared=LinkedHashMap<Int,Landscape>()
    private var cpuBytes=0
    private var capacity=3*MIB
    private var installed=0
    private var compact=false
    private val wardrobes=arrayOfNulls<NeighborArt>(locals.size)
    private var dressed=0
    private var wanted=-1
    private var hint=-1
    private var task:ScheduledFuture<*>?=null
    private var worker:ScheduledThreadPoolExecutor?=null
    private var running=-1
    private var error:Throwable?=null
    private val estimated=IntArray(places.size)
    private val planned=ArrayDeque<Int>()
    private var disposed=false
    private var generation=0
    private var urgentTask=false

    @Synchronized fun start(area:Int,compact:Boolean){
        if(disposed||worker!=null)return
        this.compact=compact
        capacity=if(compact)MIB+MIB/2 else 3*MIB
        worker=ScheduledThreadPoolExecutor(1){job->
            Thread(job,"Rixu-Landscape").apply{isDaemon=true;priority=Thread.NORM_PRIORITY-1}
        }.apply{
            setKeepAliveTime(2500,TimeUnit.MILLISECONDS)
            allowCoreThreadTimeOut(true)
            removeOnCancelPolicy=true
            setExecuteExistingDelayedTasksAfterShutdownPolicy(false)
        }
        demand(area)
    }

    @Synchronized fun stop(permanent:Boolean=false){
        if(permanent)disposed=true
        generation++
        worker?.shutdownNow()
        worker=null;task=null;running=-1
        planned.clear();prepared.clear();cpuBytes=0
        error=null;installed=0;wanted=-1;hint=-1
        wardrobes.fill(null);dressed=0
    }

    @Synchronized fun contextCreated(area:Int){
        installed=0;dressed=0
        demand(area)
    }

    private fun resident(i:Int)=i>=0&&(installed and (1 shl i))!=0
    private fun missing(i:Int)=i in places.indices&&!resident(i)&&!prepared.containsKey(i)
    private fun demand(area:Int){
        wanted=if(missing(area))area else -1
        if(wanted>=0)schedule()
    }

    /** The map and portals can change their prediction without growing a FIFO. */
    @Synchronized fun predict(area:Int){
        if(worker==null||area !in places.indices)return
        hint=if(missing(area))area else -1
        if(hint>=0)schedule()
    }

    @Synchronized fun take(area:Int):Landscape?{
        error?.let{throw IllegalStateException("Terrain preparation failed",it)}
        val ready=prepared.remove(area)
        if(ready==null){
            demand(area)
            return null
        }
        cpuBytes-=ready.bytes
        // Reserve this area while the renderer installs it. It must not be rebuilt
        // between removal from the CPU cache and a successful GPU upload.
        installed=installed or (1 shl area)
        wanted=-1
        if(hint==area)hint=-1
        return ready
    }

    @Synchronized fun takeResident(id:Int):NeighborArt?{
        dressed=dressed or (1 shl id)
        val resident=wardrobes[id]
        wardrobes[id]=null
        return resident
    }

    @Synchronized fun installed(area:Int)=resident(area)
    // A preview may replace a cache entry but never becomes the displayed
    // scene. Preserve any newer request and all pending navigation data.
    @Synchronized fun changes(mask:Int,warm:Boolean,meshBytes:Int){
        if(worker==null)return
        installed=mask
        // Share the terrain budget between GL and CPU. The 12 maps take
        // just under 8 MiB altogether, so a steady tour never has to rebuild them all.
        if(meshBytes>0&&!compact){
            capacity=if(warm)(10*MIB-meshBytes).coerceIn(2*MIB,9*MIB)else MIB+MIB/2
            while(cpuBytes>capacity&&prepared.isNotEmpty())cpuBytes-=prepared.remove(prepared.keys.first())!!.bytes
        }
    }

    @Synchronized fun displayed(area:Int,mask:Int,warm:Boolean,meshBytes:Int=0){
        if(worker==null)return
        wanted=-1;hint=-1
        changes(mask,warm,meshBytes)
        planned.clear()
        if(warm){
            for(s in sites[area])if(missing(s.target)&&s.target !in planned)planned.addLast(s.target)
            // A short, finite itinerary. Never evict a prediction to speculate.
            if(capacity>=3*MIB)for(i in places.indices)if(missing(i)&&i !in planned)planned.addLast(i)
        }
        schedule()
    }

    private fun schedule(){
        val service=worker?:return
        if(running>=0||error!=null)return
        val urgent=missing(wanted)||missing(hint)
        if(task!=null){
            if(!urgent||urgentTask)return
            task?.cancel(false);task=null;generation++
        }
        if(!urgent&&(planned.isEmpty()||cpuBytes>capacity-300*1024))return
        val stamp=generation
        urgentTask=urgent
        task=service.schedule({produce(stamp)},if(urgent)0L else 108L,TimeUnit.MILLISECONDS)
    }
    private fun select():Int{
        if(missing(wanted))return wanted
        if(missing(hint))return hint
        while(planned.isNotEmpty()){
            val i=planned.removeFirst()
            if(missing(i)&&cpuBytes+estimated[i]<=capacity)return i
        }
        return -1
    }

    private fun produce(stamp:Int){
        val area=synchronized(this){
            if(stamp!=generation)return
            task=null
            running=select()
            if(running<0)return
            running
        }
        try{
            val mesh=build(area)
            val id=area-6
            val stitch=synchronized(this){
                stamp==generation&&!compact&&id in wardrobes.indices&&wardrobes[id]==null&&dressed and (1 shl id)==0
            }
            val kit=if(stitch)residentArt(id)else null
            if(compact&&id in wardrobes.indices)models?.get(ModelFile.FIRST_LOCAL+id)
            synchronized(this){
                if(stamp!=generation)return
                running=-1
                if(kit!=null&&dressed and (1 shl id)==0)wardrobes[id]=kit
                estimated[area]=mesh.bytes
                if(missing(area)){
                    if(area==wanted||area==hint){
                        while(prepared.isNotEmpty()&&cpuBytes+mesh.bytes>capacity){
                            val drop=prepared.keys.firstOrNull{it!=wanted&&it!=hint}?:prepared.keys.first()
                            cpuBytes-=prepared.remove(drop)!!.bytes
                        }
                    }
                    if(cpuBytes+mesh.bytes<=capacity||area==wanted||area==hint){
                        prepared[area]=mesh
                        cpuBytes+=mesh.bytes
                    }
                }
                if(hint==area)hint=-1
                schedule()
            }
        }catch(e:Throwable){
            synchronized(this){if(stamp==generation){running=-1;error=e}}
        }
    }
    @Synchronized fun bytes()=cpuBytes
    @Synchronized fun ready(area:Int)=prepared.containsKey(area)
}
