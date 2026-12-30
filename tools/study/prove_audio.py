"""Read both production packs and check their relationship to the signed study corpus.
Run in the study builder's scratch folder. Requires soundfile, numpy, opencc-python-reimplemented.
"""
from pathlib import Path
from zipfile import ZipFile
from inspect_study import walk
from voices import digest
from workplace import prosets
from collections import Counter,defaultdict
import argparse,hashlib,json,gzip,csv,re,struct,io,sys
import soundfile as sf, numpy as np
def binary(path,expected=None):
    data=path.read_bytes()
    if expected:assert hashlib.sha256(data).hexdigest()==expected,path
    magic,slots,n,offset,flag=struct.unpack_from('<4sIIII',data)
    assert magic==b'RXV1' and flag==0 and offset==slots*4+24
    off=struct.unpack_from('<%dI'%(slots+1),data,20)
    assert off[0]==0 and off[-1]+offset==len(data)
    assert all(0<=y-x<=150000 for x,y in zip(off,off[1:]))
    assert n==sum(a!=b for a,b in zip(off,off[1:]))
    return [memoryview(data)[offset+x:offset+y] for x,y in zip(off,off[1:])]
def clip_seconds(sound):
    assert bytes(sound[:4])==b'OggS' and b'OpusHead' in bytes(sound[:64])
    with sf.SoundFile(io.BytesIO(sound))as f:
        assert f.format=='OGG' and f.subtype=='OPUS' and f.channels==1
        y=f.read(dtype='float32')
        assert len(y)==len(f) and np.isfinite(y).all()
        duration=len(y)/f.samplerate
        assert .40<duration<19 and np.abs(y).max()>.09
        return duration
def src():
    a=Path('ingest/cmn.zip')
    assert hashlib.sha256(a.read_bytes()).hexdigest()=='d606361aa7312dcdfb15ef4fc51cb1e7ed8bc2dc608a7b192626cd36e8403106'
    people={}
    for line in ZipFile(a).read('cmn.txt').decode().splitlines():
        en,zh,authors=line.strip().split('\t')
        assert authors.startswith("CC-BY 2.0 (France) Attribution: tatoeba.org ")
        by=authors.split('tatoeba.org ',1)[-1]
        people[by]=en,zh
    return people
def fields(by):
    pieces=re.fullmatch(r'#(\d+) \((.+?)\) & #(\d+) \((.+?)\)',by).groups()
    assert all(v and v[0]not in '+-=@' and not set(v).intersection('\t\r\n') for v in pieces),pieces
    a,b,c,d=pieces
    link="https://tatoeba.org/en/sentences/show/"
    return [a,b,link+a,c,d,link+c]
def table(path,lines):
    with path.open('w',encoding='utf-8-sig',newline='')as f:
        w=csv.writer(f,lineterminator='\n',delimiter='\t')
        w.writerow(['音频序号（从0开始）','位置','英文编号','英文署名','英文原址','中文编号','中文署名','中文原址','简体转换','许可'])
        w.writerows(lines)
