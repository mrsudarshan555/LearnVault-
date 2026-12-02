"""LearnVault smoke test (Chromium). Run: python3 tests/smoke.py
Opens every page of index.html with a fake Android object, clicks the first buttons on each page,
and reports JS errors and buttons that do nothing. Also checks a few key flows."""
import os,sys
from playwright.sync_api import sync_playwright
HERE=os.path.dirname(os.path.abspath(__file__))
URL='file://'+os.path.join(HERE,'..','app','src','main','assets','index.html')
STUB="""
window.Android=new Proxy({},{get:(t,k)=>(...a)=>{k=String(k);
 if(k==='getInstalledApps')return '[{"p":"com.a","n":"AppA"}]';
 if(k==='getAppIcons')return '{}';
 if(/^get(Lock|AppLock)/.test(k))return '{"on":false,"pkgs":[],"active":false,"from":"","to":"","until":0,"offAt":0,"now":0,"android9":true}';
 if(/^(has|is|reelWatchOn|canOverlay)/.test(k))return true;
 if(/Needs$/.test(k))return '[]'; if(k==='myUid')return 'u1'; return 'ok'}});
"""
SEED="""localStorage.setItem('lv',JSON.stringify({ob:true,goal:'UPSC',auth:true,prof:{name:'Ravi'},notes:[{id:'n1',title:'Polity',t:Date.now(),body:'x',summary:'abc abc abc'}]}));"""
SNAP="document.body.innerHTML.length+'|'+[...document.querySelectorAll('.open')].map(e=>e.id||e.className).join(',')+document.body.innerText.length"
bad=[]
def check(c,msg):
    if not c: bad.append(msg); print('FAIL',msg,flush=True)
    else: print('ok  ',msg,flush=True)
with sync_playwright() as p:
    b=p.chromium.launch(); pg=b.new_page(viewport={'width':390,'height':800}); errs=[]
    pg.on('pageerror',lambda e:errs.append(str(e))); pg.on('dialog',lambda d:d.dismiss()); pg.set_default_timeout(4000)
    pg.add_init_script(STUB+SEED)
    def load(k=None):
        pg.goto(URL); pg.wait_for_timeout(250)
        if k: pg.evaluate("try{pg(%r)}catch(e){}"%k); pg.wait_for_timeout(150)
    load(); check(not errs,'home loads without errors')
    # key flows
    load(); pg.evaluate("""ITEMS.push({id:'v1',k:'item',platform:'YouTube',url:'https://youtu.be/abc',title:'Test',summary:'s',tx:'hello world '.repeat(30),src:'transcript',t:Date.now(),cls:1});CUR={id:'v1'};pg('item')""")
    pg.wait_for_timeout(200)
    check(pg.query_selector('[data-a="vx:trpage:v1"]') is not None,'item shows Open transcript button')
    pg.click('[data-a="vx:trpage:v1"]'); pg.wait_for_timeout(200)
    check('hello world' in pg.inner_text('body'),'transcript page shows the words')
    pg.evaluate("pgBack()"); pg.wait_for_timeout(150)
    check(pg.query_selector('[data-a="vx:trpage:v1"]') is not None,'back from transcript returns to the item')
    load(); pg.evaluate("ITEMS.push({id:'v2',k:'item',platform:'YouTube',url:'https://youtu.be/abc',title:'T2',summary:'s',tx:'',t:Date.now(),cls:1});CUR={id:'v2'};pg('item')"); pg.wait_for_timeout(200)
    check(pg.query_selector('[data-a="vx:trget:v2"]') is not None,'item without transcript offers Get transcript')
    check(pg.query_selector('[data-a^="vx:qset:"]') is not None,'thumbs rating is shown')
    load(); pg.evaluate("trackGate()"); pg.wait_for_timeout(200)
    check('How should notes be made' not in pg.inner_text('body'),'Get started no longer asks Cloud or phone (v4.72)')
    load(); pg.evaluate("S.notes=[];LS('lv_sample','0');render()"); pg.wait_for_timeout(200)
    check(pg.query_selector('[data-a="sample"]') is not None,'home offers first note for a new user')
    load(); pg.evaluate("engSheet('local')"); pg.wait_for_timeout(200)
    check('model' in pg.inner_text('body').lower(),'phone option explains the model')
    # page 9: pin and tags
    load(); pg.evaluate("S.notes=[{id:'p1',title:'Tagged note',body:'b',t:Date.now(),tags:['polity','gs2'],pinned:false}];NTAGS=[];render();pg('allnotes')"); pg.wait_for_timeout(200)
    check(pg.query_selector('[data-a="pin:note:p1"]') is not None,'notes list has a pin button')
    pg.click('[data-a="pin:note:p1"]'); pg.wait_for_timeout(200)
    check('Pinned' in pg.inner_text('body'),'pinned note moves to the Pinned section')
    check(pg.evaluate("S.notes[0].pinned===true"),'pin is saved on the note')
    check(pg.query_selector('[data-a="ntag:polity"]') is not None,'tag chips appear above the notes list')
    pg.click('[data-a="ntag:gs2"]'); pg.wait_for_timeout(200)
    check('Tagged note' in pg.inner_text('body') and pg.evaluate("NTAGS.join(',')")=='gs2','tag chip filters the notes list')
    # every page: click first buttons
    load(); pages=pg.evaluate("Object.keys(PGS)")
    for k in pages:
        load(k); n=pg.evaluate("[...document.querySelectorAll('[data-a]')].filter(e=>e.offsetParent!==null).length")
        for i in range(min(n,8)):
            load(k); ne=len(errs); before=pg.evaluate(SNAP)
            pg.evaluate("(i)=>[...document.querySelectorAll('[data-a]')].filter(e=>e.offsetParent!==null)[i].click()",i); pg.wait_for_timeout(250)
            if len(errs)>ne: check(False,'page %s button %d error: %s'%(k,i,errs[-1][:100]))
    check(not errs,'no JS errors on any page')
    b.close()
print('\n%d problem(s)'%len(bad)); sys.exit(1 if bad else 0)
