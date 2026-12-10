"""AI टूल्स का असली व्यवहार (Chromium + नकली Android)। चलाओ: python3 tests/tools_behaviour.py"""
import sys,json
from playwright.sync_api import sync_playwright
import os
URL='file://'+os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','app','src','main','assets','index.html'))
STUB="""
window.__calls=[];window.__res={};
window.Android=new Proxy({},{get:(t,k)=>(...a)=>{k=String(k);window.__calls.push([k,a]);
 if(k==='liveToolResult'){window.__res[a[0]]=JSON.parse(a[2]);return}
 if(k==='getItems')return JSON.stringify(window.__items||[]);
 if(k==='setFields'||k==='setMeta'){try{var id=a[0],f=JSON.parse(a[1]);(window.__items||[]).forEach(function(x){if(x.id===id)Object.keys(f).forEach(function(q){x[q]=f[q]})})}catch(e){}return 'ok'}
 if(k==='setAlarm')return JSON.stringify({ok:true,id:7,rings_at:'x',exact:true});
 if(k==='getDailySummary')return JSON.stringify({on:true,time:'21:00',target:90});
 if(k==='setAlarmSeries')return JSON.stringify({ok:true,made:23,first:'12:00',last:'12:44'});
 if(k==='listAlarms')return JSON.stringify([{id:1,next:'2026-11-30 06:00'}]);
 if(k==='cancelAlarm')return 1;\n if(k==='updateAlarm')return JSON.stringify({ok:true,id:3,paused:true,next_ring:'x'});
 if(k==='getInstalledApps')return '[]'; if(k==='getAppIcons')return '{}';
 if(/^get(Lock|AppLock)/.test(k))return '{"on":false}';
 if(/^(has|is|reelWatchOn|canOverlay)/.test(k))return true;
 if(/Needs$/.test(k))return '[]'; if(k==='myUid')return 'u1'; return 'ok'}});
"""
SEED="localStorage.setItem('lv',JSON.stringify({ob:true,goal:'UPSC',auth:true,prof:{name:'Ravi'},notes:[{id:'n1',title:'Polity',t:Date.now(),body:'x',summary:'abc',tags:['seed']}]}));"
bad=0
def clk(a): pg.evaluate('a=>document.querySelector(\'[data-a="\'+a+\'"]\').click()',a)
def chk(c,m):
    global bad
    print('ok  ' if c else 'FAIL',m)
    if not c: bad+=1
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page();errs=[];pg.on('pageerror',lambda e:errs.append(str(e)));ANS={'ok':True};pg.on('dialog',lambda d:(d.accept() if ANS['ok'] else d.dismiss()))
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
    ANS['ok']=False;r=tool('b000','cancel_alarm',{'id':'all'});chk(r and r.get('ok')==False and 'confirm' in r.get('error','').lower(),'cancel_alarm: learner says Cancel on the screen -> nothing removed')
    ANS['ok']=True;r=tool('b00','cancel_alarm',{'id':'all','again':1});chk(r and r.get('ok')==True,'cancel_alarm (undo) still works after ruko when the learner confirms')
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
    r=tool('c1','start_countup',{'label':'Maths','milestone_minutes':50});chk(r and r.get('ok')==True,'start_countup starts a count-up session %s'%r)
    chk(pg.evaluate("(function(){var x=JSON.parse(localStorage.getItem('lvfsrun')||'null');return !!x&&x.m==='sw'&&x.ms===50})()"),'count-up run is a stopwatch with the 50 minute rest suggestion')
    chk(pg.evaluate("window.__calls.some(function(c){return c[0]==='focusCountNote'&&c[1][0]===true&&c[1][3]===true})"),'count-up posts the running notification')
    r=tool('c2','start_countup',{});chk(r and r.get('ok')==False,'second count-up refused while one runs')
    r=tool('c3','get_progress',{});chk(r and r.get('focus_minutes') is not None,'get_progress has focus_minutes')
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
    # ---- page 8: soft-start alarms ----
    def last(name): return json.loads([c for c in pg.evaluate("window.__calls") if c[0]==name][-1][1][0])
    r=tool('w1','set_alarm',{'time':'06:10','date':'2026-12-05','label':'Soft','gentle':True,'rise_seconds':60});chk(r and r.get('ok'),'set_alarm with gentle ok %s'%r)
    o=last('setAlarm');chk(o.get('gentle')==True and o.get('rise_seconds')==60,'set_alarm passes gentle + 60 s to the phone %s'%o)
    r=tool('w2','set_alarm',{'time':'06:20','date':'2026-12-05','label':'Plain'});o=last('setAlarm')
    chk('gentle' not in o and 'rise_seconds' not in o,'set_alarm without a choice sends nothing about soft start (full volume, as before) %s'%o)
    r=tool('w3','set_alarm',{'time':'06:30','date':'2026-12-05','label':'Loud','gentle':False});o=last('setAlarm')
    chk(o.get('gentle')==False and 'rise_seconds' not in o,'gentle false is passed on (full volume at once) %s'%o)
    r=tool('w4','set_alarm_series',{'from':'07:00','count':3,'every_minutes':5,'date':'2026-12-06','gentle':True});o=last('setAlarmSeries')
    chk(o.get('gentle')==True and 'rise_seconds' not in o,'set_alarm_series passes gentle (30 s is the phone default) %s'%o)
    r=tool('w5','update_alarm',{'id':3,'gentle':True,'rise_seconds':15});o=last('updateAlarm')
    chk(r.get('ok') and o=={'id':3,'gentle':True,'rise_seconds':15},'update_alarm can switch on soft start %s'%o)
    r=tool('w6','update_alarm',{'id':3,'gentle':False});o=last('updateAlarm')
    chk(o=={'id':3,'gentle':False},'update_alarm can switch soft start off %s'%o)
    chk(pg.evaluate("(function(){var o={};lvRise({gentle:true,rise_seconds:'30'},o);return o.gentle===true&&o.rise_seconds===30})()"),'lvRise turns text seconds into a number')
    # the alarm form: choose soft start, the choice reaches setAlarm
    pg.evaluate("document.querySelector('[data-a=\"vx:plan\"]')&&0")
    pg.evaluate("window.__alform=1")
    # ---- page 7: daily summary ----
    pg.evaluate("""(function(){var d=new Date(),k=function(o){var x=new Date();x.setDate(x.getDate()-o);return x.getFullYear()+'-'+String(x.getMonth()+1).padStart(2,'0')+'-'+String(x.getDate()).padStart(2,'0')};
      var days={};days[k(0)]=45;days[k(1)]=20;localStorage.setItem('lvfst',JSON.stringify({days:days,tot:65,n:2}));
      S.qlog.push([Date.now(),1],[Date.now(),1],[Date.now(),0],[Date.now()-864e5,1]);
      ITEMS.push({id:'sv1',k:'item',platform:'YouTube',url:'https://youtu.be/zzz',title:'S',summary:'s',tx:'',t:Date.now(),cls:0});
      S.q['n1'].qs[0].due=Date.now()-1000;S.q['n1'].qs[1].due=Date.now()+9e8;save()})()""")
    r=tool('s1','get_daily_summary',{})
    chk(r and r.get('ok') and r['focus_minutes']==45 and r['daily_focus_goal_minutes']==90 and r['focus_goal_percent']==50,'get_daily_summary focus 45 min = 50%% of 90 %s'%r)
    chk(r['quiz_answered']==3 and r['quiz_right']==2,'get_daily_summary counts today\'s quiz answers only (yesterday\'s ignored) %s'%r)
    chk(r['notes_made']>=1 and r['videos_or_reels_counted']>=1,'get_daily_summary notes and videos %s'%r)
    chk(r['streak_days']>=2,'get_daily_summary streak counts yesterday and today %s'%r)
    chk(r['quiz_due_now']==1 and r['quiz_due_tomorrow']==1,'get_daily_summary due now 1, tomorrow 1 (a question due in 10 days is not counted) %s'%r)
    chk(r['evening_summary']['on']==True and r['evening_summary']['time']=='21:00','get_daily_summary reports the evening-summary setting %s'%r)
    r2=tool('s2','get_daily_summary',{});chk(r2.get('ok')==True,'get_daily_summary can be repeated (read only)')
    pg.wait_for_timeout(1500)
    snap=[c for c in pg.evaluate("window.__calls") if c[0]=='setSummaryData']
    chk(len(snap)>=1,'page sends the counts-only snapshot to the phone')
    sj=json.loads(snap[-1][1][0]) if snap else {}
    chk(set(sj.keys())=={'day','focus','notes','answered','right','days'},'snapshot has only counts and day keys %s'%sorted(sj.keys()))
    chk(sj.get('focus')==45 and sj.get('answered')==3 and sj.get('right')==2,'snapshot numbers match %s'%sj)
    chk('UPSC' not in json.dumps(sj) and 'Polity' not in json.dumps(sj),'snapshot has no goal text and no note text')
    chk(pg.evaluate("(function(){lvOpenSummary();return PG==='dsum'&&document.body.innerText.indexOf('Your day today')>=0&&document.body.innerText.indexOf('50% of your 1h 30m goal')>=0})()"),'lvOpenSummary opens the summary page with the numbers')
    clk('vx:dssave');pg.wait_for_timeout(200)
    sv=[c for c in pg.evaluate("window.__calls") if c[0]=='setDailySummary']
    chk(len(sv)==1 and json.loads(sv[0][1][0])=={'on':True,'time':'21:00','empty':False,'ai':False,'target':90},'Save sends on/time/empty/ai/target %s'%(sv[-1][1] if sv else None))
    clk('vx:dsai');clk('vx:dsempty');clk('vx:dstarget:120');clk('vx:dssave');pg.wait_for_timeout(200)
    sv=[c for c in pg.evaluate("window.__calls") if c[0]=='setDailySummary']
    chk(json.loads(sv[-1][1][0])=={'on':True,'time':'21:00','empty':True,'ai':True,'target':120},'AI line, empty-day and goal switches reach the phone %s'%sv[-1][1])
    # ---- page 9: tags and pin ----
    r=tool('y1','save_new_note',{'title':'Tagged','body':'tag test','tags':['Polity',' polity ','GS2',''],'pinned':True})
    chk(r and r.get('ok') and r.get('tags')==['polity','gs2'] and r.get('pinned')==True,'save_new_note normalises tags and pins %s'%r)
    nid=r.get('id')
    chk(pg.evaluate("(function(){var n=S.notes.find(x=>x.id==='%s');return n&&n.tags.join(',')==='polity,gs2'&&n.pinned===true})()"%nid),'note stores tags and pin')
    r=tool('y2','read_note',{'id':nid});chk(r and r.get('tags')==['polity','gs2'] and r.get('pinned')==True,'read_note shows tags and pin %s'%r)
    r=tool('y3','search_notes',{'tag':'polity'});chk(r and r['count']==1 and r['matches'][0]['id']==nid,'search_notes tag finds the note %s'%r)
    r=tool('y4','search_notes',{'query':'#gs2'});chk(r and r['count']==1,'#tag in query finds the note %s'%r)
    r=tool('y5','search_notes',{'tag':'polity,gs2'});chk(r and r['count']==1,'several tags = AND %s'%r)
    r=tool('y6','search_notes',{'tag':'polity,history'});chk(r and r['count']==0 and 'tags' in r['note'],'tags AND honest miss %s'%r)
    cnt=pg.evaluate("pinnedCount()")
    for i in range(max(0,5-cnt)): tool('y7%d'%i,'save_new_note',{'title':'P%d'%i,'body':'pin fill %d'%i,'pinned':True})
    chk(pg.evaluate("pinnedCount()")==5,'five pinned notes fill the limit (%d)'%pg.evaluate("pinnedCount()"))
    r=tool('y8','save_new_note',{'title':'Too many','body':'sixth pin','pinned':True})
    chk(r and r.get('ok') and r.get('pinned')==False and 'pinned' in r.get('warning',''),'6th pin saved without pin + warning %s'%r)
    n6=pg.evaluate("S.notes.find(n=>n.title==='Too many').id")
    r=tool('y9','update_note',{'id':n6,'pinned':True});chk(r.get('ok') and 'warning' in r,'pinning a 6th note by update while full warns %s'%r)
    r=tool('y10','update_note',{'id':nid,'pinned':False});chk(r.get('ok') and not r.get('warning'),'unpin works even at limit')
    chk(pg.evaluate("pinnedCount()")==4,'count drops to 4 after unpin')
    pg.evaluate("window.__items=[{id:'v9',kind:0,title:'History video',summary:'s',points:[],terms:[],t:Date.now(),cls:0}];recompute()")
    r=tool('y11','update_note',{'id':'v9','tags':['History',' GS1 '],'pinned':True})
    o=json.loads([c for c in pg.evaluate("window.__calls") if c[0]=='setFields'][-1][1][1]);chk(r.get('ok') and o.get('tags')==['history','gs1'] and o.get('pinned')==True,'video note setFields gets tags + pinned %s'%o)
    r=tool('y12','search_notes',{'tag':'history'});chk(r and r['count']==1 and r['matches'][0]['type']=='video','search tag finds the video note too %s'%r)
    pg.evaluate("renameTag('gs1','gs1 new')")
    chk(pg.evaluate("(function(){var x=(window.__items||[]).find(i=>i.id==='v9');return x&&x.tags.join(',')==='history,gs1 new'})()"),'renameTag changes the video note tag')
    chk(pg.evaluate("tagCounts().some(function(t){return t[0]==='gs1 new'})"),'renamed tag appears in tagCounts')
    pg.evaluate("deleteTag('gs1 new')")
    chk(pg.evaluate("(function(){var x=(window.__items||[]).find(i=>i.id==='v9');return x&&x.tags.join(',')==='history'})()"),'deleteTag removes it from the video note')
    chk(pg.evaluate("notesListHtml(docs()).indexOf('All notes')>=0||notesListHtml(docs()).indexOf('Pinned')>=0"),'notes list has pinned/all sections')
    chk(pg.evaluate("(function(){NTAGS=['polity','gs2'];var f=tagFilter(docs());return f.length===1&&f[0].id==='"+nid+"'})()"),'tagFilter keeps only notes with every chosen tag')
    pg.evaluate("NTAGS=[]")
    chk(pg.evaluate("(function(){window.lvBooted=1;return homeGoals().indexOf('Streak')>=0})()"),'Home Today card builds when notes have tags')
    chk(pg.evaluate("(function(){deleteTag('seed');recompute();return S.notes.find(n=>n.id==='n1').tags.length===0})()"),'a deleted tag is not added back by auto-tag')
    pg.evaluate("lvUserSaid('ruko')")
    r=tool('g9','start_pomodoro',{});chk(r['ok']==False,'pomodoro refused after ruko')
    r=tool('g10','update_alarm',{'id':3,'paused':False});chk(r['ok']==False,'update_alarm refused after ruko')
    chk(not errs,'no JS errors %s'%errs[:2])
    b.close()
print('bad',bad);sys.exit(1 if bad else 0)
