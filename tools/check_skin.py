"""Run after the opt-in pose sample in SiameseTest (see README). Checks
non-neighbour transverse intersections in the actual packed skin. This does
not claim coverage of every game state or check coplanar contacts."""
import concurrent.futures
import ctypes as C
from pathlib import Path
import struct, subprocess, sys, tempfile, zlib
import numpy as np

ROOT=Path(__file__).resolve().parents[1]
POSE=ROOT/'app/build/reports/siamese'
GARDEN=ROOT/'app/src/main/assets/garden'

def verify(mesh,probe):
    data=(GARDEN/mesh).read_bytes()
    crc,magic,count,n,num,indices,groups,joints=struct.unpack_from('<8I',data)
    assert crc==zlib.crc32(data[4:]) and magic==0x3255414d
    poses=np.fromfile(POSE/'poses.bin',dtype='<f4').reshape(-1,joints,4,4)
    tags=(POSE/'poses.txt').read_text().splitlines()
    assert len(tags)==len(poses)>0
    start=32+groups*8
    ids=np.ndarray((num,4),np.uint8,buffer=data,offset=start+20,strides=(32,1))
    weights=np.ndarray((num,4),np.uint8,buffer=data,offset=start+24,strides=(32,1)).astype('f4')/255.
    points=np.ndarray((num,3),'<f4',buffer=data,offset=start,strides=(32,4))
    faces=np.frombuffer(data,'<u2',offset=start+count*32,count=indices).astype('i4').reshape(-1,3)
    def crossing(p):
        v=np.ascontiguousarray(p,dtype='f8')
        return probe(v.ctypes.data,faces.ctypes.data,len(faces),None,0)
    assert not crossing(points)
    def run(pose):
        matrices=np.sum(pose[ids]*weights[:,:,None,None],axis=1)
        p=np.einsum('ni,nij->nj',points,matrices[:,:3,:3])+matrices[:,3,:3]
        return crossing(p)
    with concurrent.futures.ThreadPoolExecutor(4) as workers:
        issues=[(tag,hits) for tag,hits in zip(tags,workers.map(run,poses)) if hits]
    print(mesh,'faces',len(faces),'frames',len(poses),'crossed frames',len(issues),'hits',sum(x for _,x in issues),flush=True)
    assert not issues,issues[:10]

if __name__=='__main__':
    with tempfile.TemporaryDirectory() as directory:
        lib=Path(directory)/('contact.dylib' if sys.platform=='darwin' else 'contact.so')
        subprocess.run(['c++','-std=c++17','-O3','-dynamiclib' if sys.platform=='darwin' else '-shared','-fPIC',str(ROOT/'tools/contact.cpp'),'-o',str(lib)],check=True)
        f=C.CDLL(str(lib)).inspect
        f.argtypes=[C.c_void_p,C.c_void_p,C.c_int,C.c_void_p,C.c_int]
        f.restype=C.c_int
        # Positive control. Require the probe to reject two crossed faces.
        v=np.array([[0,0,0],[1,0,0],[0,1,0],[.1,.1,1],[.1,.1,-1],[1,1,-1]],'f8')
        ix=np.arange(6,dtype='i4')
        assert f(v.ctypes.data,ix.ctypes.data,2,None,0)==1
        for mesh in ('siam.rxm','siam_lite.rxm'):verify(mesh,f)
