"""Phase 5 part 2 check: new Settings groups, memory/sensitive switches, interests, report with device info,
thumbs-down reasons, About libraries, first-run card. Run: python3 tests/settings2_check.py"""
import os,sys
from playwright.sync_api import sync_playwright
HERE=os.path.dirname(os.path.abspath(__file__))
URL='file://'+os.path.join(HERE,'..','app','src','main','assets','index.html')
STUB="""window.CALLS=[];window.Android=new Proxy({},{get:(t,k)=>(...a)=>{k=String(k);CALLS.push([k,a]);
 if(k==='getInstalledApps')return '[]';if(k==='getAppIcons')return '{}';
 if(/^get(Lock|AppLock)/.test(k))return '{"on":false,"pkgs":[]}';
 if(k==='hasKey')return true;if(k==='getItems')return '[]';if(k==='bubbleChats')return '[]';
 if(/^(has|is|canOverlay)/.test(k))return true;if(/Needs$/.test(k))return '[]';return 'ok'}});
Object.defineProperty(navigator,'userAgent',{get:()=>'Mozilla/5.0 (Linux; Android 9; SM-J600F) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36'});"""
SEED="if(!localStorage.getItem('lv'))localStorage.setItem('lv',JSON.stringify({ob:true,goal:'UPSC',auth:true,prof:{name:'Ravi',comm:[]},notes:[]}));"
bad=[]
def check(c,m):
    if not c: bad.append(m); print('FAIL',m,flush=True)
    else: print('ok  ',m,flush=True)
