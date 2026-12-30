"""Pack Ogg Opus at byte boundaries. Slots without a recording use zero length."""
import struct,hashlib,json,random
from pathlib import Path
def digest(text):return hashlib.sha256(text.encode('utf8')).hexdigest()[:22]
def blob(word):return Path('speech')/(digest(word)+'.ogg')
def pack(target,slots):
    # 20 bytes, followed by a little endian offset array with a sentinel.
    prefix=struct.pack('<4sIIII',b'RXV1',len(slots),sum(x!=None for x in slots),24+len(slots)*4,0)
    n=0;offset=[0]
    with Path(target).open('wb')as out:
        out.write(prefix);out.write(bytes(4*(len(slots)+1)))
        for f in slots:
            if f is not None:
                data=f.read_bytes()
                assert data[:4]==b'OggS' and b'OpusHead'in data[:64] and 250<=len(data)<150000
                out.write(data);n+=len(data)
            offset.append(n)
        out.seek(20);out.write(struct.pack('<%dI'%len(offset),*offset))
    return hashlib.sha256(Path(target).read_bytes()).hexdigest()
def sample(dest):
    r=random.Random("daily")
    import soundfile as sf
    data=json.loads(Path("data/tatoeba.json").read_text())
    files=[];dur=[];lines=[]
    for i in r.sample(range(13000),60):
        text=data[i][1]
        f=blob(text)
        if not f.exists():continue
        files.append(f)
        dur.append(round(sf.info(str(f)).duration*1000))
        lines.append([text,dur[-1]])
        if len(files)==24:break
    files.insert(4,None);dur.insert(4,0)
    print(pack(dest,files),dur,lines[:2])

