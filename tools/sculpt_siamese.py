"""A seal-point kitten for Rixu.  World basis is right, up, forward (+Z).
This file sculpts the rest surface. It runs offline only, not on a phone.
All dimensions refer to the animation rig in AnimalMotion.kt.
"""
from pathlib import Path
import math, struct, zlib, sys
import numpy as np
import scipy as sp
from scipy.interpolate import CubicSpline, PchipInterpolator
from skimage.measure import marching_cubes
import trimesh
import fast_simplification

F32=np.float32
def sat(a): return np.clip(a,0.,1.)
def smooth(a,b,x):
    q=sat((x-a)/(b-a))
    return q*q*(3.-2.*q)
def mix(a,b,t): return a+(b-a)*t
def union(d,e,w):
    # C1 rounded join. Contributions vanish just outside the transition.
    h=np.maximum(0.,1.-np.abs(d-e)/w)
    return np.minimum(d,e)-(.25*w)*h*h
def join(d,e,w): return -union(-d,-e,w)
def sq(a): return a*a
def egg(x,y,z,sx,sy,sz):
    return (np.sqrt(sq(x/sx)+sq(y/sy)+sq(z/sz))-1.)*min(sx,sy,sz)
def link(x,y,z,ay,az,by,bz,r,s,aspect=1.):
    u=sat(((y-ay)*(by-ay)+(z-az)*(bz-az))/((ay-by)**2+(az-bz)**2))
    return np.sqrt(x*x+sq(y-mix(ay,by,u))+sq((z-mix(az,bz,u))*aspect))-mix(r,s,u)
def gauss(x,y): return np.exp(-x*x-y*y)

# Taper the forehead, leave room for cheek pads below the temples, and round
# out the bridge between the eyes. The muzzle is sculpted into the face.
HEADY=1.044
HEADZ=.412
def cranium(x,y,z):
    cheek=gauss((x-.30)/.185,(y+.105)/.16)
    wide=.459-.028*y+.019*cheek
    f=(sq(x/wide)+sq(y/.405)+sq((z+.014)/.398)-1.)*.194
    front=smooth(.08,.30,z)
    # Small cleft between the whisker pads, a short nose bridge and a chin.
    volume=.063*gauss((x-.080)/.108,(y+.133)/.093)+.043*gauss(x/.086,(y+.068)/.131)
    volume+=.070*gauss(x/.173,(y+.232)/.095)+.028*cheek
    volume-=.008*gauss((x-.192)/.13,(y-.031)/.108)
    return f-front*volume
def ear_field(x,y,z):
    u=sat((y-.123)/.445)
    # Upright, slightly turned outwards, with a rounded tip and recessed concha.
    dx=x-(.294+.116*u-.016*np.sin(np.pi*u))
    span=.185-.133*u**1.3
    thick=.137-.084*u
    ex=dx/span
    ez=z+.025+.08*u+.295*dx
    hollow=smooth(-.037,.054,ez)*gauss(ex/.618,(u-.42)/.405)*.090
    cap=(np.maximum(.121-y,0.)/.134)**2+(np.maximum(y-.565,0.)/.049)**2
    return (np.sqrt(sq(ex)+sq((ez+hollow)/thick)+cap)-1.)*thick

# Continuous dorsal and ventral profiles from rump to sternum.
profile=np.array([
    [-.713,.651,0,0],[-.679,.654,.149,.155],[-.609,.652,.236,.242],
    [-.491,.652,.303,.306],[-.371,.651,.316,.326],[-.203,.646,.299,.304],
    [-.023,.644,.285,.296],[.146,.641,.304,.324],[.290,.642,.304,.34],
    [.416,.656,.270,.314],[.515,.673,.207,.258],[.586,.691,.116,.165],[.620,.704,0,0]])
mid=CubicSpline(profile[:,0],profile[:,1])
wide=CubicSpline(profile[:,0],profile[:,2]**2)
tall=CubicSpline(profile[:,0],profile[:,3]**2)
def body_field(x,y,z):
    u=np.clip(z,-.713,.620)
    rw=np.maximum(1.e-5,wide(u).astype(F32))
    rh=np.maximum(1.e-5,tall(u).astype(F32))
    # Squared end profiles retain rounded poles.
    d=(x*x+sq(y-mid(u).astype(F32))*np.clip(rw/rh,.58,1.25)-rw+.53*np.abs(z-u))
    return d/(.125+np.sqrt(x*x+sq(y-.64)+rw))
def sculpture(x,y,z):
    x=np.abs(x)
    face=cranium(x,y-HEADY,z-HEADZ)
    ear=ear_field(x,y-HEADY,z-HEADZ)
    face=union(face,ear,.049)
    body=body_field(x,y,z)
    neck=link(x,y,z,.643,.259,1.016,.364,.302,.255)
    body=union(body,neck,.074)
    skin=union(body,face,.098)
    for fore in (True,False):
        cx=.177 if fore else .201
        zz=.414 if fore else -.401
        qx=x-cx
        if fore:
            arm=link(qx,y,z,.649,.275,.377,.243,.136,.100,.91)
            shin=link(qx,y,z,.377,.243,.139,.37,.095,.081)
            arm=union(arm,shin,.039)
        else:
            arm=link(qx,y,z,.611,-.419,.374,-.293,.14,.115,.83)
            hip=egg(x-.184,y-.543,z+.417,.165,.241,.207)
            arm=union(arm,hip,.055)
            shin=link(qx,y,z,.374,-.293,.141,-.46,.104,.080)
            arm=union(arm,shin,.043)
        skin=union(skin,arm,.094 if fore else .115)
        # Low, gently flattened pads, the toes share the outline of the foot.
        toe=egg(qx,y-.085,z-zz,.115,.084,.143)
        toe=union(toe,egg(qx*.97,y-.066,z-zz-.046,.11,.066,.108),.021)
        outside=smooth(.05,.146,z-zz)*smooth(.0,.054,y)
        toe=toe+.0095*gauss((np.abs(qx)-.041)/.012,(y-.071)/.065)*outside
        skin=union(skin,toe,.043)
    skin=join(skin,.006-y,.014)
    # Rest tail extends along -Z. The rig curves this straight spine at runtime.
    length=sat((-.602-z)/1.056)
    tail=np.sqrt(sq(x)+sq(y-.743)+sq(z+.602+length*1.056))-(.089-.029*length+.006*np.sin(length*np.pi))
    return union(skin,tail,.044)

