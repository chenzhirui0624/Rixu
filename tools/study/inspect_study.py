"""Read back only the packed bytes, in the same units as the Android reader."""
import sys,struct,os,json,zlib
from pathlib import Path
def read_study(path):
    raw=Path(path).read_bytes()
    magic,jlen,n,page,ptrs=struct.unpack_from('<5I',raw)
    assert magic==0x31535852 and 1<=page<=50 and ptrs==(n+page-1)//page+1
    groups=json.loads(raw[20:20+jlen]);start=20+jlen+ptrs*4
    offsets=struct.unpack_from('<%dI'%ptrs,raw,20+jlen)
    assert offsets[0]==0 and start+offsets[-1]==len(raw)
    rows=[]
    for i,(p,q) in enumerate(zip(offsets,offsets[1:])):
        assert q>p
        word=zlib.decompress(raw[start+p:start+q])
        assert 1<len(word)<1800000
        block=json.loads(word)
        assert len(block)==min(n-i*page,page)
        rows.extend(block)
    assert n==len(rows)
    x=0
    for g in groups:
        assert g['start']==x
        x+=g['count']
    assert x==n
    return groups,rows
def walk(path):
    groups,rows=read_study(path)
    for g in groups:yield g,rows[g['start']:g['start']+g['count']]
