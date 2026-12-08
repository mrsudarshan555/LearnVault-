"""Internet bar check (v4.96). Run: python3 tests/netbar_check.py"""
import os
from playwright.sync_api import sync_playwright
HERE=os.path.dirname(os.path.abspath(__file__))
URL='file://'+os.path.join(HERE,'..','app','src','main','assets','index.html')
STUB="""window.NETOK=true;window.Android=new Proxy({},{get:(t,k)=>(...a)=>{k=String(k);
 if(k==='netOk')return window.NETOK;
 if(k==='alarmStatus')return '{}';if(k==='getInstalledApps')return '[]';if(k==='getAppIcons')return '{}';
 if(/^get(Lock|AppLock)/.test(k))return '{"on":false,"pkgs":[]}';
 if(k==='hasKey')return true;if(k==='getItems')return '[]';if(k==='bubbleChats')return '[]';
 if(/^(has|is|canOverlay)/.test(k))return true;if(/Needs$/.test(k))return '[]';return 'ok'}});"""
SEED="if(!localStorage.getItem('lv'))localStorage.setItem('lv',JSON.stringify({ob:true,goal:'UPSC',auth:true,prof:{name:'Ravi',comm:[]},notes:[]}));"
bad=[]
def check(c,m):
    if not c: bad.append(m); print('FAIL',m,flush=True)
    else: print('ok  ',m,flush=True)
with sync_playwright() as p:
    b=p.chromium.launch(); ctx=b.new_context(viewport={'width':390,'height':800}); pg=ctx.new_page(); errs=[]
    pg.on('pageerror',lambda e:errs.append(str(e)))
    ctx.add_init_script(STUB+SEED); pg.goto(URL); pg.wait_for_timeout(600); ev=pg.evaluate
    vis=lambda: ev("(()=>{const e=document.getElementById('nbar');return !!e&&e.classList.contains('on')})()")
    check(not vis(),'online at start: no bar')
    ev("lvNet(false)"); pg.wait_for_timeout(300)
    check(not vis(),'a quick drop (under a second) shows nothing')
    ev("lvNet(true)"); pg.wait_for_timeout(1500)
    check(not vis(),'quick drop then back: still nothing')
    ev("lvNet(false)"); pg.wait_for_timeout(1700)
    check(vis() and ev("document.getElementById('nbar').classList.contains('off')"),'offline: the red bar shows')
    check('Could not connect to internet' in ev("document.getElementById('nbar').textContent"),'red bar says: Could not connect to internet')
    check(ev("getComputedStyle(document.getElementById('nbar')).backgroundColor")=='rgb(200, 16, 46)','the bar is red')
    check(ev("(()=>{const r=document.querySelector('#nbar .nbt').getBoundingClientRect();return r.width>150&&r.height>10})()"),'the words are really visible (not hidden by other CSS)')
    check(ev("document.body.classList.contains('nb')"),'the page is pushed down under the bar')
    for tab in ['home','settings']:
        ev("setTab('%s')"%tab); pg.wait_for_timeout(400)
        check(vis(),'offline: the bar is still there on %s'%tab)
    pg.wait_for_timeout(5000)
    check(vis(),'offline for 7+ seconds: the bar does not go away by itself')
    ev("lvNet(true)"); pg.wait_for_timeout(500)
    check(vis() and ev("document.getElementById('nbar').classList.contains('ok')"),'internet back: the bar turns green')
    check('We are back' in ev("document.getElementById('nbar').textContent"),'green bar says: We are back…')
    check(ev("getComputedStyle(document.getElementById('nbar')).backgroundColor")=='rgb(20, 128, 60)','the bar is green')
    pg.wait_for_timeout(3200)
    check(not vis(),'the green bar goes away after a few seconds')
    check(not ev("document.body.classList.contains('nb')"),'the page is back to normal')
    # starting with no internet (the app reads it from Android)
    pg2=ctx.new_page(); pg2.add_init_script("window.__x=1"); ctx2=b.new_context(viewport={'width':390,'height':800}); q=ctx2.new_page(); q.on('pageerror',lambda e:errs.append(str(e)))
    ctx2.add_init_script(STUB.replace('window.NETOK=true','window.NETOK=false')+SEED); q.goto(URL); q.wait_for_timeout(2200)
    check(q.evaluate("!!document.getElementById('nbar')&&document.getElementById('nbar').classList.contains('off')&&document.getElementById('nbar').classList.contains('on')"),'opened with no internet: the red bar is there')
    q.evaluate("Object.assign(LVS.T,{})"); 
    q.evaluate("S.cfg.lang='Hindi'"); 
    check(not errs,'no page errors %s'%errs)
    b.close()
print('\nFAILED:',bad) if bad else print('\nALL OK')
raise SystemExit(1 if bad else 0)