with sync_playwright() as p:
    b=p.chromium.launch(); ctx=b.new_context(viewport={'width':390,'height':800}); pg=ctx.new_page(); errs=[]
    pg.on('pageerror',lambda e:errs.append(str(e))); pg.on('dialog',lambda d:d.accept())
    ctx.add_init_script(STUB+SEED)
    pg.goto(URL); pg.wait_for_timeout(400); ev=pg.evaluate
    # first-run card on Home
    check(ev("!!document.getElementById('p5ask')"),'first-run card shows on Home')
    pg.click('[data-a="p5:askme"]'); pg.wait_for_timeout(100)
    pg.fill('#p5i','coding, UPSC'); pg.click('[data-a="p5:lang:English"]'); pg.click('[data-a="p5:asksave"]'); pg.wait_for_timeout(200)
    check(ev("S.cfg.p5ob===1&&S.cfg.lang==='English'&&S.cfg.ints==='coding, UPSC'"),'the four answers are saved to settings')
    check(ev("memLoad().items.some(x=>x.text==='Interested in coding, UPSC'&&x.kind==='interest')"),'interests become a memory line')
    check(ev("memLoad().items.some(x=>/notes in English/.test(x.text))")and ev("memLoad().items.some(x=>/Learning goal: UPSC/.test(x.text))"),'language and goal become memory lines')
    check(not ev("!!document.getElementById('p5ask')"),'card is gone after answering')
    ev("setTab('settings')"); pg.wait_for_timeout(200)
    titles=ev("[...document.querySelectorAll('.screen .gl')].map(g=>g.textContent.replace(/[▾▸ ]+$/,'').trim())")
    for g in ['About me','Appearance','Language','Voice','Notifications','Privacy and data','Plan','Help']:
        check(g in titles,'Settings has the group '+g)
    total=ev("document.querySelectorAll('.screen .rw').length")
    check(total>=30,'no old row was dropped (%d rows)'%total)
    for a in ['cyc:theme','cyc:lang','cyc:slang','cyc:voice','cyc:rtime','vx:dsum','tg:notif','autosave','vx:backup','vx:restore','ask:wipe','p4:memopen','pg:privacy','pg:terms','pg:about','rate','share','p4:expall','p3:tog:haptic','p3:cyc:rfont','vx:alarmperm','pg:premium']:
        check(ev("!!document.querySelector('.screen [data-a=\"%s\"]')"%a),'row still there: '+a)
    check(ev("[...document.querySelectorAll('.screen .rw')].every(r=>r.offsetHeight>=44)"),'every row is at least 44px tall')
    ev("S.cfg.lang='Hindi';save();render()"); pg.wait_for_timeout(300)
    tt=ev("[...document.querySelectorAll('.screen .gl')].map(g=>g.textContent).join('|')")
    check('मेरे बारे में' in tt and 'भाषा' in tt,'new group names show in Hindi when the notes language is Hindi')
    ev("S.cfg.lang='English';save();render()"); pg.wait_for_timeout(300)
    # voice sample
    pg.click('[data-a="p5:vprev"]'); pg.wait_for_timeout(100)
    check(ev("CALLS.some(c=>c[0]==='previewVoice')"),'Hear a sample calls previewVoice')
    # memory switch
    pg.click('[data-a="p5:mem"]'); pg.wait_for_timeout(120)
    check(ev("S.cfg.mem===false"),'Memory switch turns memory off')
    check(ev("document.getElementById('toast').textContent")=='Saved ✓','memory switch shows Saved ✓')
    pg.click('[data-a="p5:mem"]'); pg.wait_for_timeout(120)
    check(ev("MEMON()===true"),'Memory switch turns it back on')
    # sensitive
    check(ev("S.cfg.sens===false"),'sensitive is off by default')
    r=ev("memAdd({text:'The learner has diabetes',kind:'profile',by:'user',src:'chat'})")
    check(r['ok'] is False and 'sensitive' in r['error'],'a health line is refused while the switch is off')
    r=ev("memAdd({text:'Earns a salary of 40000 rupees',kind:'profile',by:'user',src:'chat'})")
    check(r['ok'] is False,'a money line is refused while the switch is off')
    r=ev("memAdd({text:'Likes learning Python at night',kind:'like',by:'user',src:'chat'})")
    check(r['ok'] is True,'a normal line is still saved')
    r=ev("memAdd({text:'Has asthma',kind:'profile',by:'user',src:'chat',manual:1})")
    check(r['ok'] is True,'a line the learner types in Memory by hand is always allowed')
    pg.click('[data-a="p5:sens"]'); pg.wait_for_timeout(150)
    check('health' in ev("document.getElementById('dlg').textContent") and 'money' in ev("document.getElementById('dlg').textContent"),'turning it on explains what is included')
    pg.click('#dlg [data-a="dlgyes"], #dlg .pill:not([data-a="dlgno"])'); pg.wait_for_timeout(150)
    check(ev("S.cfg.sens===true"),'confirming turns the sensitive switch on')
    r=ev("memAdd({text:'Has a thyroid problem',kind:'profile',by:'user',src:'chat'})")
    check(r['ok'] is True,'health line is saved once it is on')
    pg.click('[data-a="p5:sens"]'); pg.wait_for_timeout(120)
    check(ev("S.cfg.sens===false"),'turning it off needs no confirmation')
    # late notifications
    pg.click('[data-a="p5:late"]'); pg.wait_for_timeout(100)
    pg.click('[data-a="p5:set:battery"]'); pg.wait_for_timeout(80)
    check(ev("CALLS.some(c=>c[0]==='openAlarmSetting'&&c[1][0]==='battery')"),'"Battery setting" button opens the phone setting')
    ev("document.getElementById('dlg').classList.remove('open')")
    # interests row
    pg.click('[data-a="p5:interests"]'); pg.wait_for_timeout(100)
    pg.fill('#p3in','robotics'); pg.click('#dlg .pill'); pg.wait_for_timeout(150)
    check(ev("S.cfg.ints==='robotics'")and ev("memLoad().items.some(x=>x.text==='Interested in robotics')")and not ev("memLoad().items.some(x=>x.text==='Interested in coding, UPSC')"),'changing interests replaces the old memory line')
    # help: report with device info
    ev("pg('help')"); pg.wait_for_timeout(150)
    pg.fill('#fbt','The Talk button froze'); pg.click('[data-a="fb"]'); pg.wait_for_timeout(100)
    sh=ev("(CALLS.filter(c=>c[0]==='shareText').pop()||[0,['']])[1][0]")
    check('The Talk button froze' in sh and 'LearnVault' in sh and 'SM-J600F' in sh,'report carries the message, app version and phone model')
    # about
    ev("pg('about')"); pg.wait_for_timeout(150)
    check(ev("document.body.textContent.indexOf('Vosk')>=0")and ev("!!document.querySelector('[data-a=\"pg:privacy\"]')"),'About lists libraries and the policies')
    check(ev("!!document.querySelector('[data-a=\"p5:ver\"]')"),'7-tap Version still works on About')
    # thumbs-down reasons
    ev("pg(null)"); 
    ev("P3.arr=[{r:'a',t:'hello world',ts:Date.now()}];var _m=P3.arr[0];")
    ev("document.body.insertAdjacentHTML('beforeend','<button id=\"tfb\" data-a=\"p3:fb:0:-1\">x</button>')")
    ev("document.getElementById('tfb').click()"); pg.wait_for_timeout(250)
    check(ev("document.getElementById('dlg').textContent.indexOf('What was wrong')>=0"),'thumbs-down asks why')
    pg.click('[data-a="p5:why:0:1"]'); pg.wait_for_timeout(120)
    check(ev("_m.fbr==='Too long'"),'the chosen reason is stored on the message')
    check(not errs,'no page errors: '+'; '.join(errs[:3]))
    b.close()
print('\nFAILED:',len(bad)) if bad else print('\nAll good')
sys.exit(1 if bad else 0)
