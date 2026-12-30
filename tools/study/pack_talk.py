"""Make a phone bundle and a complementary optional pack. Non-release pilots may be incomplete."""
from voices import pack,digest
from pathlib import Path
import hashlib,sys,json,re
from collections import Counter
def sha(path):
    with Path(path).open("rb")as f:return hashlib.file_digest(f,'sha256').hexdigest()
def prepare(target,limit,partial=False):
    limit=int(limit)
    rows=json.loads(Path('report/voices.json').read_text())
    locations={1:Path('speechPro'),0:Path('speech')}
    avail={x:{f.stem:f.stat().st_size for f in d.glob('*.ogg')}for x,d in locations.items()}
    core=[None]*len(rows);extra=core.copy();loss=[]
    groups={};seen=Counter()
    everyday=re.compile(r"\b(?:sales|position|job|interview|prepare|business|computer|app|phone|office|task|schedule|time|market|money|email|work|appointment|company|product|customer|team|meeting|change|problem|project|help|career|progress|company|travel|airport|restaurant|bank|train|flight|hotel|agree|send|file|book|speak|english|write|read|study|salary|manager|service|notice|learn|plan|school|future|job|attention|price|store|return|service|shop|month|where|when|let's|idea|right|morning|thanks|please|help|report|happy|sorry|finish|later)\b",re.I)
    for i,(chapter,en,slot,desk,role)in enumerate(rows):
        assert digest(en)==slot
        seen[chapter]+=1
        if slot not in avail[desk]:
            loss.append(i)
        else:
            extra[i]=locations[desk]/(slot+'.ogg')
        groups.setdefault(chapter,[]).append(i)
    if loss and not partial:raise ValueError(f'Missing recordings: {len(loss)}. First slots {loss[:30]}')
    # Keep complete sets of ten. Use all workplace dialogues, introductory sets across
    # the 19 community categories, and some longer groups rich in useful everyday words.
    used=24+4*len(rows)
    choices=[]
    for chapter,ids in groups.items():
        pro=bool(rows[ids[0]][3])
        for j in range(0,len(ids),10):
            packet=ids[j:j+10]
            if len(packet)<10 or any(extra[k]is None for k in packet):continue
            size=sum(avail[rows[k][3]][rows[k][2]]for k in packet)
            value=sum(bool(everyday.search(rows[k][1]))for k in packet)/10
            fraction=j/len(ids)
            rank=-10 if pro or j<60 else .35*(size/42000)+.65*(.65*fraction+.30*j/1700)-value*.45
            choices.append((chapter,packet,size,rank,value,fraction))
    ordered=sorted(choices,key=lambda t:t[3])
    longest=sorted([x for x in choices if x[5]>.6 and not x[0].startswith("job")],key=lambda t:-(t[4]+t[5]*.06))
    for n in range(64,-1,-1):
        special={t[1][0] for t in longest[:n]}
        order=sorted(ordered,key=lambda t: 0 if t[1][0]in special else 1)
        chosen=order[:1000]
        if sum(t[2]for t in chosen)+used<=limit:break
    else:
        chosen=sorted(choices,key=lambda t:0 if t[0].startswith("job")else t[2])[:1000]
    for chapter,packet,size,*_ in chosen:
        if used+size>limit:
            assert partial and not chapter.startswith("job")
            continue
        used+=size
        for i in packet:
            core[i],extra[i]=extra[i],None
    assert partial or sum(bool(x)for x in core)==10000
    print("voice items",len(rows),"embedded",sum(bool(x)for x in core),"bytes",used,"optional",sum(bool(x)for x in extra),"missing",len(loss))
    out=Path(target);out.mkdir(exist_ok=True)
    base=out/'talk.rxv'
    ext=Path("packed")/'Rixu-Speech-1.rxv'
    meta={"version":1,"slots":len(rows),"built":sum(bool(x)for x in core),"added":sum(bool(x)for x in extra),
        "core":pack(base,core),"sha":pack(ext,extra),"bytes":ext.stat().st_size}
    assert used==base.stat().st_size
    print('pack',meta)
    (out/'voice.json').write_text(json.dumps(meta,separators=(',',':')))
    Path('report/voice-layout.json').write_text(json.dumps("".join('C' if x else 'E' if y else '-'for x,y in zip(core,extra))))
    Path('report/voice-layout.csv').write_text('group,built,optional,waiting\n'+'\n'.join(f'{tag},'+','.join(str(sum(x is not None for x,r in zip(data,rows) if r[0]==tag)) for data in (core,extra))+','+str(sum(rows[i][0]==tag for i in loss)) for tag in seen))
if __name__=='__main__':prepare(sys.argv[1],sys.argv[2],'--pilot'in sys.argv)
