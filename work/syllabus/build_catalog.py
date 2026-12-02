"""Extract the curriculum tables, not the later course-description repetitions."""
from pathlib import Path
import re, json, hashlib
root=Path(__file__).parent
catalog=[]
sources=json.loads((root/'sources.json').read_text(encoding='utf-8-sig'))
code=re.compile(r'(?:23|25)\s*-\s*\d\s*\d\s*\d\s*-\s*0\s*[1-8]\s*\d\s*\d[AB]?')
for file in sorted(root.glob('20*.txt')):
 if 'Artificial' in file.name: continue # index says 2025; document says 2026
 scheme,dept=file.stem.split('-',1); dept=dept.replace('-',' ')
 pages=re.split(r'PAGE \d+\n',file.read_text(encoding='utf-8'))[1:]
 courses={}
 for page,t in enumerate(pages,1):
  if re.search(r'Course Outcomes?\s*:?|Course Objectives?\s*:',t,re.I): break
  t=t.replace("23200-0101B", "23-200-0101B") # IT table missing separator; detailed course header confirms code
  matches=list(code.finditer(t))
  for i,m in enumerate(matches):
   raw=t[m.end():matches[i+1].start() if i+1<len(matches) else len(t)]
   if re.match(r'\s*(?:to\b|[-–]\s*0\d|,)',raw): continue
   raw=re.sub(r'^\s*(?:\*+|#+|\(IE\)|:)+','',raw).strip()
   # Titles end at category, numeric columns, or a following table heading.
   name=re.split(r'\b(?:BSC|ESC|PCC|PEC|OEC|EEC|HSMC|MC)\b|\s+\d+\s+(?:\d+|-)\s|\n\s*(?:TOTAL|Minor|Honou?rs|Code No|SEMESTER|\*|#|List of|PROFESSIONAL|OPEN ELECTIVE)',raw,1,flags=re.I)[0]
   name=re.sub(r'(?<=[a-z])-\s+(?=[a-z])','',name)
   name=' '.join(name.split()).strip(' :*#')
   if not re.search('[A-Za-z]',name): continue
   if not name or len(name)>140 or re.search(r'\b(?:Code No|students|shall|to 0|Professional Elective|Open Elective)\b',name,re.I): continue
   normalized=re.sub(r'\s','',m.group()); semester=int(normalized.split('-')[2][1])
   before=t[:m.start()]
   headings=list(re.finditer(r'SEMESTER\s+[IVX]+|(?:Minor|Honou?rs)[^\n]*|List of[^\n]*(?:Minor|Honou?rs)|(?:PROFESSIONAL|OPEN)\s+ELECTIVE[^\n]*',before,re.I))
   heading=headings[-1].group().lower() if headings else ''
   kind='Minor' if 'minor' in heading else 'Honours' if re.search('honou?rs',heading) else 'Elective' if 'elective' in heading else 'Core'
   if kind=='Elective' and re.search(r'\b(?:BSC|ESC|PCC|EEC|HSMC|MC)\b',raw): kind='Core'
   if re.search(r'internship|viva|MOOC',name,re.I) and kind=='Core': kind='Other / MOOC'
   # Keep first occurrence in the scheme table; later summary lists repeat codes.
   courses.setdefault(normalized,dict(code=normalized,name=name,semester=str(semester),kind=kind,page=page))
 source=next(s['url'] for s in sources if s['scheme']==scheme and dept.lower() in s['title'].lower())
 catalog.append(dict(scheme=scheme,department=dept,source=source,sha256=hashlib.sha256(file.with_suffix('.pdf').read_bytes()).hexdigest(),courses=list(courses.values())))
out=root.parent/'android/app/src/main/assets/syllabus.json';out.parent.mkdir(parents=True,exist_ok=True)
out.write_text(json.dumps(catalog,ensure_ascii=False,indent=2),encoding='utf-8')
for c in catalog:
 print(c['scheme'],c['department'],[sum(x['semester']==str(s) for x in c['courses']) for s in range(1,9)])
with (root/'catalog-review.txt').open('w',encoding='utf-8') as f:
 for c in catalog:
  f.write('\n'+c['scheme']+' '+c['department']+'\n')
  for x in c['courses']: f.write(f"{x['code']} | {x['kind']} | {x['name']}\n")
