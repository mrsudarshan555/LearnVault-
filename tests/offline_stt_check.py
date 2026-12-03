"""Page 10: offline Hindi/English speech model ki static jaanch. Chalao: python3 tests/offline_stt_check.py"""
import os, sys
H = os.path.dirname(os.path.abspath(__file__)); R = os.path.join(H, '..')
def read(p): return open(os.path.join(R, p), encoding='utf-8').read()
tr = read('app/src/main/java/app/learnvault/Transcriber.kt')
ma = read('app/src/main/java/app/learnvault/MainActivity.kt')
tk = read('app/src/main/java/app/learnvault/Tracker.kt')
qf = read('app/src/main/java/app/learnvault/QuickStartActivity.kt')
js = read('app/src/main/assets/index.html')
mf = read('app/src/main/AndroidManifest.xml')
bg = read('app/build.gradle.kts')
lm = read('LOCAL-MODEL-PLAN.md')
bad = []
def ok(cond, msg):
    if not cond: bad.append(msg); print('FAIL', msg)
def has(text, needle, msg): ok(needle in text, msg)

has(tr, 'vosk-model-small-hi-0.22.zip', 'Hindi model ka official naam/URL nahi mila')
has(tr, 'vosk-model-small-en-in-0.4.zip', 'English (India) model ka official naam/URL nahi mila')
has(tr, 'HI_MB = 42', 'Hindi model ka 42 MB size nahi mila')
has(tr, 'EN_MB = 36', 'English model ka 36 MB size nahi mila')
has(tr, 'onProgress: (Int, Long, Long)', 'progress me percent + bytes + total nahi')
has(tr, 'MIN_ZIP_BYTES', 'download file ki minimum size jaanch nahi')
has(tr, 'am/final.mdl', 'model ki asli file jaanch nahi')
has(tr, 'conf/mfcc.conf', 'model ki conf jaanch nahi')
has(tr, 'graph', 'model ka graph folder jaanch nahi')
has(tr, 'fun delete(', 'model delete function nahi')
has(tr, 'partBytes', 'adhoora download ka size nahi milta')
ok('startsWith("incomplete") == true) part.delete()' not in tr, 'adhoora download abhi bhi delete ho raha hai')
has(ma, 'fun modelInfo()', 'MainActivity me modelInfo bridge nahi')
has(ma, 'fun deleteModel()', 'MainActivity me deleteModel bridge nahi')
has(ma, 'fun downloadModel()', 'MainActivity me downloadModel bridge nahi')
has(ma, 'if (!networkOk())', 'download se pehle Wi-Fi-only jaanch nahi')
has(ma, 'lvModelProgress($p,$done,$total)', 'progress MB/bytes page ko nahi ja raha')
for p in ['Transcriber.kt', 'Tracker.kt']:
    pass
has(tk, 'finally {', 'Tracker worker ka finally nahi')
has(tk, 'tr?.close()', 'tracking band hone par model close nahi hota')
has(tk, 'tr = null; trLang = ""', 'model memory se clear nahi hota')
ok('Models.ensure(applicationContext, store.speechLang) { _, _, _ -> }' in ma, 'purana ensure call naye signature se match nahi')
ok('Models.ensure(applicationContext, store.speechLang) { _, _, _ -> }' in qf, 'QuickStart ka ensure call naye signature se match nahi')
for s, m in [
    ('MDLINFO', 'MDLINFO helper nahi'), ('MDLVAL', 'MDLVAL helper nahi'),
    ('Offline speech model', 'Settings me model row nahi'), ('mdlopen', 'model row ka action nahi'),
    ('mdldel', 'model delete button nahi'), ('Continue download', 'resume button nahi'),
    ('lvModelProgress=function(p,done,total)', 'progress function me MB nahi'),
    ('42 MB', 'UI me Hindi model size nahi'), ('36 MB', 'policy me English model size nahi'),
    ('Wi-Fi only is on', 'Wi-Fi-only ka saaf message nahi')]:
    has(js, s, m)
ok('about 40 MB' not in js, 'purana 40 MB text abhi bhi UI/policy me hai')
has(mf, 'android.permission.ACCESS_NETWORK_STATE', 'network state permission nahi')
has(mf, 'android.permission.INTERNET', 'internet permission nahi')
has(bg, 'com.alphacephei:vosk-android', 'Vosk dependency nahi')
has(lm, 'LocalLlm.kt', 'LOCAL-MODEL-PLAN.md me LocalLlm.kt ki sthiti nahi (doc purana ho gaya?)')   # v4.82: pehle yeh 'not built yet' maangta tha, jabki LocalLlm.kt ban chuka hai
print('%d jaanch, %d samasya' % (37, len(bad)))
sys.exit(1 if bad else 0)
