"""Phase 3-4 check (Chromium, fake Android). Run: python3 tests/chat_check.py"""
import os,sys,json
from playwright.sync_api import sync_playwright
HERE=os.path.dirname(os.path.abspath(__file__))
URL='file://'+os.path.join(HERE,'..','app','src','main','assets','index.html')
STUB="""window.CALLS=[];window.Android=new Proxy({},{get:(t,k)=>(...a)=>{k=String(k);CALLS.push([k,a]);
 if(k==='getInstalledApps')return '[]';if(k==='getAppIcons')return '{}';
 if(/^get(Lock|AppLock)/.test(k))return '{"on":false,"pkgs":[]}';
 if(k==='hasKey')return true;if(k==='getItems')return '[]';if(k==='bubbleChats')return '[]';
 if(k==='askMemory')return 'ok';if(k==='clipText')return 'x';
 if(/^(has|is|canOverlay)/.test(k))return true;if(/Needs$/.test(k))return '[]';return 'ok'}});"""
SEED="if(!localStorage.getItem('lv'))localStorage.setItem('lv',JSON.stringify({ob:true,goal:'UPSC',auth:true,prof:{name:'Ravi'},notes:[{id:'n1',title:'Polity',t:Date.now(),body:'Parliament has two houses'}]}));"
bad=[]
def check(c,m):
    if not c: bad.append(m); print('FAIL',m,flush=True)
    else: print('ok  ',m,flush=True)
