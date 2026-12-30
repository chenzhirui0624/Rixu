"""Check spoken content and timing after encoding the same lossless takes at two rates."""
import io,hashlib,sys,json
from pathlib import Path
from prove_audio import binary
import numpy as np
import soundfile as sf
def read(path):
    p=Path(path);m=json.loads((p/'voice.json').read_text())
    return m,binary(p/'talk.rxv',m['core'])
def compare(src,dst):
    original,a=read(src)
    new,b=read(dst)
    assert {k:v for k,v in original.items()if k!='core'}=={k:v for k,v in new.items()if k!='core'}
    rows=json.loads(Path('report/voices.json').read_text())
    assert len(a)==len(b)==len(rows)
    values=[];preserved=0
    for i,(x,y,row)in enumerate(zip(a,b,rows)):
        assert bool(x)==bool(y)
        if not x:continue
        if row[3]:
            assert x==y;preserved+=1;continue
        u,r=sf.read(io.BytesIO(x),dtype='float32')
        v,s=sf.read(io.BytesIO(y),dtype='float32')
        assert u.shape==v.shape and r==s
        corr=np.sum(u*v)/(np.sqrt(np.sum(u*u)*np.sum(v*v)))
        if corr<.82:print('inspect',i,row[2],float(corr),flush=True)
        values.append(float(corr))
    print('community',len(values),'same dialogue',preserved,'correlation quantiles',np.quantile(values,[0,.01,.25,.5,1]))
    assert len(values)==9000 and preserved==1000 and np.median(values)>.90 and min(values)>.72
if __name__=='__main__':compare(*sys.argv[1:])