def audit(asset,extra,fixture,pilot=False,compact=False):
    meta=json.loads((asset/'voice.json').read_text())
    phone=binary(asset/'talk.rxv',meta['core'])
    addon=binary(extra,meta['sha'])
    assert meta['version']==1 and meta['slots']==len(phone)==len(addon) and meta['bytes']==extra.stat().st_size
    assert sum(map(bool,phone))==meta['built'] and sum(map(bool,addon))==meta['added']
    assert [b and e for b,e in zip(phone,addon) if b and e]==[]
    if not pilot:assert all(b or e for b,e in zip(phone,addon))
    raw=src()
    from opencc import OpenCC
    zhconvert=OpenCC('t2s')
    examples=list(prosets())
    dialog={key:s for key,_,_,_,s in examples}
    credits=[];voices=[];search=gzip.decompress((asset/'sentences.rxi').read_bytes()).decode().splitlines()
    assert int(search[0])==len(search)-1==len(phone)
    license="https://creativecommons.org/licenses/by/2.0/fr/"
    ids=set();seen=set();people=set();stats=Counter();seconds=Counter();total=0
    for chapter,rows in walk(asset/'study.rxs'):
        if chapter['kind']!=2:continue
        key=chapter['key']
        for nth,(en,zh,note,by,s) in enumerate(rows):
            i=int(s)
            assert total==i and en not in seen and en.strip()==en and zh.strip()==zh and zh and en
            total+=1;seen.add(en)
            place='内置' if phone[i] else '扩展' if addon[i] else '待补'
            norm='\t'.join((en,zh,note.replace('\n','\t'))).replace('’',"'").lower()
            assert search[1+i]==norm
            h=digest(en)
            if key in dialog:
                assert chapter['unit']=='scene' and len(rows)==10 and not by and place=='内置'
                _,e,z,label,role=dialog[key][nth]
                assert (en,zh,note)==(e,z,label) and role==nth%2 and note.startswith('AB'[role]+' · ')
                org=1;stats['职场']+=1
            else:
                assert chapter['unit']=='community' and not note
                role=-1;org=0
                assert by and by[0]in 'os' and by[1:]in raw
                source,trans=raw[by[1:]]
                assert source==en and zhconvert.convert(trans)==zh and (zh!=trans)==(by[0]=='s')
                f=fields(by[1:]);people.update((f[1],f[4]))
                assert f[0]not in ids;ids.add(f[0])
                credits.append([i,place,*f,'是'if zh!=trans else '否',license])
                stats['拓展']+=1;stats['转简体']+=int(zh!=trans)
            voices.append([key,en,h,org,role])
            stats[place]+=1
            mp=phone[i]or addon[i]
            if not mp:continue
            root=Path('speechPro'if org else 'speech')
            if compact and phone[i] and not org:
                from compact_voice import CLIPS
                root=CLIPS
            assert (root/(h+'.ogg')).read_bytes()==mp,(i,en)
            seconds[place]+=clip_seconds(mp)
    print("Validated all indexes, text, attribution, sources and voice slices.",flush=True)
    assert voices==json.loads(Path('report/voices.json').read_text())
    assert total==meta['slots'] and len(dialog)*10==stats['职场']
    assert len(credits)==stats['拓展']
    table(Path("report/拓展例句署名.tsv"),credits)
    if fixture:
        labels={digest(e):(by,adapted)for _,e,z,by,adapted in json.loads(Path('data/tatoeba.json').read_text())}
        sample=binary(fixture)
        lookup={hashlib.sha256(x).digest():i for i,x in enumerate(sample) if x}
        assert len(lookup)==24 and not sample[4]
        match={}
        for f in Path('speech').glob('*.ogg'):
            if f.stem not in labels:continue
            j=lookup.get(hashlib.sha256(f.read_bytes()).digest())
            if j is None:continue
            by,changed=labels[f.stem]
            match[j]=[j,'Android 测试',*fields(by),'是'if changed else '否',license]
            clip_seconds(sample[j])
            if len(match)==24:break
        assert len(match)==24
        table(Path("report/voice-test-credits.tsv"),[match[k]for k in sorted(match)])
    result=dict(stats=stats,seconds={k:round(v,2) for k,v in seconds.items()},contributors=len(people),pilot=pilot,
                checked=total-stats["待补"],meta=meta)
    print(json.dumps(result,ensure_ascii=False))
    Path('report/voices-audited.json').write_text(json.dumps(result,ensure_ascii=False,indent=2))
if __name__=='__main__':
    p=argparse.ArgumentParser()
    p.add_argument("assets",type=Path)
    p.add_argument("--extra",type=Path,default=Path("packed/Rixu-Speech-1.rxv"))
    p.add_argument("--test",type=Path)
    p.add_argument("--pilot",action='store_true')
    p.add_argument("--compact",action="store_true")
    a=p.parse_args()
    audit(a.assets,a.extra,a.test,a.pilot,a.compact)
