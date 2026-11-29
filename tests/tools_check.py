"""AI टूल्स का मिलान: Ai.kt की घोषणा, index.html के case और लेबल, और ai-tools/ के README। चलाओ: python3 tests/tools_check.py"""
import os,re,json,sys
H=os.path.dirname(os.path.abspath(__file__));R=os.path.join(H,'..')
ai=open(os.path.join(R,'app/src/main/java/app/learnvault/Ai.kt'),encoding='utf-8').read()
js=open(os.path.join(R,'app/src/main/assets/index.html'),encoding='utf-8').read()
decl=json.loads(re.search(r'LIVE_TOOLS = """(.*?)"""',ai,re.S).group(1))
names=[x['name'] for x in decl]
bad=[]
def f(m): bad.append(m);print('FAIL',m)
if len(set(names))!=len(names): f('घोषणा में दोहराया नाम')
if '$' in re.search(r'LIVE_TOOLS = """(.*?)"""',ai,re.S).group(1): f('LIVE_TOOLS में $ है (Kotlin में गड़बड़ करेगा)')
run=js[js.index('function lvRunTool'):js.index('const LVT=')]
lvt=js[js.index('const LVT='):js.index('\n',js.index('const LVT='))]
for n in names:
    if "case '%s'"%n not in run: f('%s: index.html में case नहीं'%n)
    if n+':' not in lvt: f('%s: LVT में स्क्रीन-लेबल नहीं'%n)
    if not os.path.exists(os.path.join(R,'ai-tools',n,'README.md')): f('%s: ai-tools में README नहीं'%n)
    d=[x for x in decl if x['name']==n][0]
    props=d['parameters'].get('properties',{})
    for q in d['parameters'].get('required',[]):
        if q not in props: f('%s: required %s properties में नहीं'%(n,q))
    rd=open(os.path.join(R,'ai-tools',n,'README.md'),encoding='utf-8').read() if os.path.exists(os.path.join(R,'ai-tools',n,'README.md')) else ''
    for p in props:
        if '`%s`'%p not in rd: f('%s: README में पैरामीटर %s का ज़िक्र नहीं'%(n,p))
for d in os.listdir(os.path.join(R,'ai-tools')):
    if os.path.isdir(os.path.join(R,'ai-tools',d)) and d not in names: f('README है पर टूल नहीं: '+d)
for n in ['LVALARM','LVDUP','lvIsStop','lvIsDup']:
    if n not in js: f(n+' नहीं मिला')
print('%d टूल जाँचे, %d समस्या'%(len(names),len(bad)));sys.exit(1 if bad else 0)
