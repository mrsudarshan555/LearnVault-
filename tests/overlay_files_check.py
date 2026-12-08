"""v4.97: AI toolbar, + menu, file chips, bubble hand-over, YouTube and Claude connectors. Run: python3 tests/overlay_files_check.py"""
import os, json
from playwright.sync_api import sync_playwright
HERE=os.path.dirname(os.path.abspath(__file__))
URL='file://'+os.path.join(HERE,'..','app','src','main','assets','index.html')
STUB="""window.CALLS=[];window.BUB=false;window.Android=new Proxy({},{get:(t,k)=>(...a)=>{k=String(k);CALLS.push([k,a]);
 if(k==='bubbleRunning')return window.BUB;if(k==='claudeConnected')return false;
 if(k==='liveStart'){window.BUB=true;return 'bubble'}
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
    pg.goto(URL); pg.wait_for_timeout(500); ev=pg.evaluate
    ev("sheet(true)"); pg.wait_for_timeout(300)
    check(ev("!document.getElementById('micb')"),'the second microphone icon is gone')
    check(ev("!!document.getElementById('micdict')&&!!document.getElementById('plusb')"),'dictation mic and + stay')
    pg.click('#plusb'); pg.wait_for_timeout(200)
    labels=ev("[...document.querySelectorAll('#plusm button span')].map(s=>s.firstChild.textContent)")
    check(labels==['Attach files','Live camera','Share screen','Connectors'],'+ menu has only AI things: %s'%labels)
    # files
    ev("lvFilesPicked(JSON.stringify([{id:'f1',n:'notes.pdf',kind:'pdf',mime:'application/pdf',size:1000},{id:'f2',n:'pic.jpg',kind:'image',thumb:'data:image/jpeg;base64,/9j/4AAQ',size:900},{id:'f3',n:'a.docx',kind:'text',text:'hello world doc',w:3}]))")
    check(ev("P3.att.length")==3,'three files become chips')
    check(ev("document.querySelectorAll('#sat .p3chip').length")==3,'chips drawn')
    pg.fill('#stxt','what is in these'); pg.keyboard.press('Enter'); pg.wait_for_timeout(200)
    c=ev("CALLS.filter(c=>c[0]==='askMemoryF')")
    check(len(c)==1 and json.loads(c[0][1][5])==['f1','f2'],'binary files go by id to askMemoryF, text goes inside the question')
    check('hello world doc' in c[0][1][1],'the Word text is part of the question')
    check(ev("LV.msgs.find(m=>m.r==='u').att.length")==3,'message remembers its three files')
    # bubble hand-over
    ev("TXC.cur=null;P3.att=[];p3Sync();LV.msgs=[];liveOpen({sheet:true,greet:true})"); pg.wait_for_timeout(200)
    check(ev("LV.bub")==True and ev("LV.on")==False,'Ask Saathi hands the talk to the floating Saathi')
    check(ev("document.getElementById('askt').textContent")=='Stop','the Ask button turns into Stop')
    pg.fill('#stxt','typed while talking'); pg.keyboard.press('Enter'); pg.wait_for_timeout(150)
    check(ev("CALLS.filter(c=>c[0]==='liveText'&&c[1][0]==='typed while talking').length")==1,'typed text goes to the live talk')
    ev("document.getElementById('plusm').classList.remove('open')"); pg.click('#askb'); pg.wait_for_timeout(100)
    check(ev("CALLS.some(c=>c[0]==='bubbleStop')"),'Stop ends the floating Saathi')
    # tap the empty part of the bar types
    pg.evaluate("document.activeElement&&document.activeElement.blur()")
    pg.evaluate("document.querySelector('#sheet .tool').dispatchEvent(new MouseEvent('click',{bubbles:true}))")
    check(ev("document.activeElement&&document.activeElement.id")=='stxt','tapping the bar focuses the text box')
    # new bar: pill shrinks to a circle when typing starts, mic mute, plus icon
    ev("sheet(true)");pg.wait_for_timeout(300);ev("window.BUB=false;LV.bub=false;lvStat();document.getElementById('sheet').classList.remove('hist','chat');P3.att=[];TXC.cur=null;document.getElementById('stxt').value='';document.getElementById('stxt').blur();p3Sync()");pg.wait_for_timeout(600)
    check(ev("!document.querySelector('#sheet .tool').classList.contains('tp')")and ev("document.getElementById('askt').offsetWidth")>40,'at rest the Ask pill shows its label')
    pg.click('#stxt'); pg.wait_for_timeout(450)
    check(ev("document.querySelector('#sheet .tool').classList.contains('tp')")and ev("Math.round(document.getElementById('askb').getBoundingClientRect().width)")<=50,'touching the empty area shrinks the pill into a circle')
    pg.evaluate("document.activeElement.blur()");
    pg.click('#micdict'); check(ev("LV.muted")==True and ev("document.getElementById('micsvg').innerHTML.length")>1500,'mic button mutes and shows the slashed mic')
    pg.click('#micdict'); check(ev("!LV.muted"),'mic button unmutes')
    check(ev("[...document.querySelectorAll('#sheet .tool .ti:not(.hid)')].map(b=>b.id).join()")=='micdict,plusb','only mic and plus icons are shown in the bar')
    # connectors
    ev("sheet(false);pg('p5conn')"); pg.wait_for_timeout(400)
    txt=ev("document.querySelector('#pg').innerText")
    check('Claude' in txt and 'YouTube' in txt,'Connectors page lists YouTube and Claude')
    check(ev("[...document.querySelectorAll('.cnc')].filter(c=>/^YouTube/.test(c.querySelector('b').textContent))[0].innerText.includes('Remove')"),'YouTube is on and can be removed')
    check(ev("[...document.querySelectorAll('.cnc')].filter(c=>c.querySelector('b').textContent==='Claude')[0].innerText.includes('Add')"),'Claude shows Add until a key is saved')
    pg.click('[data-a="p5:cn:tog:cl"]'); pg.wait_for_timeout(200)
    check(ev("!!document.getElementById('clk')"),'Add on Claude asks for the key')
    pg.fill('#clk','sk-ant-0123456789012345678901'); pg.click('[data-a="clkgo"]'); pg.wait_for_timeout(100)
    check(ev("CALLS.some(c=>c[0]==='claudeConnect')"),'key is handed to the phone to be tested')
    ev("lvClaudeChecked(true,'ok')"); pg.wait_for_timeout(100)
    check(ev("S.cfg.toff.ask_claude")!=True,'ask_claude tool is switched on after the key works')
    check(not errs,'no page errors: %s'%errs[:2])
    b.close()
print('%d problems'%len(bad)); raise SystemExit(1 if bad else 0)