def build_mesh(step=.0085):
    # Deliberately sample through the symmetry plane: both sides of the face
    # meet on the same vertices. Limit the temporary field memory by slicing it.
    spans=[(-.61,.61),(-.066,1.757),(-1.776,1.008)]
    axes=[(np.arange(math.floor(a/step),math.ceil(b/step)+1,dtype=F32)*F32(step)) for a,b in spans]
    vx,vy,vz=axes
    x=vx[:,None,None];y=vy[None,:,None]
    field=np.empty((len(vx),len(vy),len(vz)),dtype=F32)
    for i in range(0,len(vz),12):
        field[:,:,i:i+12]=sculpture(x,y,vz[None,None,i:i+12])
    for edge in (field[0],field[-1],field[:,0],field[:,-1],field[:,:,0],field[:,:,-1]):
        assert edge.min()>0
    v,f,_,_=marching_cubes(field,0,spacing=(step,)*3,allow_degenerate=False)
    v=v.astype('f8')+np.array([q[0] for q in axes])
    mesh=trimesh.Trimesh(v,f)
    mesh.fix_normals()
    print('Sculpt',mesh.vertices.shape,mesh.faces.shape,mesh.is_watertight,mesh.euler_number,mesh.bounds,flush=True)
    assert mesh.is_volume and mesh.euler_number==2
    return mesh

def normalise(x):
    return x/np.maximum(np.linalg.norm(x,axis=-1,keepdims=True),1.e-9)
def gradient(v,h=.0029):
    columns=[]
    for axis in np.eye(3)*h:
        columns.append(sculpture(*(v+axis).T)-sculpture(*(v-axis).T))
    return normalise(np.stack(columns,axis=-1))
def round_tail(v,f):
    # The simplified straight tail can contain long strips of thin faces.
    # Flip the internal diagonals when both triangles gain a better aspect
    # ratio. Reproject the relaxed rings before assigning blend weights.
    v=v.copy();f=f.copy()
    tail=v[:,2]<-.769
    def quality(a,b,c):
        ab=v[b]-v[a];ac=v[c]-v[a];bc=v[c]-v[b]
        return np.linalg.norm(np.cross(ab,ac))/(ab@ab+ac@ac+bc@bc)
    for _ in range(9):
        t=np.flatnonzero(tail[f].all(axis=1));segments={}
        for i in t:
            a,b,c=f[i]
            for j,k,l in [(a,b,c),(b,c,a),(c,a,b)]:
                segments[j,k]=i,l
        changed=set()
        for (a,b),(i,c) in segments.items():
            if a>=b or (b,a) not in segments or i in changed:continue
            j,d=segments[b,a]
            if j in changed or (c,d) in segments or (d,c) in segments:continue
            if min(quality(a,d,c),quality(b,c,d))<1.065*min(quality(a,b,c),quality(b,a,d)):continue
            n1=np.cross(v[d]-v[a],v[c]-v[a])
            n2=np.cross(v[c]-v[b],v[d]-v[b])
            old=np.cross(v[b]-v[a],v[c]-v[a])
            if n1@old<0. or n2@old<0.:continue
            f[i]=(a,d,c);f[j]=(b,c,d)
            changed.update((i,j))
        graph=trimesh.Trimesh(v,f,process=False)
        lap=trimesh.smoothing.laplacian_calculation(graph)
        v[tail]=mix(v[tail],(lap@v)[tail],.44)
        tangent=gradient(v[tail])
        v[tail]-=tangent*sculpture(*v[tail].T)[:,None]
    assert graph.is_volume and graph.euler_number==2
    return v,f



def retopo(mesh,target):
    v,f=fast_simplification.simplify(np.array(mesh.vertices),np.array(mesh.faces,dtype=np.int32),target_count=target,agg=6.5)
    out=trimesh.Trimesh(v,f)
    out.fix_normals()
    print('Reduced',target,out.vertices.shape,out.faces.shape,out.is_watertight,out.euler_number,flush=True)
    assert out.is_volume and out.euler_number==2
    v=out.vertices.view(np.ndarray).copy()
    f=out.faces.view(np.ndarray).copy()
    # Relax the interior of every triangular fan, then project back onto
    # the level set to preserve design measurements rather than shrinking.
    lap=trimesh.smoothing.laplacian_calculation(out)
    for _ in range(5):
        v=mix(v,lap@v,.32)
        n=gradient(v)
        ds=sculpture(*v.T)
        v-=n*np.clip(ds,-.011,.011)[:,None]*.79
    # Folded, narrow triangles can survive simplification at high curvature.
    # Redistribute just the affected vertices tangentially before binding.
    for _ in range(16):
        n=gradient(v,.005)
        a,b,c=f.T
        dx=v[b]-v[a];dy=v[c]-v[a]
        measure=np.sum((n[a]+n[b]+n[c])*np.cross(dx,dy),axis=1)/3
        trouble=measure<.100*np.maximum((dx*dx).sum(axis=1),(dy*dy).sum(axis=1))
        if not trouble.any():break
        influence=np.zeros(len(v))
        influence[f[trouble]]=.61
        delta=(lap@v-v)*influence[:,None]
        v+=delta-n*np.sum(n*delta,axis=1)[:,None]*.84
    assert np.all(measure>0)
    n=gradient(v,.005)
    vn=normalise(.85*n+.15*(lap@n))
    v,f=round_tail(v,f)
    tail=v[:,2]<-.769
    vn[tail]=gradient(v[tail],.005)
    return v,f,vn

if __name__=='__main__' and '--cage' in sys.argv:
    mesh=build_mesh()
    np.savez('sculpt.npz',v=mesh.vertices,f=mesh.faces)
    for t in [18600,8500]:
        v,f,n=retopo(mesh,t)
        print('range',v.min(axis=0),v.max(axis=0))
        np.savez('draft%d.npz'%t,v=v,f=f,n=n)
    sys.exit()

