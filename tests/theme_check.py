from playwright.sync_api import sync_playwright
URL='file:///home/claude/lv3/LearnVault-source/app/src/main/assets/index.html'
STUB="window.Android=new Proxy({},{get:(t,k)=>(...a)=>{k=String(k);if(/^(has|is|canOverlay)/.test(k))return true;return 'ok'}});"
SEED="if(!localStorage.getItem('lv'))localStorage.setItem('lv',JSON.stringify({ob:true,goal:'UPSC',auth:true,prof:{name:'Ravi'}}));"
bad=[]
def check(c,m):
    print('ok  ' if c else 'FAIL',m,flush=True)
    if not c: bad.append(m)
with sync_playwright() as p:
    b=p.chromium.launch(); ctx=b.new_context(viewport={'width':390,'height':800}); pg=ctx.new_page(); errs=[]
    pg.on('pageerror',lambda e:errs.append(str(e))); ctx.add_init_script(STUB+SEED)
    pg.goto(URL); pg.wait_for_timeout(600); ev=pg.evaluate
    check(ev("document.documentElement.dataset.theme")=='light','existing users start on light')
    ev("pg('set_look')"); pg.wait_for_timeout(300)
    check('Theme' in ev("document.body.innerText"),'Appearance shows Theme row')
    ev("S.cfg.theme='dark';applyTheme()"); pg.wait_for_timeout(200)
    check(ev("document.documentElement.dataset.theme")=='dark','dark applies')
    check(ev("getComputedStyle(document.body).backgroundColor")=='rgb(18, 17, 15)','dark body background #12110F')
    ev("S.cfg.theme='light';applyTheme()")
    check(ev("document.documentElement.dataset.theme")=='light','light applies')
    check(not errs,'no JS errors %s'%errs[:2]); b.close()
raise SystemExit(1 if bad else 0)