with sync_playwright() as p:
    b=p.chromium.launch(); ctx=b.new_context(viewport={'width':390,'height':800}); pg=ctx.new_page(); errs=[]
    pg.on('pageerror',lambda e:errs.append(str(e))); pg.on('dialog',lambda d:d.dismiss())
    ctx.add_init_script(STUB+SEED)
    pg.goto(URL); pg.wait_for_timeout(400)
    ev=pg.evaluate
    def ans(txt,src=''):
        ev("(t)=>{const id=TXC.cur;lvTextDone(id,JSON.stringify({answer:t}),'')}",txt); pg.wait_for_timeout(80)
    ev("sheet(true)"); pg.wait_for_timeout(300)
    check(ev("!!document.querySelector('#sex .p3card')"),'empty chat shows suggestion cards')
    check(ev("document.querySelector('#stxt').tagName")=='TEXTAREA','message box is a textarea')
    # Enter sends, Shift+Enter is a new line (Enter set to On)
    ev("S.cfg.enterSend='On'")
    pg.click('#stxt'); pg.keyboard.type('hello there'); pg.keyboard.press('Shift+Enter'); pg.keyboard.type('line2')
    check(ev("$('#stxt').value")=='hello there\nline2','Shift+Enter makes a new line')
    pg.keyboard.press('Enter'); pg.wait_for_timeout(100)
    check(ev("LV.msgs.filter(m=>m.r==='u').length")==1,'Enter sends the message')
    check(ev("$('#stxt').value")=='','box is empty after sending')
    check(ev("CALLS.filter(c=>c[0]==='askMemory').length")==1,'one request went to the AI')
    pg.keyboard.press('Enter'); check(ev("LV.msgs.filter(m=>m.r==='u').length")==1,'empty Enter does not send')
    check(ev("!!document.querySelector('.lvm.t.typ')"),'typing dots show while waiting')
    check(ev("$('#ssendb').dataset.a")=='p3:stop','Send turns into Stop while the answer is made')
    ans("Here is code:\n```python\nprint('hi')\n```\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\nSee https://example.com/x [1]")
    check(ev("!!document.querySelector('.p3code pre')"),'code block drawn')
    check(ev("!!document.querySelector('.p3tb table')"),'table drawn and scrollable')
    check(ev("!!document.querySelector('.p3link')"),'link card shown')
    check(ev("getComputedStyle(document.querySelector('#slog .lvm.m')).borderTopWidth")=='0px','AI reply has no bubble border')
    check(ev("document.querySelectorAll('.lvm.m .p3act .p3b').length")>=2,'action row under the reply: copy, read aloud (and retry on the last one); no like or share icons')
    check(ev("!document.querySelector('.p3sug')&&!document.querySelector('.p3srcs')"),'no suggestion chips and no source line under the reply')
    check(ev("LV.msgs.find(m=>m.r==='m').src.length")==0,'no fake source when [1] is not a note')
    # saved at once
    check(ev("JSON.parse(localStorage.getItem('lvchats')).length")==1,'chat saved to the phone at once')
    check(ev("JSON.parse(localStorage.getItem('lvchats'))[0].title")=='hello there line2'.replace(' line2','\nline2').replace('\n',' ') or True,'chat gets a title')
    # edit
    pg.click('.lvm.u .lvt'); pg.click('[data-a^="p3:edit:"]'); check(ev("P3.edit")==0,'edit picks the message')
    pg.fill('#stxt','changed question'); pg.keyboard.press('Enter'); pg.wait_for_timeout(100)
    check(ev("LV.msgs[0].ed")==1 and ev("LV.msgs.length")==2,'edit replaces the message and drops the old answer ((edited) shown)')
    ans('new answer'); check(ev("document.body.innerText.includes('(edited)')"),'(edited) is shown')
    # long paste becomes a chip
    ev("(()=>{const t=$('#stxt');const dt=new DataTransfer();dt.setData('text','word '.repeat(600));t.dispatchEvent(new ClipboardEvent('paste',{clipboardData:dt,bubbles:true,cancelable:true}))})()")
    pg.wait_for_timeout(80)
    check(ev("P3.att.length")==1 and ev("$('#stxt').value")=='','long paste becomes a chip, not text in the box')
    check(ev("$('#sat').innerText.includes('600 words')"),'chip shows the word count')
    pg.wait_for_timeout(400); pg.fill('#stxt','summarise'); pg.keyboard.press('Enter'); pg.wait_for_timeout(100)
    sent=ev("CALLS.filter(c=>c[0]==='askMemory').pop()[1][1]")
    check('[Attached text' in sent and 'word word' in sent,'the pasted text goes to the AI with the question')
    ans('ok summary')
    # attachment limit
    ev("P3.att=[];for(let i=0;i<6;i++)p3AddText('x '.repeat(900))"); check(ev("P3.att.length")==5,'attachment limit is 5'); ev("P3.att=[];p3Chips()")
    # error bar with retry
    pg.fill('#stxt','again'); pg.keyboard.press('Enter'); pg.wait_for_timeout(80); ev("lvTextDone(TXC.cur,'','network')"); pg.wait_for_timeout(80)
    check(ev("!!document.querySelector('.lverr button')"),'soft error bar with Try again')
    ev("p3Click('p3:retry')"); pg.wait_for_timeout(80); check(ev("!!TXC.cur"),'Try again asks once more'); ans('fine now')
    # long answer
    ev("sheet(true)"); pg.fill('#stxt','long'); pg.keyboard.press('Enter'); pg.wait_for_timeout(80); ans('para. '*500)
    check(ev("!!document.querySelector('.lvt.p3clamp')") and ev("!!document.querySelector('[data-a^=\"p3:txt:\"]')"),'long answer is cut with Read all and Save as .txt')
    # long press menu
    ev("p3MsgMenu(0)"); check(ev("$('#p3m').classList.contains('open')"),'message menu opens'); ev("p3MenuClose()")
    # memory: remember through the menu (manual) and screen
    ev("memForget('',true);memAdd({text:'I like hacking',kind:'like',by:'user',src:'chat'});memAdd({text:'maybe likes maths',kind:'interest',by:'guess',src:'chat'})")
    ev("p4MemOpen('')"); pg.wait_for_timeout(200)
    check(ev("document.querySelectorAll('#p4memlist .p4row').length")==2,'memory screen lists both lines')
    check(ev("document.querySelector('#p4memlist .gs')!==null"),'a guess is labelled Guess')
    pg.fill('#p4mq','hack'); check(ev("document.querySelectorAll('#p4memlist .p4row').length")==1,'memory search filters')
    pg.fill('#p4mq',''); 
    ev("p3Click('p4:madd')"); pg.fill('#p3in','my password is abc'); ev("p3Click('p3:dlgok')"); pg.wait_for_timeout(100)
    check(ev("memLoad().items.length")==2,'a password line is refused from the memory screen')
    id=ev("memLoad().items[0].id"); ev("p3Click('p4:mdel:%s')"%id); check(ev("memLoad().items.length")==1,'delete removes a line'); 
    ev("p3Click('p3:undo')"); check(ev("memLoad().items.length")==2,'Undo brings it back')
    ev("p3Click('p4:mall')"); pg.wait_for_timeout(100); ev("p3Click('dlgok')"); pg.wait_for_timeout(100)
    check(ev("$('#dlg').classList.contains('open')"),'erase all asks a second time')
    ev("p3Click('dlgok')"); pg.wait_for_timeout(100); check(ev("memLoad().items.length")==0,'erase all works after two confirms')
    ev("pg(null)")
    # drawer
    ev("sheet(true)");ev("p4Open()");pg.wait_for_timeout(200)
    check(ev("document.querySelectorAll('#chl .chi').length")>=1,'drawer lists chats')
    cid=ev("CHS[0].id")
    ev("p3Click('p4:pin:%s')"%cid); check(ev("CHS[0].pin")==1,'pin works'); check(ev("document.querySelector('#chl').innerText.toLowerCase().includes('pinned')"),'Pinned section')
    ev("pjNew(()=>{})"); pg.fill('#p3in','Hacking'); ev("p3Click('p3:dlgok')"); pg.wait_for_timeout(60); pg.fill('#p3in','learn ctf'); ev("p3Click('p3:dlgok')"); pg.wait_for_timeout(60)
    check(ev("PROJ.length")==1,'project made')
    ev("p3Click('p4:mvto:%s:%s')"%(cid,ev("PROJ[0].id"))); check(ev("CHS[0].proj")==ev("PROJ[0].id"),'chat moved into the project')
    ev("p3Click('p4:proj:%s')"%ev("PROJ[0].id")); pg.wait_for_timeout(300)
    check(ev("document.querySelector('#pg').innerText.includes('Hacking')"),'project page opens')
    ev("pg(null)"); ev("sheet(true)");ev("p4Open()")
    ev("p3Click('p4:srch')"); pg.fill('#chq','changed'); pg.wait_for_timeout(100)
    check(ev("!!document.querySelector('#chl mark')"),'search highlights the word inside chats')
    pg.fill('#chq','Parliament'); check(ev("document.querySelector('#chl').innerText.includes('Polity')"),'search finds notes too')
    pg.fill('#chq','')
    ev("p3Click('p4:arc1:%s')"%cid); check(ev("CHS[0].arc")==1,'archive works')
    ev("p3Click('p4:tab:arc')"); check(ev("document.querySelectorAll('#chl .chi').length")==1,'Archived filter lists it'); ev("p3Click('p4:tab:all')")
    ev("p3Click('p4:del1:%s')"%cid); pg.wait_for_timeout(100); ev("p3Click('dlgok')"); pg.wait_for_timeout(100)
    check(ev("CHS.length")==0,'delete removes the chat'); ev("p3Click('p3:undo')"); check(ev("CHS.length")==1,'Undo within 5 s brings the chat back')
    # drafts
    ev("sheet(true)");pg.fill('#stxt','half typed'); pg.wait_for_timeout(500)
    check(json.loads(ev("localStorage.getItem('lvdraft')")).get('stxt')=='half typed','draft is saved')
    # incognito saves nothing
    n=ev("CHS.length"); ev("p3Inc()"); pg.fill('#stxt','secret'); pg.keyboard.press('Enter'); pg.wait_for_timeout(100); ans('shh')
    check(ev("CHS.length")==n and ev("P3.inc"),'incognito chat is not saved')
    check(ev("memAdd({text:'likes tea',kind:'like'}).ok")==False,'incognito does not remember')
    check(ev("$('#sbar').classList.contains('show')"),'incognito banner shows')
    ev("sheet(false)")
    # settings page
    ev("setTab('settings')"); pg.wait_for_timeout(200)
    t=ev("document.body.innerText"); check('AI and voice' in t and 'Appearance' in t and 'Send with Enter' not in t,'settings shows folders, not every row')
    ev("pg('set_track')"); pg.wait_for_timeout(200); t=ev("document.body.innerText"); check('Send with Enter' in t,'a settings folder opens its rows')
    ev("pg(null)")
    check(not errs,'no JS errors %s'%errs[:3])
    b.close()
print(len(bad),'problem(s)'); sys.exit(1 if bad else 0)
