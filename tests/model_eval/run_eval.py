"""Compare a model with the app's real job: transcript -> JSON study note.
Needs Ollama on your laptop (https://ollama.com). Example:
    ollama pull qwen2.5:1.5b
    python3 tests/model_eval/run_eval.py qwen2.5:1.5b
Output: results_<model>.md  (read it yourself, and score each note 1-5)."""
import json,sys,time,urllib.request,os
model=sys.argv[1] if len(sys.argv)>1 else 'qwen2.5:1.5b'
here=os.path.dirname(os.path.abspath(__file__))
S=json.load(open(os.path.join(here,'samples.json'),encoding='utf-8'))
LANG={'en':'English','hi':'Hindi (Devanagari)','hg':'Hinglish (Hindi in Roman letters)'}
SYS=("You help a learner decide which videos are worth their time and write notes for them. Reply with ONLY a JSON object, no other text: "
 '{"cls":0|1|2,"title":"max 8 words","topic":"1-3 words","summary":"a clear note of 5-8 sentences","points":["key point","..."],"why":"one sentence linking to the goal"}. '
 "cls: 0 = Good (clearly helps the goal), 1 = Medium (related but shallow), 2 = Useless (unrelated, time-pass). Judge ONLY by the learner's goal. "
 "Include every name, number and step that is said. Do not invent facts that are not in the text.")
def ask(user):
    req=urllib.request.Request('http://localhost:11434/api/chat',data=json.dumps({"model":model,"stream":False,"format":"json","messages":[{"role":"system","content":SYS},{"role":"user","content":user}]}).encode(),headers={'Content-Type':'application/json'})
    return json.loads(urllib.request.urlopen(req,timeout=600).read())['message']['content']
out=['# Results for %s\n'%model]; ok=0
for i,s in enumerate(S,1):
    user="Learner's goal: %s\nWrite in: %s\nTitle: %s\n\nTRANSCRIPT:\n%s"%(s['goal'],LANG[s['lang']],s['title'],s['transcript'])
    t=time.time()
    try: raw=ask(user); d=json.loads(raw); good=all(k in d for k in('cls','title','summary','points')); ok+=good
    except Exception as e: raw='ERROR %s'%e; d=None; good=False
    out.append('## %d. %s  (%s, goal: %s)  %.0fs  JSON ok: %s\n'%(i,s['title'],s['lang'],s['goal'],time.time()-t,good))
    out.append('```\n%s\n```\nYour score 1-5: ___\n'%(json.dumps(d,ensure_ascii=False,indent=1) if d else raw))
    print(i,'ok' if good else 'bad',flush=True)
out.append('\nValid JSON: %d / %d\nSample 10 should get cls = 2 (Useless).\n'%(ok,len(S)))
p=os.path.join(here,'results_%s.md'%model.replace(':','_').replace('/','_')); open(p,'w',encoding='utf-8').write('\n'.join(out)); print('wrote',p)
