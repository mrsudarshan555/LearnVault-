"""Phase 7 ki nayi cheezein: auto tags, memory se weak-first revise, PDF 'Next step', daily-summary memory line.
Chalao: python3 tests/phase7_check.py"""
import os, sys, json
from playwright.sync_api import sync_playwright
URL = 'file://' + os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'assets', 'index.html'))
STUB = "window.Android=new Proxy({},{get:(t,k)=>(...a)=>{k=String(k);if(/^(has|is)/.test(k))return true;if(/Needs$/.test(k))return '[]';if(k==='getDailySummary')return JSON.stringify({target:60});return 'ok'}});"
SEED = """localStorage.setItem('lv',JSON.stringify({ob:true,goal:'Hacking',auth:true,
 notes:[{id:'n1',title:'Nmap basics',t:Date.now(),body:'nmap is a tool. A command scans a lab host.'},
        {id:'n2',title:'Polity',t:Date.now(),body:'The Constitution is the supreme law.'}],
 q:{n1:{t:'Nmap basics',k:'note',qs:[{q:'q1',o:['a','b','c','d'],a:0,e:'',st:0,n:3,w:3,due:0}]},
    n2:{t:'Polity',k:'note',qs:[{q:'q2',o:['a','b','c','d'],a:1,e:'',st:3,n:1,w:0,due:0}]}},
 qlog:[],prof:{name:'Ravi'},cfg:{lang:'English',fgoal:60}}));
localStorage.setItem('lvmem',JSON.stringify({v:1,items:[{id:'m1',text:'Loves hacking and commands',kind:'like',by:'user',src:'chat',t:Date.now(),exp:0}]}));"""
bad = 0
def chk(c, m):
    global bad
    print('ok  ' if c else 'FAIL', m)
    if not c: bad += 1
with sync_playwright() as p:
    b = p.chromium.launch(); pg = b.new_page(); errs = []
    pg.on('pageerror', lambda e: errs.append(str(e)))
    pg.add_init_script(STUB + SEED); pg.goto(URL); pg.wait_for_timeout(500)
    ev = lambda js: pg.evaluate(js)
    chk('hacking' in ev("autoTags('learn nmap and kali in the lab')"), 'auto tags find hacking from a note')
    chk(ev("(function(){const n={title:'Python code',body:'A function returns a value.'};autoTagNote(n);return tagsOf(n).indexOf('coding')>=0})()"), 'a new note gets a coding tag automatically')
    blk = ev("JSON.stringify(buildDoc([{id:'i1',title:'X',summary:'S',points:[],tags:[],todo:['Run one nmap command in your own lab.']}],[],'X').blocks)")
    chk('Next step' in blk and 'Run one nmap' in blk, 'PDF has a Next step section')
    s = ev("lvSumData()")
    chk('note' in (s.get('memory_line') or '').lower(), 'daily summary has a memory line: %s' % s.get('memory_line'))
    order = ev("dueList().map(function(r){return r.id})")
    chk(order and order[0] == 'n1', 'Revise asks the memory-weak / favourite topic first: %s' % order)
    chk(ev("memWeak()[0] && memWeak()[0].id==='n1'"), 'memory-weak topic appears in memWeak')
    chk(errs == [], 'no JS errors %s' % errs)
    b.close()
print('bad', bad); sys.exit(1 if bad else 0)
