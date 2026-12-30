package cn.rixu.daily

import kotlin.math.*

/** The rest pose of the single fur surface is shared by both levels of
 * detail. Convert each animated frame into a bind-to-world transform. */
internal class CatSkeleton {
    companion object {
        const val COUNT=26
        const val CHEST=.645f
        private const val HEAD=1.044f
        private const val NOSE=.412f
    }
    val bones=FloatArray(COUNT*16)
    val root=FloatArray(16)
    val body=FloatArray(16)
    val head=FloatArray(16)
    private val m=FloatArray(16)
    private val rest=Array(8){FloatArray(16)}
    var blink=0f;private set

    private fun translate(a:FloatArray,x:Float,y:Float,z:Float){
        for(i in 0..2)a[12+i]+=a[i]*x+a[4+i]*y+a[8+i]*z
    }
    private fun rotate(a:FloatArray,axis:Int,degrees:Float){
        val turn=degrees*(PI/180f)
        val c=cos(turn);val s=sin(turn)
        val r=(axis+1)%3*4;val v=(axis+2)%3*4
        for(i in 0..2){
            val first=a[r+i];val last=a[v+i]
            a[r+i]=first*c+last*s
            a[v+i]=last*c-first*s
        }
    }
    private fun origin(x:Float,y:Float,z:Float){
        System.arraycopy(root,0,m,0,16)
        translate(m,x,y,z)
    }
    private fun joint(slot:Int,src:FloatArray,x:Float,y:Float,z:Float){
        val o=slot*16
        System.arraycopy(src,0,bones,o,16)
        for(i in 0..2)bones[o+12+i]-=src[i]*x+src[4+i]*y+src[8+i]*z
    }
    private fun leg(x:Float,y:Float,z:Float,ex:Float,ey:Float,ez:Float){
        origin(x,y,z)
        val up=y-ey;val back=z-ez;val across=x-ex
        val yz=max(.0001f,sqrt(up*up+back*back))
        val inv=1f/yz
        val full=1f/sqrt(yz*yz+across*across)
        for(i in 0..2){
            val line=root[4+i]*up+root[8+i]*back
            m[i]=(root[i]*yz-line*(inv*across))*full
            m[4+i]=(root[i]*across+line)/.27f
            m[8+i]=(root[8+i]*up-root[4+i]*back)*inv
        }
    }
    // At rest the three axes are orthogonal but the long axis can be
    // stretched. Invert the affine frame once, with its actual axial length.
    private fun invert(dest:FloatArray){
        for(i in 0..2){
            val j=i*4
            val norm=m[j]*m[j]+m[j+1]*m[j+1]+m[j+2]*m[j+2]
            for(k in 0..2)dest[k*4+i]=m[j+k]/norm
            dest[12+i]=-(dest[i]*m[12]+dest[4+i]*m[13]+dest[8+i]*m[14])
        }
        dest[15]=1f
    }
    private fun bind(slot:Int,restFrame:FloatArray){
        val start=slot*16
        for(col in 0..3){
            val k=col*4
            for(i in 0..3)bones[start+k+i]=m[i]*restFrame[k]+m[4+i]*restFrame[k+1]+
                m[8+i]*restFrame[k+2]+m[12+i]*restFrame[k+3]
        }
    }
    private fun solve(i:Int,p:CatLeg,restPose:Boolean){
        leg(p.lateral,p.rootY,p.rootZ,p.kneeX,p.kneeY,p.kneeZ)
        if(restPose)invert(rest[i])else bind(4+i,rest[i])
        leg(p.kneeX,p.kneeY,p.kneeZ,p.soleX,p.ankleY,p.ankleZ)
        if(restPose)invert(rest[4+i])else bind(8+i,rest[4+i])
        origin(p.soleX-p.lateral,p.footY-.004f,p.footZ-if(p.front).414f else -.401f)
        joint(12+i,m,0f,0f,0f)
    }
    init{
        for(i in 0..3)root[i*5]=1f
        for(i in 0..3){
            val p=CatLeg(i<2,if(i%2==0)-1f else 1f)
            p.solve(CHEST,.004f,if(i<2).414f else -.401f,0f)
            solve(i,p,true)
        }
    }
    private var ux=1f;private var uy=0f;private var uz=0f
    private fun tail(p:CatMotion,j:Int){
        val x=p.tailX[j];val y=p.tailY[j];val z=p.tailZ[j]
        origin(x,y,z)
        val dx=(p.tailX[j+1]-x)/.132f
        val dy=(p.tailY[j+1]-y)/.132f
        val dz=(p.tailZ[j+1]-z)/.132f
        // Transport the preceding ring's X axis along the curve. Rebuilding
        // it from a fixed world up vector would flip the fur when the tail
        // travels almost horizontally on the way down to a sleeping pose.
        if(j==0){ux=1f;uy=0f;uz=0f}
        val along=ux*dx+uy*dy+uz*dz
        ux-=along*dx;uy-=along*dy;uz-=along*dz
        val length=1f/sqrt(max(1e-8f,ux*ux+uy*uy+uz*uz))
        ux*=length;uy*=length;uz*=length
        val vx=dz*uy-dy*uz;val vy=dx*uz-dz*ux;val vz=dy*ux-dx*uy
        for(i in 0..2){
            m[i]=root[i]*ux+root[4+i]*uy+root[8+i]*uz
            m[4+i]=root[i]*vx+root[4+i]*vy+root[8+i]*vz
            m[8+i]=-(root[i]*dx+root[4+i]*dy+root[8+i]*dz)
        }
        joint(16+j,m,0f,.743f,-.602f-.132f*j)
    }
    fun update(p:CatMotion,x:Float,y:Float,z:Float,yaw:Float,size:Float,covered:Boolean=false){
        val a=cos(yaw)*size;val b=sin(yaw)*size
        root[0]=a;root[2]=-b;root[5]=size;root[8]=b;root[10]=a
        root[12]=x;root[13]=y;root[14]=z
        System.arraycopy(root,0,body,0,16)
        translate(body,0f,p.center,0f)
        rotate(body,2,p.roll);rotate(body,0,p.tilt)
        joint(0,body,0f,CHEST,0f)
        System.arraycopy(body,0,head,0,16)
        translate(head,0f,p.headHeight,p.headForward)
        rotate(head,0,p.headPitch);rotate(head,1,p.headYaw);rotate(head,2,p.headRoll)
        joint(1,head,0f,HEAD,NOSE)
        val flex=if(covered)5.4f+.48f*p.ears else p.ears
        for(k in 0..1){
            val side=if(k==0)-1f else 1f
            System.arraycopy(head,0,m,0,16)
            translate(m,side*.273f,.234f,0f)
            rotate(m,2,-side*flex*(if(k==0).67f else 1f))
            joint(k+2,m,side*.273f,HEAD+.234f,NOSE)
        }
        for(k in p.legs.indices)solve(k,p.legs[k],false)
        for(j in 0..7)tail(p,j)
        blink=p.lids.coerceIn(0f,1f)
        joint(24,head,0f,HEAD,NOSE);joint(25,head,0f,HEAD,NOSE)
        bones[(if(blink<.899f)25 else 24)*16+15]=0f
    }
}
