"""Phase 5 part 1 check: Settings search, Saved toast, hidden Developer section. Run: python3 tests/settings_check.py"""
import os,sys
from playwright.sync_api import sync_playwright
HERE=os.path.dirname(os.path.abspath(__file__))
URL='file://'+os.path.join(HERE,'..','app','src','main','assets','index.html')
STUB="""window.CALLS=[];window.Android=new Proxy({},{get:(t,k)=>(...a)=>{k=String(k);CALLS.push([k,a]);
 if(k==='getInstalledApps')return '[]';if(k==='getAppIcons')return '{}';
 if(/^get(Lock|AppLock)/.test(k))return '{"on":false,"pkgs":[]}';
 if(k==='hasKey')return true;if(k==='getItems')return '[]';if(k==='bubbleChats')return '[]';
 if(k==='liveTimes')return '1200ms\\n900ms';
 if(/^(has|is|canOverlay)/.test(k))return true;if(/Needs$/.test(k))return '[]';return 'ok'}});"""
SEED="if(!localStorage.getItem('lv'))localStorage.setItem('lv',JSON.stringify({ob:true,goal:'UPSC',auth:true,prof:{name:'Ravi',comm:[]},notes:[]}));"
bad=[]
def check(c,m):
    if not c: bad.append(m); print('FAIL',m,flush=True)
    else: print('ok  ',m,flush=True)
with sync_playwright() as p:
    b=p.chromium.launch(); ctx=b.new_context(viewport={'width':390,'height':800}); pg=ctx.new_page(); errs=[]
    pg.on('pageerror',lambda e:errs.append(str(e))); pg.on('dialog',lambda d:d.dismiss())
    ctx.add_init_script(STUB+SEED)
    pg.goto(URL); pg.wait_for_timeout(400); ev=pg.evaluate
    ev("setTab('settings')"); pg.wait_for_timeout(200)
    check(ev("!!document.getElementById('p5q')"),'search box is on Settings')
    check(ev("document.getElementById('p5q').getBoundingClientRect().height>=44"),'search box is at least 44px tall')
    total=ev("document.querySelectorAll('.screen .rw').length")
    pg.click('#p5q'); pg.keyboard.type('alarm'); pg.wait_for_timeout(100)
    vis=ev("[...document.querySelectorAll('.screen .rw')].filter(r=>r.style.display!=='none').length")
    check(0<vis<total,'search keeps only matching rows (%d of %d)'%(vis,total))
    check(ev("[...document.querySelectorAll('.screen .rw')].filter(r=>r.style.display!=='none').every(r=>/alarm/i.test(r.textContent))"),'every shown row matches')
    pg.keyboard.press('Control+A'); pg.keyboard.type('zzzxx'); pg.wait_for_timeout(100)
    check(ev("!!document.getElementById('p5none')"),'no-match message shows')
    check(ev("[...document.querySelectorAll('.screen .gl')].every(g=>g.style.display==='none')"),'all group titles hide when nothing matches')
    pg.click('[data-a="p5:clear"]'); pg.wait_for_timeout(150)
    check(ev("document.getElementById('p5q').value")=='','clear empties the search')
    check(ev("[...document.querySelectorAll('.screen .rw')].every(r=>r.style.display!=='none')"),'all rows are back after clear')
    # fold a group
    ev("document.querySelector('.screen .gl').click()"); pg.wait_for_timeout(80)
    check(ev("document.querySelector('.screen .gl').nextElementSibling.style.display==='none'"),'tapping a group title folds it')
    ev("document.querySelector('.screen .gl').click()")
    # Saved toast
    pg.click('.screen .rw[data-a^="tg:"]'); pg.wait_for_timeout(120)
    check(ev("document.getElementById('toast').textContent")=='Saved ✓','a switch shows "Saved ✓"')
    # developer section
    check(ev("![...document.querySelectorAll('.screen .gl')].some(g=>g.textContent.indexOf('Developer')>=0)"),'Developer is hidden at first')
    ev("pg('about')"); pg.wait_for_timeout(150)
    for _ in range(7): pg.click('[data-a="p5:ver"]')
    check(ev("S.cfg.dev===true"),'7 taps on Version turn Developer on')
    ev("pg(null);setTab('settings')"); pg.wait_for_timeout(200)
    check(ev("[...document.querySelectorAll('.screen .gl')].some(g=>g.textContent.indexOf('Developer')>=0)"),'Developer group is now shown')
    pg.click('[data-a="p5:times"]'); pg.wait_for_timeout(100)
    check('1200ms' in ev("document.getElementById('dlg').textContent"),'connect times dialog shows the times')
    ev("document.getElementById('dlg').classList.remove('open')")
    pg.click('[data-a="p5:devoff"]'); pg.wait_for_timeout(150)
    check(ev("S.cfg.dev===false"),'Hide developer options works')
    check(not errs,'no page errors: '+'; '.join(errs[:3]))
    b.close()
print('\nFAILED:',len(bad)) if bad else print('\nAll good')
sys.exit(1 if bad else 0)