def rgb(value):
    return np.array([(value>>16)&255,(value>>8)&255,value&255],dtype=float)
def tint(c,d,w):
    return mix(c,d if isinstance(d,np.ndarray) else rgb(d),np.expand_dims(w,-1))
def coat(v,n):
    x,y,z=v.T
    x=np.abs(x)
    a=y-HEADY
    b=z-HEADZ
    ivory=rgb(0xffedcb)
    # Dark guard hairs down the spine give way to light fur on the underside.
    dorsum=smooth(.43,.97,y+.067*np.cos(z*4.8))
    coat=tint(ivory,0xdfb989,.79*dorsum)
    coat=tint(coat,0xfdf1d8,.78*smooth(.06,.52,z))
    sock=smooth(.454,.133,y+.020*np.sin(14*z)-.012*x)
    coat=tint(coat,0xbb8b68,smooth(.513,.302,y)*.76)
    coat=tint(coat,0x553631,sock)
    coat=tint(coat,0x402831,smooth(.18,.024,y)*.57)
    for axis in (.177,.201):
        # Recessed lines between the toes.
        fore=axis==.177
        front=z-(.414 if fore else -.401)
        line=gauss((np.abs(x-axis)-.041)/.009,(y-.082)/.05)*smooth(.078,.146,front)*smooth(.29,.16,abs(front))
        coat=tint(coat,0x36232a,.75*line)
    brush=smooth(.551,.874,-z)*smooth(.188,.107,np.hypot(x,y-.743))
    coat=tint(coat,tint(rgb(0x9c6d53),0x3e2630,smooth(.689,1.35,-z)),brush)
    # A cool, feathered brown point expands around the eyes and centre of
    # the nose. The border follows the cheekbones rather than a painted disk.
    q=np.hypot(x/.406,(a+.058)/.342)
    q+=.038*np.cos(13*x+.37)+.035*np.sin(12*a+7*x)+.035*smooth(.12,.31,a)
    q+=.014*np.sin(24*a-18*x)*np.cos(31*x)
    face=tint(rgb(0xffeac8),0xe9c69e,.28+.37*smooth(.15,.376,a))
    face=tint(face,0xe5bb88,.48*smooth(-.13,-.364,a))
    mask=smooth(-.068,.20,b)
    face=tint(face,0xb18066,mask*smooth(1.265,.78,q))
    face=tint(face,0x633f36,mask*smooth(1.052,.565,q))
    face=tint(face,0x422932,mask*smooth(.90,.46,q)*.8)
    orbital=gauss((x-.196)/.157,(a-.028)/.122)
    face=tint(face,0x33202a,mask*orbital*.83)
    cheeks=gauss((x-.086)/.134,(a+.142)/.098)
    face=tint(face,0xac765d,mask*cheeks*.94)
    face=tint(face,0xd8a87f,mask*gauss(x/.19,(a+.246)/.085)*.64)
    face=tint(face,0x805144,mask*gauss(x/.055,(a+.043)/.097)*.43)
    face=tint(face,0xd68676,mask*gauss((x-.286)/.096,(a+.123)/.054)*.35)
    # Ear rim, dark point and recessed warm pink concha.
    u=sat((a-.123)/.445)
    dx=x-(.294+.116*u-.016*np.sin(np.pi*u))
    ex=dx/(.185-.133*u**1.3)
    ez=b+.025+.080*u+.295*dx
    ear_zone=smooth(.135,.342,a+.48*(x-.27)-.069*smooth(-.022,.12,b))*smooth(.086,.247,x)*smooth(.186,.067,b)
    ear_col=tint(rgb(0x794d40),0x402530,smooth(.06,.846,u))
    ear_col=tint(ear_col,0xbb8165,.39*smooth(.59,1.08,np.abs(ex))*smooth(.98,.5,u))
    bowl=np.sqrt(sq((ex-.045)/.76)+sq((u-.477)/.471))
    inside=smooth(.00,.065,ez)*smooth(1.115,.735,bowl)*smooth(-.09,.1,n[:,2])
    ear_col=tint(ear_col,tint(rgb(0xdf967f),0x954f51,smooth(.17,.907,bowl)),inside)
    face=tint(face,ear_col,ear_zone)
    weight=smooth(.673,.925,y+.37*(z-.28))
    coat=tint(coat,face,weight)
    # Short-distance ambient occlusion, calculated once when baking.
    ao=np.zeros(len(v))
    for length,w in [(.035,.21),(.094,.43),(.182,.36)]:
        h=sculpture(*(v+n*length).T)
        ao+=w*sat(.87-h/length)
    coat*=1.-.198*ao[:,None]
    return np.clip(coat,0,255)

def weight_table(v,low=False):
    # 0 trunk, 1 head, 2–3 ears, 4–7 humeri and thighs, 8–11 shins,
    # 12–15 paws, 16–23 tail, 24–25 animated eye surfaces.
    x,y,z=v.T
    side=(x>0).astype(np.int32)
    x=abs(x)
    leg=side+2*(z<0)
    w=np.zeros((len(v),26))
    ids=np.arange(len(v))
    # Fade influence across the side of the ribs, not just at the leg
    # root. Interpolate the inside of each limb across a wider underbelly.
    width=smooth(.13,.515,y)
    legging=smooth(.71,.086,y)*smooth(0.,mix(.061,.220 if low else .17,width),x)
    legging*=smooth(0.,mix(.055,.397,width),abs(z))
    bend=smooth(.50,.27,y)
    paw=smooth(.269,.10,y)
    w[ids,4+leg]=legging*(1.-paw)*(1.-bend)
    w[ids,8+leg]=legging*(1.-paw)*bend
    w[ids,12+leg]=legging*paw
    head=smooth(.497,1.031,y+.668*(z-.276))
    w*=1.-head[:,None]
    ear=smooth(.15,.437,y-HEADY)*smooth(.146,.315,x)*smooth(.20,.07,z-HEADZ)
    w[:,1]=head*(1-ear)
    w[ids,2+side]=head*ear
    tail=smooth(.473,.754,-z+.23*(y-.743))*smooth(.354,.101,np.hypot(x,y-.743))
    w*=1.-tail[:,None]
    along=np.clip((-z-.602)/.132-.50,0,7)
    a=along.astype(np.int32)
    w[ids,16+a]=tail*(1.-(along-a))
    w[ids,17+a]+=tail*(along-a)
    w[:,0]=np.maximum(0.,1.-w.sum(axis=1))
    return normalise_weights(w)

