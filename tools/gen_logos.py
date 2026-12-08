import re,json,os,colorsys
FA='/opt/npm-tools/node_modules/@fortawesome/fontawesome-free/svgs/'
brands={f[:-4] for f in os.listdir(FA+'brands')}; solid={f[:-4] for f in os.listdir(FA+'solid')}
norm=lambda n:re.sub(r'[^a-z0-9]','',n.lower())
bn={norm(b):b for b in brands}
P='src/LearnVault-source/app/src/main/assets/index.html'
s=open(P,encoding='utf-8').read()
i=s.index('const DATA={'); j=s.index('\nconst CATS=DATA.cats',i)
cn=json.loads(s[i+11:j].rstrip(';'))['cn']; names=[c[0] for c in cn]
BI=['YouTube','Claude','Instagram, Facebook and YouTube Share']
alias={'YouTube':'youtube','Claude':'claude','Instagram':'instagram','Facebook':'facebook','Messenger':'facebook-messenger','X (Twitter)':'x-twitter','Twitter':'x-twitter','Microsoft 365':'microsoft','Microsoft Teams':'microsoft','OneDrive':'microsoft','Outlook':'microsoft','Google':'google','Gemini':'google','Gmail':None,'ChatGPT':'openai','OpenAI':'openai','Copilot':'copilot','GitHub Copilot':'github','Wikipedia':'wikipedia-w','Android':'android','Apple Music':'apple','iCloud':'apple','Apple':'apple','Chrome':'chrome','Firefox':'firefox','Edge':'edge','Docker':'docker','Python':'python','Node.js':'node-js','React':'react','Vue':'vuejs','Steam':'steam','Xbox':'xbox','PlayStation':'playstation','WordPress':'wordpress','Wix':'wix','Yelp':'yelp','TikTok':'tiktok','Patreon':'patreon','Kickstarter':'kickstarter','Bitcoin':'bitcoin','Ethereum':'ethereum','Linux':'linux','Ubuntu':'ubuntu','Google Play':'google-play','App Store':'app-store-ios','Atlassian':'atlassian','Behance':'behance','Dribbble':'dribbble','Flickr':'flickr','GitLab':'gitlab','Hacker News':'hacker-news','Stack Overflow':'stack-overflow','Perplexity':None,'Netflix':None,'Canva':None,'Zoom':'zoom'}
brandcol={'youtube':'#FF0000','claude':'#D97757','instagram':'#E4405F','facebook':'#1877F2','facebook-messenger':'#0084FF','whatsapp':'#25D366','telegram':'#26A5E4','spotify':'#1DB954','github':'#24292F','gitlab':'#FC6D26','slack':'#4A154B','notion':'#111111','discord':'#5865F2','linkedin':'#0A66C2','x-twitter':'#111111','google-drive':'#1FA463','google':'#4285F4','reddit':'#FF4500','pinterest':'#E60023','snapchat':'#FFFC00','twitch':'#9146FF','duolingo':'#58CC02','figma':'#F24E1E','dropbox':'#0061FF','paypal':'#003087','stripe':'#635BFF','zoom':'#2D8CFF','trello':'#0052CC','jira':'#0052CC','confluence':'#0052CC','atlassian':'#0052CC','medium':'#111111','tumblr':'#36465D','vimeo':'#1AB7EA','skype':'#00AFF0','microsoft':'#2F6FD0','openai':'#10A37F','amazon':'#FF9900','aws':'#232F3E','ebay':'#E53238','etsy':'#F1641E','shopify':'#7AB55C','airbnb':'#FF5A5F','uber':'#111111','lyft':'#FF00BF','soundcloud':'#FF5500','deezer':'#A238FF','tidal':'#111111','wikipedia-w':'#111111','android':'#3DDC84','apple':'#111111','chrome':'#4285F4','kaggle':'#20BEFF','stack-overflow':'#F48024','hacker-news':'#FF6600','mastodon':'#6364FF','bluesky':'#1185FE','threads':'#111111','viber':'#7360F2','line':'#06C755','quora':'#B92B27','evernote':'#00A82D','mailchimp':'#FFE01B','hubspot':'#FF7A59','salesforce':'#00A1E0','cloudflare':'#F38020','docker':'#2496ED','npm':'#CB3837','freecodecamp':'#0A0A23','leetcode':'#FFA116','hackerrank':'#00EA64','bitbucket':'#0052CC','digitalocean':'#0080FF','strava':'#FC4C02','waze':'#33CCFF','scribd':'#1A7BBA','goodreads':'#553B08','substack':'#FF6719','mattermost':'#0058CC','nextcloud':'#0082C9','obsidian':'#7C3AED','python':'#3776AB','wordpress':'#21759B','steam':'#171A21','xbox':'#107C10','playstation':'#003791','tiktok':'#111111'}
darkglyph={'snapchat','mailchimp','kaggle','hackerrank','waze'}
words=[('calendar','calendar-days','#4285F4'),('gmail','envelope','#EA4335'),('docs','file-lines','#4285F4'),('sheets','table','#0F9D58'),('slides','person-chalkboard','#F4B400'),('keep','lightbulb','#F4B400'),('tasks','list-check','#4285F4'),('to do','list-check','#2F6FD0'),('contacts','address-book','#4285F4'),('photos','image','#EA4335'),('maps','map-location-dot','#34A853'),('classroom','chalkboard-user','#0F9D58'),('meet','video','#00897B'),('forms','clipboard-list','#7248B9'),('translate','language','#4285F4'),('news','newspaper','#4285F4'),('word','file-word','#2B579A'),('excel','file-excel','#217346'),('powerpoint','file-powerpoint','#D24726'),('notes','note-sticky','#F4B400'),('weather','cloud-sun','#2F6FD0')]
def pathof(kind,slug):
    t=open(FA+kind+'/'+slug+'.svg',encoding='utf-8').read(); vb=re.search(r'viewBox="([^"]+)"',t).group(1)
    d=' '.join(re.findall(r'<path[^>]* d="([^"]+)"',t)); return [vb,d]
