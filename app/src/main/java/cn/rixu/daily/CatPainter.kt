package cn.rixu.daily

import android.content.res.AssetManager
import android.opengl.Matrix as M

/** Both buffers are created once per GL context. A tier change never reads
 * from storage, reallocates a mesh, or resets the cat's motion. */
internal class CatPainter(private val cat:CatModel,assets:AssetManager,hardware:Boolean,modest:Boolean){
    init{cat.rig.upload()}
    val pose=CatMotion()
    private val skeleton=CatSkeleton()
    private val shade=FloatArray(16)
    private val compact=FurDraw(FurSurface.load(assets,true),hardware)
    private val detailed=if(!hardware||modest)compact else FurDraw(FurSurface.load(assets,false),true)
    fun draw(sun:Sunlight,area:Int,x:Float,y:Float,z:Float,yaw:Float,size:Float,pet:Pet,lean:Boolean){
        val cap=if(area==4&&pet.coat.isEmpty())4 else hats.indexOf(pet.coat)
        skeleton.update(pose,x,y,z,yaw,size,cap>=0&&cap!=1)
        System.arraycopy(skeleton.root,0,shade,0,16)
        M.translateM(shade,0,0f,.023f,0f)
        sun.blend(true);sun.draw(cat.shade,shade);sun.blend(false)
        val collar=2+scarves.indexOf(pet.town.neck)
        sun.fur(if(lean)compact else detailed,skeleton,collar,if(cap<0)0 else 8+cap)
    }
}
