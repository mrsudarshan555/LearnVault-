"""Connectors page check (v4.94). Run: python3 tests/connectors_check.py"""
import os, json
from playwright.sync_api import sync_playwright
HERE=os.path.dirname(os.path.abspath(__file__))
URL='file://'+os.path.join(HERE,'..','app','src','main','assets','index.html')
STUB="""window.CALLS=[];window.Android=new Proxy({},{get:(t,k)=>(...a)=>{k=String(k);CALLS.push([k,a]);
 if(k==='alarmStatus')return JSON.stringify({exact:true,battery:true,fullscreen:true,notifications:true,access:true,overlay:true,mic:true});
 if(k==='setAlarm')return JSON.stringify({ok:true,rings_at:'7:00'});
 if(k==='getInstalledApps')return '[]';if(k==='getAppIcons')return '{}';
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
    pg.on('pageerror',lambda e:errs.append(str(e))); pg.on('dialog',lambda d:d.accept())
    ctx.add_init_script(STUB+SEED)
    ctx.route('https://www.google.com/**',lambda r:r.abort())
    pg.goto(URL); pg.wait_for_timeout(500); ev=pg.evaluate
    check(ev("Object.keys(LVS.T).filter(k=>k!=='data'&&LVS.T[k].some(x=>!x)).length")==0,'every string has English, Hindi and Hinglish')
    check(ev("LVCONN.count()")>=300,'300 or more connectors in the list (%s)'%ev("LVCONN.count()"))
    names=ev("LVCONN.catalogue().map(c=>c[0].toLowerCase())")
    check(len(names)==len(set(names)),'no connector name is listed twice')
    ev("setTab('settings')"); pg.wait_for_timeout(300)
    titles=ev("[...document.querySelectorAll('.screen .gl')].map(g=>g.textContent.replace(/[▾▸ ]+$/,'').trim())")
    check('Connectors' in titles,'Settings has a Connectors group')
    pg.click('[data-a="pg:p5conn"]'); pg.wait_for_timeout(400)
    check(ev("document.querySelectorAll('.cnc').length")==ev("LVCONN.builtIn()"),'connectors page lists the built-in ones as cards')
    check(ev("!document.querySelector('#pg .serif')"),'own header (Claude-style), no old serif title')
    # + menu
    pg.click('[data-a="p5:cn:menu"]'); check(ev("document.getElementById('cxm').classList.contains('open')"),'+ opens Browse / Add custom menu')
    check(ev("[...document.querySelectorAll('#cxm button')].map(b=>b.textContent)")==['Browse connectors','Add custom connector'],'menu has the two Claude-app items')
    # logos switch (on this page)
    pg.click('#cxm [data-a="pg:p5browse"]'); pg.wait_for_timeout(500)
    check(ev("document.querySelectorAll('#cxpop~.cx-list .cnc').length")==ev("LVCONN.count()"),'Browse: one row per connector')
    check(ev("[...document.querySelectorAll('#cxpop~.cx-list .cnc')].every(c=>c.querySelector('.cnic')&&c.querySelector('.ds'))"),'every row has logo slot and a description')
    check(ev("document.querySelector('.cx-list .cnc .cx-chev')!==null"),'rows have a chevron')
    check(ev("LVCONN.catalogue().filter(c=>c[2]).length")>=700,'700+ connectors have a logo source')
    check(ev("LVCONN.catalogue().filter(c=>c[2]&&c[2][0]!=='@').every(c=>/^[a-z0-9.-]+\\.[a-z]{2,}$/.test(c[2]))"),'every logo source is a plain domain name')
    SRC=open(os.path.join(HERE,'..','app','src','main','assets','index.html'),encoding='utf-8').read()
    check("favicons?domain='+encodeURIComponent(dom)" in SRC,'logo URLs use the connector domain')
    pops=ev("[...document.querySelectorAll('#cxpop .cnc .nm>span:first-child')].map(x=>x.textContent)")
    check(pops[:2]==['YouTube','Claude'] and 'Gmail' in pops and 'WhatsApp' in pops and ev("document.querySelector('#cxpop .cx-h').textContent")=='Most popular','Most popular block on top: %s'%pops[:6])
    check(ev("getComputedStyle(document.getElementById('cnq')).outlineStyle")=='none','search box has no orange outline')
    check("src=\"connectors/'+slug+'.png\" data-slug=" in SRC and "'/icons/'+t.dataset.slug" in SRC,'icons try connectors/<name>.png first, then the favicon')
    pg.wait_for_timeout(800)
    check(ev("document.querySelectorAll('#cxpop .cnic svg').length")>=12,'popular rows show real bundled logos (%s)'%ev("document.querySelectorAll('#cxpop .cnic svg').length"))
    pg.wait_for_timeout(2500)
    check(ev("document.querySelectorAll('#cxpop~.cx-list .cnic svg').length")>=100,'100+ rows in the full list have a bundled logo')
    # offline chain: asset png -> phone cache (/icons) -> website icon -> own glyph/letter
    ev("document.body.insertAdjacentHTML('beforeend','<div id=\"tchain\"></div>')")
    html=ev("(()=>{const d=document.createElement('div');d.innerHTML=document.querySelector('#cxpop~.cx-list .cnic')?document.querySelector('#cxpop~.cx-list .cnic').outerHTML:'';return d.innerHTML})()")
    check('data-gk=' in html,'icon slots know their fallback glyph')
    ev("window.CALLS.length=0")
    ev("(()=>{const i=document.createElement('img');i.className='cnimg';i.dataset.slug='github';i.dataset.dom='github.com';document.body.appendChild(i);Object.defineProperty(i,'naturalWidth',{value:64});i.dispatchEvent(new Event('load'));i.remove()})()")
    check(ev("CALLS.some(c=>c[0]==='cacheIcon'&&c[1][0]==='github'&&c[1][1]==='github.com')"),'a logo that loaded from the internet is saved on the phone (cacheIcon)')
    # search
    pg.fill('#cnq','github'); pg.wait_for_timeout(150)
    vis=ev("[...document.querySelectorAll('#cxpop~.cx-list .cnc')].filter(c=>c.style.display!=='none').map(c=>c.querySelector('.nm>span:first-child').textContent)")
    check('GitHub' in vis and len(vis)<10,'search for github shows GitHub only (%s)'%vis)
    pg.fill('#cnq','zzzzqq'); pg.wait_for_timeout(150)
    check(ev("document.getElementById('cnnone').style.display")=='','no match shows the message')
    pg.fill('#cnq',''); pg.wait_for_timeout(150)
    pg.click('.cx-tabs [data-a="p5:cn:cat:-2"]'); pg.wait_for_timeout(150)
    check(ev("document.getElementById('cxpop').style.display")=='none','Most popular hides when a category is picked')
    n=ev("[...document.querySelectorAll('#cxpop~.cx-list .cnc')].filter(c=>c.style.display!=='none').length")
    check(n==ev("LVCONN.builtIn()"),'Working now shows only the built-in ones (%s)'%n)
    pg.click('.cx-tabs [data-a="p5:cn:cat:-1"]'); pg.wait_for_timeout(150)
    # detail dialog and wishlist
    pg.evaluate("[...document.querySelectorAll('#cxpop~.cx-list .cnc')].filter(c=>c.style.display!=='none').pop().click()"); pg.wait_for_timeout(200)
    check(ev("document.getElementById('dlg').classList.contains('open')&&/Can read/.test(document.getElementById('dlg').textContent)&&/Can change/.test(document.getElementById('dlg').textContent)"),'tapping a row shows what it reads and changes')
    check(ev("!!document.querySelector('#dlg [data-a^=\"p5:cn:want:\"]')")and not ev("!!document.querySelector('#dlg [data-a^=\"p5:cn:tog:\"]')"),'a Coming soon connector offers I want this, never Add (honest)')
    pg.evaluate("document.querySelector('#dlg [data-a^=\"p5:cn:want:\"]').click()"); pg.wait_for_timeout(150)
    check(ev("!!document.querySelector('#cnwish [data-a=\"p5:cn:send\"]')"),'I want this shows Send my wishlist')
    pg.evaluate("document.querySelector('[data-a=\"p5:cn:send\"]').click()"); pg.wait_for_timeout(100)
    check(ev("CALLS.some(c=>c[0]==='shareText'&&/wishlist/.test(c[1][0]))"),'the wishlist goes to the Share menu')
    pg.click('[data-a="dlgno"]')
    # back goes to the list
    pg.click('[data-a="pgx"]'); pg.wait_for_timeout(300)
    check(ev("PG")=='p5conn','Back from Browse returns to the Connectors list')
    pg.click('[data-a="p5:cn:dl"]'); pg.wait_for_timeout(13000)
    check(ev("CALLS.filter(c=>c[0]==='cacheIcon').length")>=300,'Save all logos asks Android to save every logo (%s)'%ev("CALLS.filter(c=>c[0]==='cacheIcon').length"))
    # logos switch
    pg.click('[data-a="p5:cn:ico"]'); pg.wait_for_timeout(300)
    check(ev("S.cfg.cnIcons")==False and ev("document.querySelectorAll('img.cnimg').length")==0,'logos Off: nothing is loaded from the internet')
    pg.click('[data-a="p5:cn:ico"]'); pg.wait_for_timeout(300)
    # toggle a real connector -> tools off, sent to Kotlin, tool refused
    pg.click('[data-a="p5:cn:tog:al"]'); pg.wait_for_timeout(200)
    r=ev("lvRunTool('set_alarm',{time:'07:00'})")
    check(r['ok'] is False and r.get('turned_off'),'Remove on Phone alarms: set_alarm is refused')
    sent=ev("CALLS.filter(c=>c[0]==='setToolsOff').map(c=>c[1][0])")
    check(sent and 'set_alarm' in json.loads(sent[-1]),'the off list was sent to Android (setToolsOff)')
    pg.click('[data-a="p5:cn:tog:al"]'); pg.wait_for_timeout(200)
    check(ev("lvRunTool('set_alarm',{time:'07:00'}).ok") is True,'Add again: set_alarm works')
    # custom connector form
    pg.click('[data-a="p5:cn:menu"]'); pg.click('#cxm [data-a="pg:p5custom"]'); pg.wait_for_timeout(300)
    check(ev("document.getElementById('cxgo').disabled")==True,'Continue is disabled while the form is empty')
    pg.fill('#cxn','My server'); pg.fill('#cxu','http://insecure.example.com/mcp')
    check(ev("document.getElementById('cxgo').disabled")==True,'an http:// address is refused (HTTPS only)')
    pg.fill('#cxu','https://mcp.example.com/mcp')
    check(ev("document.getElementById('cxgo').disabled")==False,'Continue turns on with a name and an HTTPS address')
    pg.click('#cxgo'); pg.wait_for_timeout(300)
    check(ev("S.cfg.custom.length")==1 and 'My server' in ev("document.querySelector('#pg').textContent"),'custom connector is saved and listed')
    # Hindi
    ev("S.cfg.lang='Hindi';"); ev("pg('p5browse')"); pg.wait_for_timeout(300)
    check('अभी चालू' in ev("document.querySelector('#pg').textContent"),'Hindi works')
    check(not errs,'no page errors %s'%errs)
    b.close()
print('\nFAILED:',bad) if bad else print('\nALL OK')
raise SystemExit(1 if bad else 0)