LOGO={};LOGON={}
def put(name,kind,slug,col):
    key=kind[0]+':'+slug
    if key not in LOGO: LOGO[key]=pathof(kind,slug)
    LOGON[norm(name)]=[key,col,1 if slug in darkglyph else 0]
def hashcol(n):
    h=0
    for ch in n: h=(h*31+ord(ch))%360
    r,g,b=colorsys.hls_to_rgb(h/360,.4,.55); return '#%02x%02x%02x'%(int(r*255),int(g*255),int(b*255))
for n in names+BI:
    if n=='Instagram, Facebook and YouTube Share': put(n,'brands','instagram','#E4405F'); continue
    slug=alias.get(n) if n in alias else bn.get(norm(n))
    if slug and slug in brands: put(n,'brands',slug,brandcol.get(slug) or hashcol(slug)); continue
    if n in alias and alias[n]: continue
    l=n.lower()
    if n.startswith('Google') or n.startswith('Microsoft') or n=='Gmail' or n=='Outlook':
        for w,sl,col in words:
            if re.search(r'\b'+w+r'\b',l) and sl in solid: put(n,'solid',sl,col); break
        else:
            if n=='Gmail' or n=='Outlook': put(n,'solid','envelope','#EA4335' if n=='Gmail' else '#2F6FD0')
print(len(LOGON),'icons;',len(LOGO),'glyphs'); print(sorted(k for k in LOGON)[:300])
code='const LOGO='+json.dumps(LOGO,separators=(',',':'))+';\nconst LOGON='+json.dumps(LOGON,separators=(',',':'))+';\n'
open('logos.js','w').write(code); print(len(code)//1024,'KB')
