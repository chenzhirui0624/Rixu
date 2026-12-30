"""Re-encode only the embedded community clips from PCM to leave room for the offline PDF reader.
No lossy source is transcoded. The 1,000 dialogue clips and the separate pack are preserved.
Run after pack_talk.py, from the same directory.
"""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from voices import digest,pack
import hashlib,json,sys,os,subprocess
import imageio_ffmpeg
import soundfile as sf

BITRATE=16800
CLIPS=Path('pcm-%d'%BITRATE)
def build(source,out):
    rows=json.loads(Path('report/voices.json').read_text())
    layout=json.loads(Path('report/voice-layout.json').read_text())
    meta=json.loads((source/'voice.json').read_text())
    assert len(rows)==len(layout)==meta['slots']
    assert layout.count("C")==10000==meta['built'] and layout.count("E")==meta['added']
    assert hashlib.sha256(Path("packed/Rixu-Speech-1.rxv").read_bytes()).hexdigest()==meta['sha']
    CLIPS.mkdir(exist_ok=True)
    ffmpeg=imageio_ffmpeg.get_ffmpeg_exe()
    def encode(item):
        loc,(group,en,k,org,who)=item
        assert k==digest(en)
        if loc=='E':return None
        if org:return Path('speechPro')/(k+'.ogg')
        input=Path('speech')/(k+'.flac')
        target=CLIPS/(k+'.ogg')
        if not target.exists():
            data,rate=sf.read(input,dtype='float32')
            assert len(data)==sf.info(input).frames
            audio=subprocess.run([ffmpeg,'-v','error','-xerror','-f','f32le','-ar',str(rate),'-ac','1','-i','pipe:0','-c:a','libopus',
                    '-b:a',str(BITRATE),'-vbr','constrained','-application','voip','-frame_duration','40',
                    '-fflags','+bitexact','-map_metadata','-1','-f','ogg','pipe:1'],input=data.astype('<f4').tobytes(),stdout=subprocess.PIPE,check=True).stdout
            pending=target.with_suffix('.pending')
            pending.write_bytes(audio)
            assert abs(sf.info(input).duration-sf.info(pending).duration)<.02
            pending.replace(target)
        return target
    with ThreadPoolExecutor(int(os.environ.get('RX_WORKERS','4')))as p:
        slots=list(p.map(encode,zip(layout,rows)))
    out.mkdir(exist_ok=True)
    result=out/'talk.rxv'
    meta['core']=pack(result,slots)
    print(result.stat().st_size,meta)
    (out/'voice.json').write_text(json.dumps(meta,separators=(',',':')))
if __name__=='__main__':build(Path(sys.argv[1]),Path(sys.argv[2]))