def normalise_weights(w):
    extra=np.argsort(-w,axis=1)[:,4:]
    np.put_along_axis(w,extra,0.,axis=1)
    w=w/(w.sum(axis=1)[:,None])
    assert np.all((w>0).sum(axis=1)<=4)
    return w

def rig_surface(v,f,low):
    # Diffuse weights along adjacent triangles. The belly, heels and elbow
    # must share the same bend even while a planted paw is still in stance.
    lap=trimesh.smoothing.laplacian_calculation(trimesh.Trimesh(v,f,process=False))
    x,y,z=v.T
    blend=.67*smooth(.131,.285,y)*smooth(.740,.508,y)
    blend*=smooth(-.71,-.41,z)*smooth(.655,.454,z)
    M=weight_table(v,low)
    for _ in range(10 if low else 18):
        M+=blend[:,None]*(lap@M-M)
    return normalise_weights(M)

def weights8(values):
    ids=np.argsort(-values,axis=1)[:,:4]
    f=np.take_along_axis(values,ids,axis=1)
    m=np.rint(f*255).astype(np.int32)
    m[:,0]+=255-m.sum(axis=1)
    assert m.min()>=0 and m.max()<=255
    slots=np.argsort(-m,axis=1)
    return np.column_stack((np.take_along_axis(ids,slots,axis=1),np.take_along_axis(m,slots,axis=1))).astype('u1')

def depth(x,y):
    """Distance to the facial surface, measured on the same level set."""
    x=np.abs(x)
    hi=np.ones_like(x+y,dtype='f8')*.55
    lo=np.zeros_like(hi)
    for _ in range(24):
        z=(lo+hi)*.5
        low=cranium(x,y,z)<0
        lo=np.where(low,z,lo)
        hi=np.where(low,hi,z)
    return (lo+hi)*.5

def taper(u,start,end): return mix(start,end,smooth(0.,1.,u))
class Skin:
    def __init__(self,body,low):
        self.low=low
        self.items=[]
        v,f,n=body
        self.add(v,f,n,coat(v,n),rig_surface(v,f,low))
    def garment_weights(self,points):
        # Transfer the deformation from the closest points of this exact
        # mesh tier. Binding to the analytic shape alone can hide the trim.
        v,f,_,_,weights,*_=self.items[0]
        if not hasattr(self,'search'):
            self.search=sp.spatial.cKDTree(v[f].mean(axis=1))
        _,ids=self.search.query(points,k=10)
        triangles=v[f[ids.ravel()]]
        q=np.repeat(points,len(ids[0]),axis=0)
        closest=trimesh.triangles.closest_point(triangles,q)
        best=np.argmin(np.linalg.norm(closest-q,axis=1).reshape(ids.shape),axis=1)
        k=np.arange(len(ids))*ids.shape[1]+best
        d=trimesh.triangles.points_to_barycentric(triangles[k],closest[k])
        cols=f[ids.ravel()[k]]
        return normalise_weights(np.maximum(np.einsum("ni,nij->nj",d,weights[cols]),0.))

    def add(self,v,f,n,c,w,fx=0,lids=None):
        count=len(v)
        if isinstance(w,int):w=np.broadcast_to(np.eye(26)[w],(count,26))
        if isinstance(c,int):c=rgb(c)
        c=np.broadcast_to(c,(count,3))
        if lids is None:lids=np.zeros((count,2))
        self.items.append((np.array(v),np.array(f),np.array(n),c,w,np.broadcast_to(fx,(count,)),lids))
    def finish(self):
        sizes=np.array([len(v) for v,*_ in self.items])
        indices=np.concatenate([item[1]+start for item,start in zip(self.items,np.cumsum(sizes)-sizes)])
        v,_,n,c,w,fx,m=[np.concatenate(b) for b in zip(*self.items)]
        assert len(v)<65536 and np.isfinite(np.column_stack([v,n,w,c,m])).all()
        return dict(v=v,f=indices,n=normalise(n),c=np.clip(np.rint(c),0,255),w=w,fx=fx,m=m)
    def stroke(self,ps,widths,col,w=1,ns=6,bright=0):
        p=np.asarray(ps);W=np.asarray(widths)
        tangent=normalise(np.gradient(p,axis=0))
        # Parallel transport avoids twists in curves close to the vertical.
        base=np.zeros_like(p)
        ref=np.eye(3)[np.argmin(abs(tangent[0]))]
        for i in range(len(p)):
            ref=normalise(ref-np.dot(ref,tangent[i])*tangent[i])
            base[i]=ref
        ortho=np.cross(tangent,base)
        angles=np.arange(ns)*math.tau/ns
        n=base[:,None,:]*np.cos(angles)[None,:,None]+ortho[:,None,:]*np.sin(angles)[None,:,None]
        v=p[:,None,:]+W[:,None,None]*n
        col=np.broadcast_to(col if not isinstance(col,int) else rgb(col),(len(p),3))
        f=strip(len(p),ns)
        self.add(v.reshape(-1,3),f,n.reshape(-1,3),np.repeat(col,ns,axis=0),w,bright)
    def lens(self,side,x0,y0,sx,sy,layer,top,bot,steps=22,rows=4,eye=True,flash=False,tip=0.,ink=False):
        if self.low:
            rows=max(2,rows-1);steps=max(6,round(steps*.71))
        a=np.tile(np.arange(steps)*math.tau/steps,rows)
        r=np.repeat(np.arange(1,rows+1)/rows,steps)
        u=np.r_[0.,np.cos(a)*r];w=np.r_[0.,np.sin(a)*r]
        x=x0+sx*u*(1.+tip*w)
        if eye and steps>=15 and rows>=3 and sx>.085:w=w*(1.-.175*u**2)
        y=y0+sy*w
        if eye:
            y+=.082*(x*side-.186)
        z=depth(x,y)
        bulge=np.maximum(0.,1.-sq((x*side-.188)/.121)-sq((y-.022)/.135)) if eye else 1.-u*u-w*w
        offset=layer+(bulge*(.019 if eye else .009 if not ink else .001))
        v=np.column_stack([x,y+HEADY,z+HEADZ+offset])
        n=gradient(v)
        if eye:
            n[:,0]+=(x-side*.188)*1.84
            n[:,1]+=(y-.022)*2.05
        else:
            n[:,0]+=u*.55
            n[:,1]+=w*.67
        c=tint(rgb(bot),top,smooth(-1.,.75,w))
        ring=np.arange(steps)
        f=np.vstack([np.column_stack((np.zeros(steps,dtype=int),ring+1,(ring+1)%steps+1)),strip(rows,steps)+1])
        if eye:
            # Drive both dimensions of the blink along the face instead of
            # scaling an eyeball into the skull.
            cx=(x*side-.188)/.121
            cy=.037-.034*cx**2
            lids=np.column_stack([cy-y,depth(x,cy)-z-.014*bulge])
        else:lids=None
        self.add(v,f,n,c,24 if eye else 1,2 if flash else 0,lids)
    def face(self):
        for q in (-1,1):
            self.lens(q,q*.188,.024,.122,.128,.005,0x281c26,0x392932,28,6)
            self.lens(q,q*.188,.018,.108,.114,.008,0x203b60,0x96deee,26,5)
            self.lens(q,q*.186,.017,.097,.107,.0106,0x164074,0x57cff1,26,5)
            self.lens(q,q*.18,.029,.069,.092,.0134,0x0b1525,0x182f44,22,5)
            self.lens(q,q*.178-.023,.077,.026,.027,.0178,0xfffdf0,0xfffee9,14,2,flash=True)
            self.lens(q,q*.18+.042,-.025,.010,.010,.0178,0xaddff0,0xc1f6fd,9,2,flash=True)
            # A continuous lid rests over a closed eye.
            u=np.linspace(0.,1.,8 if self.low else 13)
            x=q*(.087+.198*u)
            y=.006+.038*np.sin(math.pi*u)+.007*u
            pos=np.column_stack([x,y+HEADY,depth(x,y)+HEADZ+.007])
            self.stroke(pos,.004+.009*np.sin(u*math.pi),0x2e1821,25)
            # Gentle cat mouth, carved into the white-toffee pads.
            x=q*.086*u
            y=-.156-.024*np.sin(math.pi*u)-.004*u
            pos=np.column_stack([x,y+HEADY,depth(x,y)+HEADZ+.0069])
            self.stroke(pos,.0078-.0055*u**3,0x351d23)
            for k in range(3):
                u=np.linspace(0.,1.,6 if self.low else 10)
                x=q*(.142+.011*k+.408*u-.036*(k-1)**2*u)
                y=-.127-.032*k+(.075-.064*k)*u-.028*u*u
                start=depth(x[0],y[0])
                z=start+.004+.042*u-.063*u*u
                wh=np.column_stack([x,y+HEADY,z+HEADZ])
                self.stroke(wh,.006-.0047*u,tint(rgb(0xffe0ba),0xfff2d3,u),ns=5)
                if not self.low:
                    self.lens(q,q*(.128+.019*(k%2)),-.116-.032*k,.007,.006,.0063,0x583036,0x5e3530,8,2,False,ink=True)
        y=np.linspace(-.116,-.16,6)
        self.stroke(np.column_stack([y*0,y+HEADY,depth(y*0,y)+HEADZ+.006]),np.full(len(y),.0076),0x321c26)
        self.lens(1,0.,-.097,.055,.043,.009,0x6f4344,0x281d26,22,5,False,tip=.47)
        self.lens(1,-.013,-.078,.018,.007,.019,0xd99c8a,0xa67e76,12,2,False)
