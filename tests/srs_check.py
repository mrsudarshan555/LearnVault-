"""Revise के याद दिलाने के शेड्यूलर की जाँच (FSRS जैसा)। चलाओ: python3 tests/srs_check.py"""
import os,sys,json
from playwright.sync_api import sync_playwright
URL='file://'+os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','app','src','main','assets','index.html'))
STUB="window.Android=new Proxy({},{get:(t,k)=>(...a)=>{k=String(k);if(/^(has|is)/.test(k))return true;if(/Needs$/.test(k))return '[]';return 'ok'}});"
SEED="localStorage.setItem('lv',JSON.stringify({ob:true,goal:'UPSC',auth:true,prof:{name:'Ravi'},notes:[{id:'n1',title:'Polity',t:Date.now(),body:'x'.repeat(200)}]}));"
bad=0
def chk(c,m):
    global bad
    print('ok  ' if c else 'FAIL',m)
    if not c: bad+=1
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page();errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.add_init_script(STUB+SEED);pg.goto(URL);pg.wait_for_timeout(400)
    ev=lambda js:pg.evaluate(js)
    D=864e5
    # 1 पहली बार सही: अंतराल बढ़ता है; ग़लत: कल
    r=ev("fsNext({n:0},3,0)");chk(2<=r['due']/D<=3 and r['s']>2,'first answer right: about 2 days %s'%r)
    r=ev("fsNext({n:0},1,0)");chk(abs(r['due']/D-1)<1e-9,'first answer wrong: tomorrow %s'%r)
    # 2 सही जवाब देते रहो: अंतराल बढ़ते हैं, 365 से ऊपर नहीं
    q={'n':1};t=0;gaps=[]
    q.update(ev("fsNext({n:0},3,0)"));q['n']=1;q['last']=0
    for i in range(12):
        t=q['due'];f=ev("fsNext(%s,3,%s)"%(json.dumps(q),t));gaps.append(round((f['due']-t)/D,1));q.update(f);q['last']=t;q['n']+=1
    chk(all(gaps[i]<=gaps[i+1] for i in range(len(gaps)-1)) and gaps[-1]<=365 and gaps[3]>gaps[0],'gaps grow and stop at 365: %s'%gaps)
    # 3 देर से सही जवाब देने पर अंतराल, समय पर देने से ज़्यादा
    base={'s':10,'d':5,'n':3,'last':0}
    on=ev("fsNext(%s,3,%s)"%(json.dumps(base),10*D));late=ev("fsNext(%s,3,%s)"%(json.dumps(base),40*D))
    chk(late['s']>on['s'],'a late right answer earns a bigger stability (%.1f > %.1f)'%(late['s'],on['s']))
    # 4 भूलने पर स्थिरता घटती है, कठिनाई बढ़ती है
    f=ev("fsNext(%s,1,%s)"%(json.dumps(base),10*D));chk(f['s']<base['s'] and f['d']>base['d'] and abs(f['due']-10*D-D)<1,'forgetting lowers s, raises d, due tomorrow %s'%f)
    # 5 बार-बार भूला हुआ सवाल, आसान सवाल से कम अंतराल पाता है
    hard={'s':10,'d':9,'n':3,'last':0};easy={'s':10,'d':2,'n':3,'last':0}
    a=ev("fsNext(%s,3,%s)"%(json.dumps(hard),10*D));e=ev("fsNext(%s,3,%s)"%(json.dumps(easy),10*D));chk(a['s']<e['s'],'harder question grows slower (%.1f < %.1f)'%(a['s'],e['s']))
    # 6 पुराने सवाल (सिर्फ़ st और due) बिना टूटे नए में बदलते हैं
    f=ev("fsNext({n:4,st:3,due:0},3,%d)"%(20*D));chk(f['s']>14 and f['d']>0 and f['due']>20*D,'old question (stage 3) moves over %s'%f)
    # 7 असली सेशन: rrecord पूरा चलता है
    ev("S.q['n1']={t:'Polity',k:'note',qs:[{q:'q1',o:['a','b','c','d'],a:0,e:'',st:0,n:0,due:0},{q:'q2',o:['a','b','c','d'],a:1,e:'',st:2,n:2,due:0}]};save();")
    ev("RV={queue:[{id:'n1',i:0},{id:'n1',i:1}],i:0,right:0,wrong:0};rrecord(true);RV.i=1;rrecord(false)")
    q=ev("S.q['n1'].qs");chk(q[0]['s']>0 and q[0]['due']>0 and q[0]['n']==1 and q[0]['st']==1,'rrecord right: s,d,due,last saved %s'%json.dumps(q[0]))
    chk(q[1]['st']==0 and q[1]['s']>0 and q[1]['s']<=1.01*14+1 and abs(q[1]['due']-q[1]['last']-D)<5,'rrecord wrong: stage 0, due tomorrow %s'%json.dumps(q[1]))
    chk(ev("RV.queue.length")==3,'wrong answer is asked again in the same session')
    chk(errs==[],'no JS errors %s'%errs)
    b.close()
print('bad',bad);sys.exit(1 if bad else 0)
