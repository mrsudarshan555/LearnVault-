"""Phase 5 part 3 check, on an Android 9 user agent. Run: python3 tests/phase5c_check.py"""
import os
from playwright.sync_api import sync_playwright
HERE=os.path.dirname(os.path.abspath(__file__))
URL='file://'+os.path.join(HERE,'..','app','src','main','assets','index.html')
STUB="""window.CALLS=[];window.PERM={exact:false,battery:true,fullscreen:true,notifications:true,access:false,overlay:true,mic:true};
window.Android=new Proxy({},{get:(t,k)=>(...a)=>{k=String(k);CALLS.push([k,a]);
 if(k==='alarmStatus')return JSON.stringify(PERM);
 if(k==='setAlarm')return JSON.stringify({ok:true,rings_at:'7:00'});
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
    pg.goto(URL); pg.wait_for_timeout(500); ev=pg.evaluate
    check(ev("Object.keys(LVS.T).filter(k=>k!=='data'&&LVS.T[k].some(x=>!x)).length")==0,'every new string has English, Hindi and Hinglish')
    check(ev("lvAndroidV")==9,'Android 9 is detected')
    ev("setTab('home')"); pg.wait_for_timeout(300)
    check(ev("[...document.querySelectorAll('[data-a=\"track\"]')].every(e=>e.classList.contains('lvna'))"),'track buttons are marked not available on Android 9')
    pg.evaluate("document.querySelector('[data-a=\"track\"]').click()"); pg.wait_for_timeout(100)
    check('Android 10' in ev("document.getElementById('toast').textContent"),'tapping track says why')
    check(not ev("CALLS.some(c=>c[0]==='startTracking')"),'startTracking is not called on Android 9')
    ev("setTab('settings')"); pg.wait_for_timeout(300)
    titles=ev("[...document.querySelectorAll('.screen .gl')].map(g=>g.textContent.replace(/[▾▸ ]+$/,'').trim())")
    check('Abilities' in titles,'Settings has Abilities'); check('AI messages today' in titles,'Settings shows use today')
    check(ev("!!document.querySelector('.screen .pf .cm')"),'plan chip on the top card')
    check(ev("[...document.querySelectorAll('.screen .rw')].every(r=>r.offsetHeight>=44)"),'every row is 44px or taller')
    pg.click('[data-a="p5:cap:alarms"]'); pg.wait_for_timeout(120)
    r=ev("lvRunTool('set_alarm',{time:'07:00'})")
    check(r['ok'] is False and r.get('turned_off'),'alarms off: set_alarm is refused with a reason')
    check(ev("lvRunTool('list_alarms',{}).total") is not None,'reading tools still work')
    pg.click('[data-a="p5:cap:alarms"]'); pg.wait_for_timeout(120)
    check(ev("lvRunTool('set_alarm',{time:'07:00'}).ok") is True,'alarms on again: set_alarm works')
    check(ev("document.getElementById('dlg').textContent").find('Exact alarms')>=0,'alarms ask for Exact alarms with a reason')
    ev("document.getElementById('dlg').classList.remove('open')")
    ev("pg('p5tools')"); pg.wait_for_timeout(150)
    check(ev("document.querySelectorAll('#pg [data-a^=\"p5:tool:\"]').length")>=20,'tool page lists every tool')
    pg.click('[data-a="p5:tool:delete_note"]'); pg.wait_for_timeout(100)
    check(ev("lvRunTool('delete_note',{id:'x'}).turned_off") is True,'one tool can be turned off alone')
    ev("pg(null)")
    ev("LV.on=true;LV.msgs=[]")
    ev("lvLiveTool('1','set_timer',JSON.stringify({minutes:5}))")
    last=ev("LV.msgs[LV.msgs.length-1]")
    check('Timer' in last['t'] and not last.get('terr'),'bar ends with a done line: '+last['t'])
    ev("lvLiveTool('2','delete_note',JSON.stringify({id:'x'}))")
    last=ev("LV.msgs[LV.msgs.length-1]")
    check(last.get('terr') and 'Settings' in last['t'],'a failed tool shows the real reason: '+last['t'])
    ev("lvLiveTool('3','read_note',JSON.stringify({id:'nope'}))")
    last=ev("LV.msgs[LV.msgs.length-1]")
    check(last.get('terr') and 'no such note' in last['t'],'an error without ok:false is still shown: '+last['t'])
    ev("S.cfg.lang='Hindi'"); check(ev("lvBar('set_alarm',0)")=='अलार्म लगा रहा हूँ…' and ev("lvBar('set_alarm',1)")=='अलार्म लग गया ✓','Hindi bars')
    ev("S.cfg.lang='Hinglish'"); check(ev("lvBar('set_alarm',1)")=='Alarm lag gaya ✓','Hinglish bars')
    ev("S.cfg.lang='English'")
    ev("S.cfg.toff={}")
    ev("lvRunTool('set_lock',{type:'duration',minutes:30})"); pg.wait_for_timeout(100)
    check('Accessibility' in ev("document.getElementById('dlg').textContent") and ev("document.getElementById('dlg').classList.contains('open')"),'phone lock asks for Accessibility with a reason')
    pg.click('[data-a="p5:allow:access"]'); pg.wait_for_timeout(100)
    check(ev("CALLS.some(c=>c[0]==='openAlarmSetting'&&c[1][0]==='access')"),'Allow opens the right phone setting')
    ev("lvRunTool('set_lock',{type:'duration',minutes:30})")
    check(not ev("document.getElementById('dlg').classList.contains('open')"),'the same permission is not asked again')
    ev("pg('alarmperm')"); pg.wait_for_timeout(100)
    check('only when a feature needs it' in ev("document.getElementById('pg').textContent"),'Permissions page explains asking one by one')
    ev("pg('profile')"); pg.wait_for_timeout(100)
    check('Switch account' in ev("document.getElementById('pg').textContent"),'profile shows the planned account switch')
    ev("pg(null);setTab('settings')"); pg.wait_for_timeout(200)
    for a in ['tg:notif','tg:wifi','p3:tog:haptic','autosave']:
        ev("(function(){var e=document.querySelector('.screen [data-a=\"%s\"]');if(e)e.click()})()"%a); pg.wait_for_timeout(60)
    for k in ['about','help','terms','privacy','premium','alarmperm','p5tools','extra']:
        ev("pg('%s')"%k); pg.wait_for_timeout(80)
    ev("lvUsageSet({calls:{used:30,limit:80,left:50},liveSec:{used:300,limit:1200,left:900}});pg(null);setTab('settings')"); pg.wait_for_timeout(250)
    t=ev("document.querySelector('.screen').textContent")
    check('50 left of 80' in t and '30/80' in t and '15 min left of 20 min' in t,'server usage shows used, left and reset')
    check(not errs,'no page errors on Android 9: %s'%errs)
    b.close()
print('\nFAILED' if bad else '\nAll good'); raise SystemExit(1 if bad else 0)
