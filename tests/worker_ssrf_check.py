"""Worker का SSRF गार्ड (httpsBaseOk): निजी पते रोकता है, असली पते देता है। चलाओ: python3 tests/worker_ssrf_check.py (Node चाहिए)"""
import os,subprocess,sys,json
root=os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)),'..'))
s=open(os.path.join(root,'worker_admin_v2.js'),encoding='utf-8').read()
i=s.index('function privateV4');j=s.index('function keyTail')
BLOCK=['https://[::ffff:127.0.0.1]/v1','https://[::ffff:7f00:1]/v1','https://[::ffff:10.0.0.5]/','https://[::ffff:a9fe:a9fe]/','https://[::ffff:c0a8:101]/','https://127.0.0.1.nip.io/','https://10-0-0-5.sslip.io/','https://localtest.me/','https://app.lvh.me/','https://[64:ff9b::7f00:1]/','https://[2002:7f00:1::]/','https://[::127.0.0.1]/','https://[::1]/','https://[::]/','https://[fe80::1]/','https://[fd00::1]/','https://[ff02::1]/','https://0177.0.0.1/','https://017700000001/','https://2130706433/','https://127.0.0.1/','https://10.1.2.3/','https://172.16.0.1/','https://192.168.1.1/','https://169.254.169.254/','https://100.64.0.1/','https://localhost/','https://x.localhost/','https://metadata.google.internal/','https://printer.local/','https://a.b.corp/','http://api.openai.com/','https://user:pw@api.openai.com/','https://192.0.0.1/','https://224.0.0.1/','https://1.2.3.4.xyz.example/' ]
ALLOW=['https://api.openai.com/v1','https://generativelanguage.googleapis.com/v1beta','https://api.groq.com/openai/v1','https://openrouter.ai/api/v1','https://8.8.8.8/v1','https://[2606:4700:4700::1111]/v1','https://[2001:4860:4860::8888]/','https://172.32.0.1/','https://my-llm.example.com:8443/v1']
js=s[i:j]+"\nconst B=%s,A=%s;const bad=[];B.forEach(u=>{if(httpsBaseOk(u))bad.push('LEAK '+u)});A.forEach(u=>{if(!httpsBaseOk(u))bad.push('WRONGLY BLOCKED '+u)});console.log(JSON.stringify({bad,n:B.length+A.length}));"%(json.dumps(BLOCK),json.dumps(ALLOW))
r=subprocess.run(['node','-e',js],capture_output=True,text=True)
if r.returncode:print(r.stderr);sys.exit(1)
o=json.loads(r.stdout)
for b in o['bad']:print('FAIL',b)
print('%d पते जाँचे, %d समस्या'%(o['n'],len(o['bad'])));sys.exit(1 if o['bad'] else 0)