def strip(rows,segments):
    a=np.arange(segments*(rows-1))
    b=np.where(a%segments==segments-1,a-segments+1,a+1)
    return np.vstack((np.column_stack((a,b,a+segments)),np.column_stack((b,b+segments,a+segments))))

def round_shape(s,p,rad,c,shiny=False,count=12,bands=7,w=0):
    a=np.arange(count)*math.tau/count
    t=np.linspace(-1.50,1.50,bands)
    dirs=np.stack([np.cos(t[:,None])*np.cos(a)[None,:],np.sin(t[:,None])+np.zeros_like(a)[None,:],
        np.cos(t[:,None])*np.sin(a)[None,:]],axis=-1).reshape(-1,3)
    v=np.array(p)+dirs*rad
    col=tint(rgb(c[0]),c[1],smooth(-1.,1.,dirs[:,1]))
    s.add(v,strip(bands,count),normalise(dirs/rad),col,w,2 if shiny else 0)
def charm(s):
    # Sample a collar cross-section on the actual rest surface. Vertices
    # inherit the same skin weights as the fur immediately below the band.
    rim=np.array([-.033,-.031,-.028,-.024,0.,.023,.028,.031,.033])
    out=np.array([-.002,.008,.011,.012,.0125,.012,.011,.008,-.002])
    colors=[0x662830,0x922e2c,0xd57447,0xba4238,0xcd493a,0xc13c35,0xf3935a,0xa6382a,0x772021]
    if s.low:
        k=np.array([0,2,4,6,8]);rim=rim[k];out=out[k];colors=[colors[i] for i in k]
    count=40 if s.low else 68
    a=np.arange(count)*math.tau/count
    direction=np.column_stack([np.sin(a),-.625*np.cos(a),.780625*np.cos(a)])
    mid=[0.,.806,.251]+rim[:,None]*np.array([[0.,.780625,.625]])
    d=np.zeros((len(rim),count))+.211
    e=d+.37
    for _ in range(14):
        t=(d+e)*.5
        p=mid[:,None,:]+direction[None,:,:]*t[:,:,None]
        inside=sculpture(*np.moveaxis(p,2,0))<0
        d=np.where(inside,t,d);e=np.where(inside,e,t)
    base=mid[:,None,:]+direction[None,:,:]*t[:,:,None]
    n=gradient(base.reshape(-1,3))
    v=base.reshape(-1,3)+np.repeat(out,count)[:,None]*n
    c=np.repeat(np.array([rgb(i) for i in colors]),count,axis=0)
    s.add(v,strip(len(rim),count),n,c,s.garment_weights(base.reshape(-1,3)))
    y,z=base[len(rim)//2,0,1:]
    round_shape(s,[0,y-.013,z+.018],[.034,.039,.025],[0xb1722a,0xfad67d])
    center=np.array([0.,y-.062,z+.045])
    round_shape(s,center,[.064,.064,.061],[0xc07520,0xffdf71],count=14 if s.low else 21,bands=11)
    az=np.linspace(-1.22,1.22,15)
    front=center+np.column_stack([.0625*np.sin(az),np.full(len(az),-.009),.0612*np.cos(az)])
    s.stroke(front,np.full(len(az),.0049),0x91431f,w=0,ns=5)
    round_shape(s,center+[0.,-.011,.060],[.012,.012,.005],[0x5c301d,0x733918],w=0,count=8,bands=5)
    round_shape(s,center+[-.022,.028,.050],[.014,.008,.006],[0xffefae,0xfff7cb],True,count=9,bands=5)

# The six collar and hat indexes correspond to Journeys.kt. Each accessory
# gets its own index range. Materials are baked to avoid rebuilding geometry
# or allocating textures while swapping clothes.
def garment(s,kind):
    count=38 if s.low else 68
    tone=[(0x875136,0xdba761,0xffe1a7),(0x5c372b,0xab5734,0xe69854),
          (0x174863,0x306f9d,0xcce8dc),(0x8b4b26,0xeab85d,0xffe089),
          (0x813536,0xcc5c53,0xffb395),(0x143f3b,0x277462,0x96c8a5)][kind]
    size=(.052,.038,.083,.092,.036,.046)[kind]
    radii=[-.002,.014,.025,.028,.031,.026,.022,.014,-.002]
    layer=np.array([-.99,-.96,-.88,-.70,0.,.71,.84,.93,1.])
    colors=[tone[0],tone[1],tone[2],tone[1],tone[1],tone[1],tone[2],tone[1],tone[0]]
    if s.low:
        chosen=[0,2,3,5,6,8]
        radii=[radii[j] for j in chosen];colors=[colors[j] for j in chosen];layer=layer[chosen]
    ang=np.arange(count)*math.tau/count
    # Tilt the band across the shoulders, narrowing it at the nape.
    ray=np.stack([np.sin(ang),-.625*np.cos(ang),.780625*np.cos(ang)],axis=1)
    offset=layer[:,None]*size*(.82+.18*np.cos(ang))
    origin=[0.,.802,.243]+offset[:,:,None]*[0.,.780625,.625]
    d=offset*0+.221;e=d+.367
    for _ in range(15):
        t=(d+e)*.5
        pts=origin+ray[None,:,:]*t[:,:,None]
        inside=sculpture(*np.moveaxis(pts,2,0))<0.
        d=np.where(inside,t,d);e=np.where(inside,e,t)
    p=pts.reshape(-1,3)
    n=gradient(p)
    v=p+np.repeat(radii,count)[:,None]*n
    colors=np.repeat([rgb(c) for c in colors],count,axis=0)
    s.add(v,strip(len(layer),count),n,colors,s.garment_weights(p))
    def bead(center,size,swatch,pieces=12,lat=8):
        round_shape(s,center,size,swatch,count=max(7,pieces-4) if s.low else pieces,bands=lat-1 if s.low else lat)
    def pad(center,scale,color,power=.52,angle=0.,side=0.):
        # Rounded corners and a softly rolled edge.
        count=12 if s.low else 20
        bands=7 if s.low else 11
        a,b=np.meshgrid(np.arange(count)*math.tau/count,np.linspace(-1.565,1.565,bands))
        u=np.stack([np.cos(a)*np.cos(b),np.sin(b),np.sin(a)*np.cos(b)],axis=-1).reshape(-1,3)
        m=math.cos(angle);q=math.sin(angle)
        rot=np.array([[m,q,0.],[-q,m,0.],[0.,0.,1.]])
        m=math.cos(side);q=math.sin(side)
        rot=rot@np.array([[1.,0.,0.],[0.,m,q],[0.,-q,m]])
        shaped=np.sign(u)*np.abs(u)**power
        norm=normalise(np.sign(u)*np.abs(u)**(2.-power)/scale)
        c=tint(rgb(color[0]),color[1],smooth(-.93,.86,u[:,1]))
        s.add(center+(shaped*scale)@rot,strip(bands,count),norm@rot,c,0)
    def sew(a,b,color,r):
        curve=np.linspace(a,b,6)
        s.stroke(curve,np.full(len(curve),r),color,w=0)
    anchor=pts[len(layer)//2,0]
    y,z=anchor[1]-.012,anchor[2]+.037
    if kind==0:
        # Stamp-shaped enamel pin, mint landscape and a little rising sun.
        pad([0,y,z+.014],[.083,.079,.017],[0xcba575,0xfff3ce],.21,side=.38)
        pad([0,y-.009,z+.033],[.065,.059,.009],[0x377372,0x6ca6ae],.19,side=.38)
        bead([-.021,y+.009,z+.053],[.021,.021,.010],[0xffca69,0xffe38b],10,7)
        for pt in [-.031,.024]:
            pad([pt,y-.039,z+.033],[.035,.021,.010],[0x79a989,0xc8df9b],.65,angle=pt*10.,side=.38)
    elif kind==1:
        pad([.343,.61,-.11],[.083,.152,.188],[0x693321,0xbc6839],.36,side=.06)
        pad([.427,.658,-.106],[.008,.092,.176],[0x603323,0x863a1f],.34,side=.06)
        pad([.433,.672,-.107],[.013,.094,.180],[0xb36138,0xed9c54],.44,side=.06)
        pad([.45,.588,-.111],[.011,.051,.028],[0x552e24,0x874623],.29)
        bead([.464,.58,-.11],[.009,.018,.018],[0xc36e2c,0xffdb75])
        t=np.linspace(0,1,12)
        strap=np.stack([.352-.256*t*t,.679+.284*t,-.213+.316*t],axis=1)
        s.stroke(strap,.031+0*t,tone[1],0,8)
        sew([.41,.612,-.28],[.41,.612,.06],tone[2],.004)
        bead([0,y,z+.004],[.049,.046,.019],[0x854523,0xe4b658])
    elif kind in (2,5):
        for sign in (-1,1):
            # Tapered velvet bow wings with a folded central crease.
            a=np.arange(10 if s.low else 16)*math.tau/(10 if s.low else 16)
            t=np.linspace(0.,1.,8 if s.low else 13)
            u,b=np.meshgrid(t,a,indexing='ij')
            r=(.027+.072*u)*np.sqrt(1.-np.maximum(0.,(u-.67)/.332)**2)
            x=sign*(.011+.157*u-.012*(np.sin(b)**2)*u)
            yy=y+.028*u+r*np.cos(b)
            zz=z+.014-.036*u*u+.58*r*np.sin(b)
            norm=np.stack([sign*(u-.58)*1.4,.58*np.cos(b),np.sin(b)],axis=-1)
            col=tint(rgb(tone[0]),tone[1],.80+.2*np.cos(b)-.68*gauss((u-.18)/.33,np.cos(b)/.31))
            col=tint(col,0xf9e7be if kind==2 else tone[2],.87*smooth(.626,.75,u)*smooth(.926,.83,u))
            s.add(np.stack([x,yy,zz],axis=-1).reshape(-1,3),strip(len(t),len(a)),normalise(norm.reshape(-1,3)),col.reshape(-1,3),0)
        bead([0,y-.007,z+.027],[.046,.047,.037],[0x9f5125,0xffd572])
        bead([-.012,y+.005,z+.062],[.010,.009,.004],[0xffcf62,0xfff5c3],8,5)
    elif kind==3:
        pad([.291,.546,.313],[.054,.154,.087],[0xbd742c,0xf9c768],.62,angle=.135,side=.72)
        for dz in [-.034,0.,.034]:
            sew([.314,.45,.23+dz],[.314,.385,.174+dz],0xffdb91,.011)
        bead([.24,.597,.416],[.076,.064,.062],[0xb67631,0xf7ce78])
    else:
        for i in range(-5,6):
            a=i*.226
            pt=[.336*math.sin(a),.776-.257*math.cos(a),.279+.362*math.cos(a)]
            near=pts[len(pts)//2,round(count*a/math.tau)%count]
            pt=mix(pt,near,.16)
            rad=.046 if i else .064
            bead(pt,[rad]*3,[0xb44639,0xffc08f] if i%2 else [0x912831,0xff7856],10,7)
def bonnet(s,kind):
    base=np.array([0.,HEADY,HEADZ])
    def bead(p,r,c,k=12,m=7,glow=False):
        round_shape(s,base+p,r,c,shiny=glow,count=max(7,k-4) if s.low else k,bands=m-1 if s.low else m,w=1)
    def lathe(profile,palette,brim=False,segs=40,shape=None):
        # Ring coordinates in head space. A scooped outer edge lets each
        # ear move beside the brim, without ever crossing the fabric.
        if s.low:segs=max(15,round(segs*.68))
        a=np.arange(segs)*math.tau/segs
        rr=[];c=[]
        for i,(h,w,d,cx,cz,code) in enumerate(profile):
            z=cz+d*np.cos(a);x=cx+w*np.sin(a)
            y=h+np.zeros_like(x)
            if brim:
                opening=smooth(.227,.108,abs(z+.061))
                x=mix(x,.199*np.tanh(x/.196),opening)
                y+=.026*(np.cos(a*2.)-.64)*(w/.458)-.055*z
            if shape is not None:x,y,z=shape(a,i,x,y,z)
            # Leave room for an inward ear flick under the crown.
            x=x*(1.-.077*smooth(.255,.125,abs(z+.063)))
            rr.append(np.column_stack([x,y,z]))
            c.append(np.broadcast_to(rgb(palette[code]),(segs,3)))
        p=np.array(rr)
        normal=normalise(np.cross(np.roll(p,-1,axis=1)-np.roll(p,1,axis=1),np.gradient(p,axis=0)))
        s.add(base+p.reshape(-1,3),strip(len(rr),segs),normal.reshape(-1,3),np.vstack(c),1)
    if kind==0:
        lathe([(.386,.134,.135,0,0,0),(.39,.443,.465,0,0,0),(.398,.486,.487,0,0,1),(.412,.493,.49,0,0,2),
               (.424,.471,.477,0,0,3),(.421,.451,.462,0,0,2),(.429,.33,.346,0,0,1),(.425,.204,.211,0,0,1)],
               [0xb57a37,0xdfa953,0xffdf83,0xe3b462],True,76)
        lathe([(.362,.219,.222,0,.013,0),(.420,.227,.237,0,.013,0),(.435,.235,.24,0,.013,1),
               (.498,.227,.233,0,.013,1),(.502,.21,.216,0,.013,0),(.517,.212,.215,0,.013,2),
               (.562,.205,.209,0,.013,3),(.594,.181,.188,0,.013,2),(.612,.144,.138,0,.013,3),
               (.619,.083,.079,0,.013,2),(.621,.001,.001,0,.013,3)],
               [0x9e5329,0xb74f30,0xe7af55,0xf4c972])
        stem=np.array([[.107,.446,.231],[.15,.482,.201],[.18,.539,.166],[.211,.602,.126]])
        s.stroke(base+stem,np.full(4,.006),0xffd882,1,6)
        for j in range(5):
            bead([.144+j*.015+(.008 if j%2 else -.008),.485+j*.024,.213-j*.018],[.019,.029,.013],[0xe39f36,0xffdf6a],9,6)
    elif kind==1:
        for j in range(-3,4):
            x=.104*j;y=.277-abs(j)**1.6*.013
            z=depth(np.array([x]),np.array([y]))[0]+.025
            for i in range(6):
                a=i*math.pi/3.+j*.654
                bead([x+.044*math.sin(a),y+.044*math.cos(a),z+.004-.021*math.sin(a)*j/3.],
                    [.031,.031,.018],[0xf9d690,0xfffae3],9,6)
            bead([x,y,z+.025],[.034,.034,.028],[0xd98219,0xffd430],12,7)
            if j!=0:bead([x,y-.043,z-.034],[.055,.038,.034],[0x385421,0x88ab51],9,6)
    elif kind==2:
        x=np.linspace(-.39,.39,42)
        y=np.stack([.214-.21*x*x+t for t in (-.054,-.05,-.045,-.038,.037,.044,.049,.054)])
        z=depth(x,y)+np.array([-.003,.011,.016,.014,.014,.016,.011,-.003])[:,None]
        p=np.stack([np.broadcast_to(x,y.shape),y,z],axis=-1).reshape(-1,3)+base
        col=np.repeat([rgb(c) for c in [0x33232b,0x9f734e,0xbc8953,0x534242,0x503b3e,0xb79361,0x8c6145,0x36242d]],len(x),axis=0)
        ix=strip(len(z),len(x));ix=ix[np.ptp(ix%len(x),axis=1)==1]
        s.add(p,ix,gradient(p),col,1)
        bead([0,.248,.305],[.138,.134,.095],[0x342733,0x88674c],25,12)
        bead([0,.248,.371],[.115,.115,.061],[0x96592c,0xf9c05c],23,11)
        bead([0,.248,.407],[.092,.092,.038],[0xffca5b,0xffed9c],20,10,True)
    elif kind==3:
        lathe([(.31,.165,.235,0,.018,0),(.342,.237,.30,0,.018,1),(.396,.24,.29,0,.018,1),
               (.433,.22,.265,0,.018,0),(.441,.218,.253,0,.018,2),(.516,.211,.22,.009,.019,3),
               (.591,.162,.157,.031,.011,4),(.629,.111,.098,.057,.0,3),(.647,.01,.01,.083,-.008,3)],
              [0xa6c0c6,0xfff2dd,0x4c7da2,0x6691bf,0x7cade1],segs=36)
        bead([.089,.677,-.009],[.087,.088,.087],[0xabc6cb,0xfff8ef],18,11)
    elif kind==4:
        lathe([(.353,.146,.166,0,0,0),(.39,.394,.36,0,0,0),(.397,.438,.395,0,0,1),
               (.41,.439,.398,0,0,2),(.421,.428,.389,0,0,1),(.43,.252,.237,0,0,3),(.412,.198,.206,0,0,3)],
               [0x322742,0x513662,0xd59b45,0x785794],True,70)
        lathe([(.372,.211,.231,0,0,0),(.451,.234,.23,0,0,0),(.462,.241,.239,0,0,1),
               (.527,.211,.216,0,0,2),(.537,.191,.191,0,0,1),(.731,.122,.125,-.034,.02,3),
               (.832,.086,.091,-.01,.021,4),(.875,.063,.067,.049,.035,4),
               (.883,.049,.049,.12,.057,3),(.839,.009,.012,.208,.069,0)],
               [0x3b305d,0xc98736,0xffcc6c,0x5d4483,0x785597])
        bead([0,.493,.236],[.051,.058,.029],[0x296876,0x67ddd4],17,9)
        bead([.208,.826,.07],[.045,.045,.045],[0xe49333,0xffda66],13,9,True)
    else:
        def points(a,row,x,y,z):
            if row in (4,5,6,7):
                y=y+.129*((np.cos(a*6.)+1.)*.5)**2
            return x,y,z
        lathe([(.347,.176,.19,0,.047,0),(.37,.218,.22,0,.047,0),(.401,.224,.229,0,.047,2),
              (.434,.213,.218,0,.047,1),(.468,.229,.233,0,.047,1),(.483,.236,.24,0,.047,2),
              (.481,.208,.213,0,.047,3),(.459,.196,.21,0,.047,0),(.356,.171,.176,0,.047,0)],
              [0x974620,0xe69925,0xffdf68,0xa56529],segs=60,shape=points)
        for i in range(6):
            a=math.pi*i/3.
            bead([.23*math.sin(a),.615,.047+.233*math.cos(a)],[.028]*3,[0xffc24c,0xffed9a],10,6)
        bead([0,.484,.282],[.032,.041,.018],[0x812532,0xeb6650],12,9)


def encode(packet,body_count,groups):
    v,f,n,c,w,fx,m=[packet[k] for k in ['v','f','n','c','w','fx','m']]
    count=len(v)
    data=np.zeros(count,dtype=np.dtype([
        ('v','<3f4'),('n','i1',4),('c','u1',4),('w','u1',8),('m','<i2',2)]))
    assert data.itemsize==32
    data['v']=v;data['n'][:,:3]=np.rint(n*127)
    data['c'][:,:3]=c;data['c'][:,3]=fx
    data['w']=weights8(w)
    assert abs(m).max(initial=0)<.5
    data['m']=np.rint(m*32767)
    header=struct.pack('<7I',0x3255414d,count,f.size,*body_count,len(groups),26)\
           +np.array(groups,dtype='<u4').tobytes()
    payload=header+data.tobytes()+f.astype('<u2').tobytes()
    return struct.pack('<I',zlib.crc32(payload))+payload

def bake(body,low=False):
    build=Skin(body,low)
    build.face()
    groups=[]
    def extent():
        groups.append((sum(len(v) for v,*_ in build.items),sum(item[1].size for item in build.items)))
    extent()
    charm(build)
    extent()
    for i in range(6):
        garment(build,i)
        extent()
    for i in range(6):
        bonnet(build,i)
        extent()
    return build.finish(),groups

if __name__=='__main__':
    directory=Path(sys.argv[1]) if len(sys.argv)>1 else Path('models')
    directory.mkdir(exist_ok=True,parents=True)
    cache='--cache' in sys.argv
    if not cache: mesh=build_mesh()
    for target,name in [(18600,'siam'),(8500,'siam_lite')]:
        if cache:
            a=np.load('draft%d.npz'%target)
            base=tuple(a[k] for k in 'vfn')
        else:base=retopo(mesh,target)
        packet,collar=bake(base,target<9000)
        output=encode(packet,(len(base[0]),len(base[1])*3),collar)
        if cache:np.save(name+'_groups.npy',np.array(collar))
        print(name,len(output),'bytes',len(packet['v']),'verts',len(packet['f']),'tris')
        if cache:np.savez(name+'.npz',**packet)
        (directory/(name+'.rxm')).write_bytes(output)

