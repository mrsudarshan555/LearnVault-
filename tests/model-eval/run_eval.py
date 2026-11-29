"""Compare a local model with the cloud model on the same transcripts.
1) Install Ollama (https://ollama.com) on a laptop and run:  ollama pull gemma2:2b   (or qwen2.5:1.5b)
2) python3 tests/model-eval/run_eval.py gemma2:2b
It writes results-<model>.md. Read the notes side by side: is the summary right, are the points real,
is Hindi/Hinglish kept, does the noisy clip stay short (it should say there is almost nothing to note)."""
import json,sys,urllib.request,os
model=sys.argv[1] if len(sys.argv)>1 else "gemma2:2b"
here=os.path.dirname(os.path.abspath(__file__))
data=json.load(open(os.path.join(here,"transcripts.json"),encoding="utf-8"))
PROMPT=("You write study notes for a learner. Use ONLY the transcript. Write in the same language as the transcript. "
"Reply with: SUMMARY (3-5 sentences), POINTS (3-5 bullets), TERMS (up to 4 word: meaning). "
"Do not invent facts that are not in the transcript. If there is almost nothing useful, say so in one line.\n\nTITLE: %s\nTRANSCRIPT:\n%s")
out=["# Results for "+model+"\n"]
for d in data:
    body=json.dumps({"model":model,"prompt":PROMPT%(d["title"],d["transcript"]),"stream":False}).encode()
    req=urllib.request.Request("http://localhost:11434/api/generate",body,{"Content-Type":"application/json"})
    try: r=json.load(urllib.request.urlopen(req,timeout=300))["response"]
    except Exception as e: r="ERROR: %s"%e
    out.append("## [%s] %s\n\n%s\n"%(d["lang"],d["title"],r)); print("done",d["title"],flush=True)
open(os.path.join(here,"results-"+model.replace(":","_")+".md"),"w",encoding="utf-8").write("\n".join(out))
