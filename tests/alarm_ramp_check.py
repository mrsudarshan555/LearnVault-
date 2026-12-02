"""धीमी शुरुआत (soft start) का गणित। AlarmRamp.kt के वही सूत्र यहाँ दोबारा लिखे हैं और जाँचे जाते हैं (Kotlin यहाँ compile नहीं होता)।
यह फ़ाइल Kotlin से मेल खाती रहे इसलिए नीचे Kotlin का सोर्स पढ़कर स्थिरांक (START, TICK_MS, CHOICES, DEFAULT_RISE) भी मिलाए जाते हैं।
चलाओ: python3 tests/alarm_ramp_check.py"""
import os,re,sys,math
H=os.path.dirname(os.path.abspath(__file__));R=os.path.join(H,'..')
kt=open(os.path.join(R,'app/src/main/java/app/learnvault/AlarmRamp.kt'),encoding='utf-8').read()
svc=open(os.path.join(R,'app/src/main/java/app/learnvault/AlarmService.kt'),encoding='utf-8').read()
bad=[]
def chk(c,m):
    print('ok  ' if c else 'FAIL',m)
    if not c: bad.append(m)
START=float(re.search(r'const val START = ([0-9.]+)f',kt).group(1))
TICK=int(re.search(r'const val TICK_MS = (\d+)L',kt).group(1))
DEF=int(re.search(r'const val DEFAULT_RISE = (\d+)',kt).group(1))
CH=[int(x) for x in re.search(r'intArrayOf\(([\d, ]+)\)',kt).group(1).split(',')]
RUNDER=float(re.search(r'RING_UNDER = ([0-9.]+)f',svc).group(1))
def level(el,rise):
    if rise<=0:return 1.0
    f=min(1.0,max(0.0,el/(rise*1000.0)));return START+(1-START)*f
def ring(lv,base):return min(1.0,max(0.0,base*lv))
def steps(rise):return 0 if rise<=0 else math.ceil(rise*1000.0/TICK)
chk(START==0.10 and TICK==500 and DEF==30 and CH==[15,30,60],'स्थिरांक: START 0.10, 500ms क़दम, 30 s डिफ़ॉल्ट, चुनाव 15/30/60 (%s %s %s %s)'%(START,TICK,DEF,CH))
chk(0.05<=RUNDER<=0.2,'रिंगटोन आवाज़ के नीचे: RING_UNDER=%s'%RUNDER)
for r in CH:
    chk(abs(level(0,r)-0.10)<1e-9,'%d s: शुरुआत 10%%'%r)
    chk(abs(level(r*1000,r)-1.0)<1e-9 and level(r*1000*5,r)==1.0,'%d s: ठीक %d सेकंड पर 100%% और उसके बाद 100%% रहता है'%(r,r))
    chk(abs(level(r*500,r)-0.55)<1e-9,'%d s: आधे समय पर 55%%'%r)
    lv=[level(k*TICK,r) for k in range(0,steps(r)+5)]
    chk(all(b>=a for a,b in zip(lv,lv[1:])),'%d s: आवाज़ कभी घटती नहीं'%r)
    chk(all(0<=x<=1 for x in lv),'%d s: हर क़दम 0 से 1 के बीच'%r)
    chk(steps(r)==r*2,'%d s: पूरा चढ़ाव %d क़दम (500ms) में'%(r,r*2))
    chk(max(b-a for a,b in zip(lv,lv[1:]))<=0.9/(r*2)+1e-9,'%d s: एक क़दम में छलाँग %.4f (कोई झटका नहीं)'%(r,0.9/(r*2)))
    voice_always_louder=all(ring(x,RUNDER)<x for x in lv)
    chk(voice_always_louder,'%d s: हर क़दम पर वाक्य रिंगटोन से ऊँचा'%r)
chk(level(0,0)==1.0 and level(123456,0)==1.0 and level(0,-5)==1.0 and steps(0)==0,'rise 0 (डिफ़ॉल्ट और पुराने अलार्म) = शुरू से ही पूरी आवाज़, कोई क़दम नहीं')
chk(ring(level(0,0),RUNDER)==RUNDER,'rise 0: रिंगटोन पहले जितनी (10%) ही')
chk(level(-1000,30)==START,'घड़ी पीछे जाए तो भी 10% से कम नहीं')
# jsonRise का मिलान
def jsonRise(j):
    hasG='gentle' in j;hasR='rise_seconds' in j
    if not hasG and not hasR:return -2
    g=bool(j['gentle']) if hasG else True
    if not g:return 0
    r=j.get('rise_seconds',-1) if hasR else DEF
    return r if r in CH else -1
chk(jsonRise({})==-2,'कुछ नहीं दिया -> NOT_GIVEN (पुराना व्यवहार)')
chk(jsonRise({'gentle':False})==0 and jsonRise({'gentle':False,'rise_seconds':60})==0,'gentle false -> फ़ौरन पूरी')
chk(jsonRise({'gentle':True})==30,'gentle true -> 30 s')
chk(jsonRise({'rise_seconds':15})==15 and jsonRise({'gentle':True,'rise_seconds':60})==60,'सिर्फ़ rise_seconds भी चलता है')
chk(jsonRise({'gentle':True,'rise_seconds':45})==-1 and jsonRise({'rise_seconds':0})==-1,'15/30/60 के अलावा INVALID')
# Kotlin में वही जोड़ मौजूद हैं (रिसाव/सफ़ाई)
chk('removeCallbacksAndMessages(null)' in svc and 'if (!active || riseSec <= 0) return' in svc,'बंद करते ही handler साफ़ और टिक रुकता है')
chk('Alarms.snooze(this, title, speak, 5, riseSec)' in svc,'snooze में वही riseSec आगे जाता है')
chk('if (lv < 1f) handler.postDelayed(this, AlarmRamp.TICK_MS)' in svc,'पूरी आवाज़ पर टिक अपने-आप रुकता है')
print('%d समस्या'%len(bad));sys.exit(1 if bad else 0)
