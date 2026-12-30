"""Source conversations are original work for 日序. These are mock workplace situations."""
from forge import *
import re
def keytext(text):return re.sub('[^a-z]','',text.casefold())
def prosets():
    seen={}
    for f in sorted((HOME/"office").glob("[0-9][0-9]-*.txt")):
        raw=f.read_text().strip()
        num,subject=f.stem.split('-',1)
        assert raw.startswith("# ")
        for i,s in enumerate(raw[2:].split("\n# ")):
            lines=[v for v in s.strip().splitlines()if v.strip()]
            title,people,goal=lines[0].split('|')
            who=people.split('/')
            assert len(who)==2 and len(lines)==11 and len(title)<=26,(f.name,title,len(lines))
            entries=[]
            for j,v in enumerate(lines[1:]):
                t=v.split('|')
                assert len(t)in(2,3)and all(p and p==p.strip()for p in t),(title,v)
                en,zh=t[:2]
                tip=t[2]if len(t)>2 else ""
                assert re.fullmatch(r"[A-Z][A-Za-z ',.!?\-]+[.!?]",en) and 3<=len(en.split())<=25 and "  " not in en and len(en)<155,(title,en)
                assert zh.endswith(('！','。','？','”')) and re.search('[一-龥]',zh),(title,zh)
                k=keytext(en)
                assert k not in seen,(seen.get(k),title,en)
                seen[k]=title
                label=chr(65+j%2)+' · '+who[j%2]
                entries.append([subject,en,zh,label+("\n"+tip if tip else ""),j%2])
            yield f'job{num}{i+1:02}',subject,title,goal,entries
def export(out):
    jobs=list(prosets())
    self=[item for job in jobs for item in job[-1]]
    print("Workplace",len(jobs),"dialogs,",len(self),"unique items,",sum(len(t[1].split()) for t in self),"English words")
    Path(out).write_text(json.dumps(self,ensure_ascii=False))
if __name__=='__main__':export(sys.argv[1])
