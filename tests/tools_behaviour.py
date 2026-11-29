"""AI टूल्स का असली व्यवहार (Chromium + नकली Android)। चलाओ: python3 tests/tools_behaviour.py"""
import sys,json
from playwright.sync_api import sync_playwright
import os
URL='file://'+os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','app','src','main','assets','index.html'))
STUB="""
window.__calls=[];window.__res={};
window.Android=new Proxy({},{get:(t,k)=>(...a)=>{k=String(k);window.__calls.push([k,a]);
 if(k==='liveToolResult'){window.__res[a[0]]=JSON.parse(a[2]);return}
 if(k==='setAlarm')return JSON.stringify({ok:true,id:7,rings_at:'x',exact:true});
 if(k==='setAlarmSeries')return JSON.stringify({ok:true,made:23,first:'12:00',last:'12:44'});
 if(k==='listAlarms')return JSON.stringify([{id:1,next:'2026-11-30 06:00'}]);
 if(k==='cancelAlarm')return 1;\n if(k==='updateAlarm')return JSON.stringify({ok:true,id:3,paused:true,next_ring:'x'});
 if(k==='getInstalledApps')return '[]'; if(k==='getAppIcons')return '{}';
 if(/^get(Lock|AppLock)/.test(k))return '{"on":false}';
 if(/^(has|is|reelWatchOn|canOverlay)/.test(k))return true;
 if(/Needs$/.test(k))return '[]'; if(k==='myUid')return 'u1'; return 'ok'}});
"""
SEED="localStorage.setItem('lv',JSON.stringify({ob:true,goal:'UPSC',auth:true,prof:{name:'Ravi'},notes:[{id:'n1',title:'Polity',t:Date.now(),body:'x',summary:'abc'}]}));"
bad=0
def chk(c,m):
    global bad
    print('ok  ' if c else 'FAIL',m)
    if not c: bad+=1
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page();errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    pg.add_init_script(STUB+SEED);pg.goto(URL);pg.wait_for_timeout(400)
    # stop detection
    for t,exp in [('ruko',1),('रुको',1),('bas karo ab',1),('ruk jao',1),('bas 6 baje ka alarm laga do',0),('ek note bana do aur bas usme likh do paani',0),('alarm lagana ruko aur band karo ise abhi ke abhi please',1),('6 baje alarm laga do ruko mat',0),('stop',1),('hello how are you',0)]:
        r=pg.evaluate("lvIsStop(%s)"%json.dumps(t));chk(bool(r)==bool(exp),'stop? %r -> %s'%(t,r))
    def tool(id,name,args):
        pg.evaluate("lvLiveTool(%s,%s,%s)"%(json.dumps(id),json.dumps(name),json.dumps(json.dumps(args))))
        return pg.evaluate("window.__res[%s]"%json.dumps(id))
    pg.evaluate("window.lvLiveUser&&0;LV.on=false;lvUserSaid('ruko')")
    r=tool('a1','set_alarm',{'time':'06:00'});chk(r and r['ok']==False and 'stop' in r['error'].lower(),'set_alarm refused after ruko')
    r=tool('a2','set_alarm_series',{'from':'12:00','to':'12:44','every_minutes':2});chk(r and r['ok']==False,'series refused after ruko')
    r=tool('b1','save_new_note',{'title':'T','body':'hello body'});chk(r and r.get('ok')==False and 'stop' in r['error'].lower(),'save_new_note ALSO refused after ruko')
    r=tool('b0','set_lock',{'type':'duration','minutes':30});chk(r and r.get('ok')==False,'set_lock refused after ruko')
    r=tool('b00','cancel_alarm',{'id':'all'});chk(r and r.get('ok')==True,'cancel_alarm (undo) still works after ruko')
    r=tool('b2','search_notes',{'query':'polity'});chk(r and r.get('count')>=1,'search_notes works after ruko')
    r=tool('b3','get_time',{});chk(r and r.get('weekday_number') in range(1,8),'get_time')
    r=tool('b4','get_progress',{});chk(r and 'today' in r,'get_progress')
    r=tool('b5','copy_text',{'text':'abc'});chk(r and r.get('ok')==False,'copy_text refused after ruko')
    pg.evaluate("lvUserSaid('kal 6 baje alarm laga do')")
    r=tool('c1','set_alarm_series',{'from':'18:00','count':5,'every_minutes':10,'days_count':3,'date':'2026-12-01'});chk(r and r.get('ok'),'series works again after new request')
    sent=[c for c in pg.evaluate("window.__calls") if c[0]=='setAlarmSeries'][-1][1][0]
    print('   sent:',sent);o=json.loads(sent);chk(o['count']==5 and o['days_count']==3 and 'to' not in o,'series args passed through')
    r=tool('c2','set_alarm_series',{'from':'18:00','count':5,'every_minutes':10,'days_count':3,'date':'2026-12-01'});chk(r and r.get('duplicate'),'identical series call within 30s is a duplicate, not run twice')
    n=len([c for c in pg.evaluate("window.__calls") if c[0]=='setAlarmSeries']);chk(n==1,'Android.setAlarmSeries called once (%d)'%n)
    r=tool('d1','set_timer',{'minutes':10,'label':'Chai'});chk(r and r.get('ok'),'set_timer')
    t=[c for c in pg.evaluate("window.__calls") if c[0]=='setAlarm'][-1][1][0];chk('"at"' in t,'timer sends at=epoch')
    r=tool('d2','set_timer',{'minutes':0});chk(r and r['ok']==False,'timer 0 rejected')
    for i in range(5): r=tool('e%d'%i,'set_alarm',{'time':'0%d:00'%(i+1)})
    chk(r['ok']==False and 'series' in r['error'],'4th set_alarm in one turn refused')
    pg.evaluate("lvUserSaid('hi')")
    r=tool('f1','set_rating',{'id':'zzz','rating':'good'});chk(r['ok']==False,'set_rating bad id rejected')
    r=tool('f2','set_lock_strict',{'on':False});chk(r['ok'] and 'always' in r['message'],'strict tool tells the truth')
    r=tool('f3','append_to_note',{'id':'n1','text':'extra line'});chk(r.get('ok'),'append_to_note on own note')
    body=pg.evaluate("S.notes.find(n=>n.id==='n1').body");chk(body.endswith('extra line') and body.startswith('x'),'append keeps old text: %r'%body)
    r=tool('f4','search_notes',{'query':'zzzzqqq'});chk(r['count']==0 and 'honest' in r['note'],'no-match note')
    r=tool('f5','save_routine',{'days':3,'sessions':[{'subject':'Gym','from':'06:00','to':'07:00','items':['a']}]});print('   routine:',r)
    plan=json.loads([c for c in pg.evaluate("window.__calls") if c[0]=='savePlan'][-1][1][0]);chk(len(plan['sessions'][0]['items'])==3 and plan['start'],'routine items padded, start defaulted')
    pg.evaluate("lvUserSaid('ek kaam aur karo')")
    r=tool('g1','update_alarm',{'id':3,'paused':True});chk(r and r.get('ok'),'update_alarm pause')
    u=json.loads([c for c in pg.evaluate("window.__calls") if c[0]=='updateAlarm'][-1][1][0]);chk(u=={'id':3,'paused':True},'update_alarm sends only the changes %s'%u)
    r=tool('g2','update_alarm',{'paused':True});chk(r['ok']==False,'update_alarm needs an id')
    r=tool('g3','update_alarm',{'id':3});chk(r['ok']==False,'update_alarm with no change rejected')
    r=tool('g4','get_time',{'timezone':'Europe/London'});chk(r.get('timezone')=='Europe/London' and len(r['time'])==5,'get_time London %s'%r)
    r=tool('g5','get_time',{'timezone':'Mars/Base'});chk(r['ok']==False,'unknown timezone rejected')
    n0=len([c for c in pg.evaluate("window.__calls") if c[0]=='setAlarm'])
    r=tool('g6','start_pomodoro',{'focus_minutes':25,'break_minutes':5,'rounds':3});chk(r.get('ok') and r['alarms']==5,'pomodoro 3 rounds = 5 alarms %s'%r.get('alarms'))
    n1=len([c for c in pg.evaluate("window.__calls") if c[0]=='setAlarm']);chk(n1-n0==5,'pomodoro made 5 setAlarm calls')
    r=tool('g7a','start_pomodoro',{'focus_minutes':25,'break_minutes':5,'rounds':4,'long_break_minutes':15,'long_break_every':2});chk(r.get('ok') and r['alarms']==7 and any('long break 2' in x['what'] and '15 min' in x['what'] for x in r['plan']),'pomodoro long break after round 2 %s'%[x['what'] for x in r.get('plan',[])])
    r=tool('g7','start_pomodoro',{'rounds':20});chk(r['ok']==False,'pomodoro 20 rounds rejected')
    r=tool('g8','remind_about_note',{'id':'n1','time':'18:00','date':'2026-12-01'});chk(r.get('ok') and r.get('note_title')=='Polity','remind_about_note uses the title')
    pg.evaluate("S.q['n1']={t:'Polity',k:'note',qs:[{q:'q1',o:['a','b','c','d'],a:0,e:'',st:0,n:0,due:0},{q:'q2',o:['a','b','c','d'],a:1,e:'',st:3,n:2,due:Date.now()+9e8}]};save()")
    r=tool('r1','get_revision',{});chk(r.get('due_now')==1 and r.get('total_questions')==2 and r.get('mastered')==1 and r.get('next_due'),'get_revision counts %s'%r)
    r=tool('r2','start_revision',{});chk(r.get('ok') and r.get('questions')==1 and pg.evaluate("!!RV&&RV.queue.length===1"),'start_revision opens a session of 1 %s'%r)
    pg.evaluate("S.q['n1'].qs.forEach(q=>q.due=Date.now()+9e8);save();RV=null")
    r=tool('r3','start_revision',{'again':1});chk(r.get('ok')==False and 'nothing is due' in r.get('error',''),'start_revision says nothing is due')
    pg.evaluate("lvUserSaid('ruko')")
    r=tool('g9','start_pomodoro',{});chk(r['ok']==False,'pomodoro refused after ruko')
    r=tool('g10','update_alarm',{'id':3,'paused':False});chk(r['ok']==False,'update_alarm refused after ruko')
    chk(not errs,'no JS errors %s'%errs[:2])
    b.close()
print('bad',bad);sys.exit(1 if bad else 0)
