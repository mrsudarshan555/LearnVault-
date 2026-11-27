/* LearnVault Community v2, Patch-style. Phases 1-6: post types, communities, profiles, projects, tools; post types (discussion, question, poll, showcase), likes, comments, saves, polls. */
(function(){
const KIND={discussion:'Discussion',question:'Question',poll:'Poll',showcase:'Showcase'};
const st={cid:0,tab:'feed',day:'all',nb:0,mb:0,comms:[],wait:0,cur:null,f:'all',k:'discussion',posts:[],ok:false,opts:['',''],prog:30};
const signed=()=>{try{return !!(S.auth&&Android.hasSession())}catch(e){return false}};
const api=(m,p,b)=>LVSRV.call(m,p,b);
const me=()=>{try{return Android.myUid()}catch(e){return''}};
const hash=s=>{let a=0;String(s||'x').split('').forEach(c=>a+=c.charCodeAt(0));return a};
const ago=t=>{const d=(Date.now()-t)/1000;return d<60?'now':d<3600?Math.floor(d/60)+'m':d<86400?Math.floor(d/3600)+'h':Math.floor(d/86400)+'d'};
const AV={sk:['#F3D3B8','#E8B98F','#D39A6B','#B97A4F','#9A603C','#7C4B2E'],hr:['#17110E','#241711','#33201A','#0E0C0C','#3B2A20'],cl:['#FF7A1A','#4F7CFF','#2FA86B','#D94F8A','#7A5AF8','#E5A100','#14A3B8'],bg:['#FDE6D3','#DDEBF9','#E3F1E1','#F8DDE8','#ECE4FA','#FFF1C9']};
function cavSvg(seed,s){const h=hash(seed)*2654435761>>>0,pk=(a,o)=>a[(h>>>o)%a.length],sk=pk(AV.sk,1),hr=pk(AV.hr,4),cl=pk(AV.cl,7),bg=pk(AV.bg,10),st=(h>>>13)%5,bindi=(st===1||st===2||st===4)&&(h>>>16)%3===0,gl=(h>>>18)%5===0;
 const back=st===1?`<path d='M17 30C15 12 49 12 47 30L49 53H15Z' fill='${hr}'/>`:st===3?`<path d='M18 30C17 13 47 13 46 30L47 46H17Z' fill='${hr}'/>`:st===4?`<circle cx='48' cy='36' r='5' fill='${hr}'/>`:'';
 const front=st===0?`<path d='M19.5 29C18 14 46 14 44.5 29C41 22 23 22 19.5 29Z' fill='${hr}'/>`:st===1?`<path d='M19 31C18 15 46 15 45 31C40 22 36 20 32 19C28 20 24 22 19 31Z' fill='${hr}'/>`:st===2?`<circle cx='32' cy='12' r='5.5' fill='${hr}'/><path d='M19.5 29C18 15 46 15 44.5 29C40 22 24 22 19.5 29Z' fill='${hr}'/>`:st===3?`<path d='M19 31C17 14 47 12 45 29C38 24 27 22 19 31Z' fill='${hr}'/>`:`<path d='M19.5 29C18 14 46 14 44.5 29C41 21 23 21 19.5 29Z' fill='${hr}'/>`;
 return `<svg width='${s}' height='${s}' viewBox='0 0 64 64' aria-hidden='true' style='border-radius:50%;flex:none;display:block'><rect width='64' height='64' fill='${bg}'/>${back}<path d='M9 64C9 51 21 47 32 47C43 47 55 51 55 64Z' fill='${cl}'/><rect x='28' y='38' width='8' height='11' rx='3' fill='${sk}'/><ellipse cx='32' cy='30' rx='12' ry='14' fill='${sk}'/>${front}<ellipse cx='27' cy='31' rx='1.4' ry='1.8' fill='#2A1A12'/><ellipse cx='37' cy='31' rx='1.4' ry='1.8' fill='#2A1A12'/><path d='M24.5 27.2Q27 25.8 29.5 27M34.5 27Q37 25.8 39.5 27.2' stroke='${hr}' stroke-width='1.1' fill='none' stroke-linecap='round'/><path d='M28.5 37.5Q32 40.5 35.5 37.5' stroke='#7A3B2E' stroke-width='1.4' fill='none' stroke-linecap='round'/>${bindi?`<circle cx='32' cy='24.2' r='1.1' fill='#D6336C'/>`:''}${gl?`<g stroke='#2A1A12' stroke-width='1' fill='none'><circle cx='27' cy='31' r='4'/><circle cx='37' cy='31' r='4'/><path d='M31 31h2'/></g>`:''}</svg>`}
/* Avatars: my own uid shows my own photo/letter; others show the photo the server has for them (p.photo), else their name's first letter. No stock faces. */
function cav(seed,s,name,photo){
 if(seed&&seed===me())return pav(s);
 const nm=String(name||'').trim(),ph=String(photo||'');
 const base=nm?"<span style='display:grid;place-items:center;width:100%;height:100%;background:linear-gradient(135deg,"+AVC[(nm.charCodeAt(0)||0)%5][0]+","+AVC[(nm.charCodeAt(0)||0)%5][1]+");color:#fff;font-weight:600;font-size:"+Math.round(s*.42)+"px;line-height:1'>"+esc(nm[0].toUpperCase())+"</span>":cavSvg(seed,s);
 const img=/^(https:\/\/|data:image\/jpeg;base64,)/.test(ph)?"<img alt='' loading='lazy' referrerpolicy='no-referrer' src='"+esc(ph)+"' onerror='this.remove()' style='position:absolute;left:0;top:0;width:100%;height:100%;object-fit:cover;border-radius:50%;background:#e6e2dc'>":"";
 return "<span style='position:relative;display:inline-block;width:"+s+"px;height:"+s+"px;border-radius:50%;overflow:hidden;flex:none;vertical-align:middle;line-height:0'>"+base+img+"</span>"}
const css=document.createElement('style');css.textContent=`
.pt{padding-bottom:20px}.pt .row{display:flex;align-items:center;gap:8px}
.pt-chips{display:flex;gap:8px;overflow-x:auto;margin:14px -4px 0;padding:0 4px;scrollbar-width:none}.pt-chips::-webkit-scrollbar{display:none}
.pt-chip{flex:none;height:38px;padding:0 14px;border-radius:999px;background:var(--card);color:var(--ink);font:13px var(--sans)}.pt-chip.on{background:#090909;color:#fff}
.pt-card{margin-top:14px;padding:16px;border-radius:24px;background:var(--card);box-shadow:0 1px 14px rgba(0,0,0,.03)}
.pt-card input,.pt-card textarea{width:100%;box-sizing:border-box;border-radius:14px;padding:11px 13px;margin-top:8px}
.pt-nm{font-size:14px;font-weight:600}.pt-sub{font-size:11.5px;color:var(--grey)}
.pt-bd{display:inline-block;padding:2px 9px;border-radius:99px;background:var(--chip);font-size:11px;margin-left:6px}
.pt-t{font-family:var(--serif);font-size:21px;line-height:1.25;margin:10px 0 0}.pt-b{margin-top:6px;font-size:14.5px;line-height:1.45;white-space:pre-wrap;overflow-wrap:anywhere}
.pt-ft{display:flex;align-items:center;gap:6px;margin-top:12px}.pt-ft button{height:34px;padding:0 11px;border-radius:99px;background:var(--chip);color:var(--ink);font-size:13px}.pt-ft button.on{background:#090909;color:#fff}.pt-ft .sp{flex:1}
.pt-poll{margin-top:10px}.pt-po{position:relative;display:block;width:100%;text-align:left;margin-top:6px;padding:11px 13px;border-radius:14px;background:var(--chip);overflow:hidden;font-size:14px;color:var(--ink)}
.pt-po i{position:absolute;left:0;top:0;bottom:0;background:rgba(80,120,255,.22)}.pt-po span{position:relative;display:flex;justify-content:space-between}.pt-po.me{outline:2px solid #090909}
.pt-bar{height:8px;border-radius:9px;background:var(--chip);margin-top:10px;overflow:hidden}.pt-bar i{display:block;height:100%;background:#2fa86b}
.pt-cm{padding:8px 0;border-bottom:1px solid var(--line);font-size:14px}.pt-cm b{font-size:12.5px}
.pt select{background:var(--chip);color:var(--ink);border:0}
.pt-card .pt-chip{background:var(--chip)}.pt-card .pt-chip.on{background:#090909;color:#fff}
:root{--g1:#FBE4D3;--g2:#E9F0E4;--g3:#DDEBF9;--inb:rgba(255,255,255,.78);--tint:rgba(0,0,0,.05)}
@media (prefers-color-scheme:dark){:root:not([data-theme="light"]){--g1:#2b2320;--g2:#212823;--g3:#1f2631;--inb:rgba(0,0,0,.32);--tint:rgba(255,255,255,.08)}}
:root[data-theme="dark"]{--g1:#2b2320;--g2:#212823;--g3:#1f2631;--inb:rgba(0,0,0,.32);--tint:rgba(255,255,255,.08)}
.pt-ib{position:relative;width:44px;height:44px;border-radius:50%;background:var(--chip);box-shadow:0 1px 10px rgba(0,0,0,.06);display:grid;place-items:center;color:var(--ink)}
.pt-dot{position:absolute;top:-1px;right:-1px;min-width:16px;height:16px;border-radius:9px;background:#e0443a;color:#fff;font:600 10px var(--sans);display:grid;place-items:center;padding:0 3px;box-sizing:border-box}.pt-dot[hidden]{display:none}#pdot{min-width:11px;height:11px;padding:0}
.pt-chip{background:var(--chip);box-shadow:0 1px 8px rgba(0,0,0,.05)}.pt-chip.on{background:#090909;color:#fff}:root[data-theme="dark"] .pt-chip.on{background:#f5f5f5;color:#000}
.pt-g{margin-top:14px;padding:14px;border-radius:30px;background:linear-gradient(135deg,var(--g1) 0%,var(--g2) 55%,var(--g3) 100%);box-shadow:0 1px 14px rgba(0,0,0,.04)}
.pt-in{margin-top:12px;padding:16px;border-radius:22px;background:var(--inb)}
.pt-h{font-family:var(--serif);font-size:23px;line-height:1.2;overflow-wrap:anywhere}.pt-in .pt-b{font-size:14.5px;margin-top:8px}
.pt-lb{font-size:11.5px;color:var(--grey);text-align:left}.pt-lb button{font:inherit;color:inherit;text-decoration:underline}.pt-nm button{font:inherit;color:inherit;text-align:left}
.pt-bm{width:40px;height:40px;border-radius:50%;background:var(--chip);display:grid;place-items:center;color:var(--ink);flex:none}.pt-bm.on{color:#FF7A1A}.pt-bm.on svg{fill:#FF7A1A}
.pt-ft2{display:flex;align-items:center;gap:6px;margin-top:12px}.pt-ft2 button{height:36px;padding:0 13px;border-radius:99px;background:var(--inb);font-size:13px;color:var(--ink)}.pt-ft2 button.on{background:#090909;color:#fff}.pt-ft2 .sp{flex:1}.pt-ft2 .pt-sh{width:36px;padding:0;display:grid;place-items:center}
.pt-in .pt-po{background:var(--tint)}
.pt-fl{display:flex;align-items:center;gap:10px;width:100%;margin-top:12px;padding:10px;border-radius:16px;background:var(--chip);box-shadow:0 1px 8px rgba(0,0,0,.05)}.pt-fi{width:38px;height:38px;border-radius:10px;background:#E5484D;color:#fff;display:grid;place-items:center;font-size:10px;font-weight:700;flex:none}.pt-fl b{display:block;font-size:13.5px;font-weight:500}.pt-fl i{font-style:normal;font-size:11.5px;color:var(--grey)}
.pt-pill{display:block;width:100%;height:50px;border-radius:99px;background:var(--pill);color:var(--pilltext);font-size:15px;font-weight:500;margin-top:14px}.pt-pill.alt{background:var(--chip);color:var(--ink);box-shadow:0 1px 8px rgba(0,0,0,.06)}
.pt-sec{font-family:var(--serif);font-size:21px;margin:24px 4px 0}.pt-ttl{font-family:var(--serif);font-size:30px;margin:6px 4px 2px}
.box .pt-card{box-shadow:none;background:none;padding:0;margin:0}
#ptdr{display:none;position:fixed;inset:0;z-index:80}#ptdr.open{display:block}.ptd-s{position:absolute;inset:0;background:rgba(0,0,0,.38)}
.ptd-p{position:absolute;top:0;bottom:0;left:0;width:82%;max-width:330px;background:#fbfaf8;color:var(--ink);padding:calc(16px + env(safe-area-inset-top,0px)) 14px calc(14px + env(safe-area-inset-bottom,0px));display:flex;flex-direction:column;box-shadow:8px 0 30px rgba(0,0,0,.18);animation:ptdin .22s ease-out}@keyframes ptdin{from{transform:translateX(-30px);opacity:.4}}
:root[data-theme="dark"] .ptd-p{background:#141414}@media (prefers-color-scheme:dark){:root:not([data-theme="light"]) .ptd-p{background:#141414}}
.ptd-sc{flex:1;overflow:auto;min-height:0}.ptd-g{font-size:11.5px;color:var(--grey);margin:14px 8px 4px;text-transform:uppercase;letter-spacing:.06em}
.ptd-i{display:flex;align-items:center;gap:12px;width:100%;padding:11px 10px;border-radius:12px;font-size:14.5px}.ptd-i.on{background:var(--chip)}.ptd-ic{width:20px;height:20px;display:grid;place-items:center;flex:none}.ptd-b{min-width:18px;height:18px;border-radius:9px;background:#e0443a;color:#fff;font:600 10.5px var(--sans);display:grid;place-items:center;padding:0 4px;box-sizing:border-box}.ptd-b[hidden]{display:none}
.pt-pick{display:inline-flex;align-items:center;gap:8px;height:40px;padding:0 14px 0 16px;border-radius:99px;background:var(--chip);border:1px solid rgba(0,0,0,.07);font-size:14px;font-weight:500;color:var(--ink)}
.pt-chip,.pt-ib{border:1px solid rgba(0,0,0,.07)}.pt-chip.on{border-color:transparent}.pt-pill.alt{border:1px solid rgba(0,0,0,.07)}
.pt-chip{display:inline-flex;align-items:center;justify-content:center;white-space:nowrap}.pt-ib svg,.pt-bm svg,.pt-sh svg{display:block}
.pt-dot{position:absolute;top:6px;right:6px;min-width:18px;height:18px;border-radius:9px;background:#e5484d;color:#fff;font:600 11px/18px var(--sans);text-align:center;padding:0 4px}
.pt-dot[hidden]{display:none}
`;document.head.appendChild(css);
const chip=(k,l,on,a)=>`<button class="pt-chip${on?' on':''}" data-p="${a}:${k}">${l}</button>`;
function signCard(){return `<div class='pt-card'><div class='pt-t' style='margin:0'>Sign in to join</div><div class='pt-b'>Posts, polls, likes and comments are shared with everyone, so you need a Google sign-in first.</div><div class='pt-ft'><button class='on' data-p='signin'>Sign in with Google</button></div></div>`}
function composer(){
 const k=st.k;
 return `<div class='pt-card' id='ptc'><div class='pt-chips' style='margin:0 0 4px'>${Object.keys(KIND).map(x=>chip(x,KIND[x],k===x,'kind')).join('')}</div>
 ${commSel()}<input id='ptit' maxlength='80' placeholder='${k==='question'?'Your question':k==='showcase'?'Project name':k==='poll'?'Poll question':'Title'}' autocomplete='off'>
 <textarea id='ptxt' rows='3' maxlength='2000' placeholder='${k==='showcase'?'What it does, what is done so far, what is next…':k==='question'?'Explain your problem, add the error if any…':'Write here…'}' style='resize:none'></textarea>
 ${k==='poll'?st.opts.map((o,i)=>`<input class='ptopt' data-i='${i}' maxlength='60' placeholder='Option ${i+1}' value='${esc(o)}'>`).join('')+(st.opts.length<4?`<div class='pt-ft'><button data-p='addopt'>+ Add option</button></div>`:''):''}
 ${k==='showcase'?`<div class='pt-sub' style='margin-top:10px'>Progress: <b id='ptpv'>${st.prog}</b>%</div><input id='ptpr' type='range' min='0' max='100' value='${st.prog}' style='padding:0'><input id='ptlk' maxlength='200' placeholder='Demo or project link (https://…, optional)' autocomplete='off'>`:''}
 <div id='pfname'></div><div class='pt-ft'><button data-a='attach' aria-label='Attach'>📎 File</button><span class='sp'></span><button class='on' id='ptbtn' data-p='post'>Post</button></div>
 <input type='file' id='pfile' hidden accept='image/*,.pdf,.txt,.md,.csv,.json'></div>`}
function pollHtml(p){const o=p.poll,tot=o.counts.reduce((a,b)=>a+b,0),voted=o.mine>=0;
 return `<div class='pt-poll'>${o.options.map((x,i)=>{const pc=tot?Math.round(o.counts[i]*100/tot):0;return `<button class='pt-po${o.mine===i?' me':''}' data-p='vote:${p.id}:${i}'>${voted?`<i style='width:${pc}%'></i>`:''}<span><em style='font-style:normal'>${esc(x)}</em>${voted?`<b>${pc}%</b>`:''}</span></button>`}).join('')}<div class='pt-sub' style='margin-top:6px'>${tot} vote${tot===1?'':'s'}${voted?'':' · tap to vote'}</div></div>`}
let PSYNC='';
function smallPhoto(src){return new Promise(res=>{if(!/^data:image\//.test(src)){res(src);return}const im=new Image();im.onload=()=>{try{const k=document.createElement('canvas');k.width=k.height=72;k.getContext('2d').drawImage(im,0,0,72,72);res(k.toDataURL('image/jpeg',.72))}catch(e){res('')}};im.onerror=()=>res('');im.src=src})}
async function syncPhoto(){try{const u=String((S.prof&&S.prof.photo)||'');if(!u||!signed())return;const key=u.length+':'+u.slice(-24);if(PSYNC===key)return;PSYNC=key;const ph=/^https:/.test(u)?u:await smallPhoto(u);if(!ph||ph.length>8000){PSYNC='';return}await api('POST','/community/photo',{photo:ph})}catch(e){PSYNC=''}}
async function load(){syncPhoto();try{const sf=['saved','mine','joined','following'].includes(st.f)?st.f:'all';const r=await api('GET','/community/posts?filter='+sf+(st.cid?'&cid='+st.cid:''));st.posts=(r.posts||[]).filter(p=>['all','saved','mine','joined','following'].includes(st.f)||p.kind===st.f);st.ok=true}catch(e){st.ok=true;if(e&&e.status!==401)toast('Could not load, check your internet')}paintList()}
function commSel(){if(st.cid)return `<div class='pt-sub' style='margin-top:6px'>Posting in <b>${esc((st.cur&&st.cur.name)||'this community')}</b></div>`;const j=st.comms.filter(c=>c.joined);return j.length?`<select id='ptcs' style='width:100%;margin-top:8px;border-radius:14px;padding:10px 12px'><option value='0'>Post to everyone</option>${j.map(c=>`<option value='${esc(c.id)}'>${esc(c.name)}</option>`).join('')}</select>`:''}
async function loadComms(){try{const r=await api('GET','/community/list');st.comms=r.communities||[];st.wait=r.wait|0;if(st.cur){const c=st.comms.find(x=>x.id===st.cur.id);if(c){st.cur.n=c.n;st.cur.joined=c.joined}}commsView();cmHead();const s=$('#ptcw');if(s&&!($('#ptit')||{}).value&&!($('#ptxt')||{}).value)s.innerHTML=composer()}catch(e){}}
const SV=d=>`<svg width='20' height='20' viewBox='0 0 24 24' fill='none' stroke='currentColor' stroke-width='1.8' stroke-linecap='round' stroke-linejoin='round'>${d}</svg>`;
const ICN={menu:'<path d="M4 7h16M7 12h10M10 17h4"/>',home:'<path d="M3 11l9-7 9 7v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/>',users:'<circle cx="9" cy="8" r="3.2"/><path d="M3 20c0-3.3 2.7-6 6-6s6 2.7 6 6"/><path d="M16 5.5a3 3 0 0 1 0 5.6M18 14.3c1.8.8 3 2.6 3 4.7"/>',proj:'<path d="M12 3l9 5-9 5-9-5z"/><path d="M3 13l9 5 9-5"/>',cup:'<path d="M8 4h8v5a4 4 0 0 1-8 0z"/><path d="M8 6H4v1a4 4 0 0 0 4 4M16 6h4v1a4 4 0 0 1-4 4M12 13v4M8 21h8M10 17h4"/>',tool:'<rect x="4" y="4" width="6.5" height="6.5" rx="1.5"/><rect x="13.5" y="4" width="6.5" height="6.5" rx="1.5"/><rect x="4" y="13.5" width="6.5" height="6.5" rx="1.5"/><rect x="13.5" y="13.5" width="6.5" height="6.5" rx="1.5"/>',mail:'<rect x="3" y="5" width="18" height="14" rx="2.5"/><path d="M3.5 7l8.5 6 8.5-6"/>',bell:'<path d="M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15z"/><path d="M10 21h4"/>',user:'<circle cx="12" cy="8" r="4"/><path d="M4 21c0-4.4 3.6-8 8-8s8 3.6 8 8"/>',bm:'<path d="M6 4h12v17l-6-4-6 4z"/>',share:'<path d="M4 12v7a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-7M16 6l-4-4-4 4M12 2v13"/>'};
const I=k=>SV(ICN[k]);
const FL={all:'All',following:'Following',discussion:'Discussions',question:'Questions',poll:'Polls',showcase:'Showcase',joined:'My communities',saved:'Saved',mine:'My posts'};
const dayOf=t=>{const a=new Date(t);a.setHours(0,0,0,0);const n=new Date();n.setHours(0,0,0,0);return Math.round((n-a)/864e5)};
function dayStrip(){const o=[['all','All'],['0','Today'],['1','Yesterday']];for(let i=2;i<7;i++){const d=new Date(Date.now()-i*864e5);o.push([String(i),d.getDate()+' '+d.toLocaleString('en',{month:'short'})])}
 return `<div class='pt-chips' id='ptdy'>${o.map(x=>`<button class='pt-chip${String(st.day)===x[0]?' on':''}' data-p='day:${x[0]}'>${x[1]}</button>`).join('')}</div>`}
function dot(){const n=(st.nb|0)+(st.mb|0),e=$('#pbell');if(e){e.hidden=!n;e.textContent=n>9?'9+':n}}
function shell(){return `<div class='screen cmv'><div class='cmhd'><h1>Community</h1><span style='display:flex;gap:10px'><button class='pt-ib' data-p='notifs' aria-label='Notifications'>${I('bell')}<b id='pbell' class='pt-dot' hidden></b></button><button class='pt-ib' data-p='drawer' aria-label='Menu'>${I('menu')}</button></span></div><div id='feed'></div></div>`}
function chips(){}
function cmHead(){const e=$('#pth'),c=st.cur;if(!e)return;e.innerHTML=c?`<div class='pt-g'><button class='pt-lb' style='text-decoration:underline' data-p='back'>← All communities</button><div class='pt-h' style='margin-top:6px'>${esc(c.name)}</div><div class='pt-lb' style='margin-top:2px'>${c.n|0} member${c.n===1?'':'s'}${c.owner?' · by '+esc(c.owner):''}</div>${c.about?`<div class='pt-b' style='margin-top:8px'>${esc(c.about)}</div>`:''}${c.rules?`<div class='pt-lb' style='margin-top:10px'><b>Rules</b></div><div class='pt-b' style='font-size:13px;margin-top:2px'>${esc(c.rules)}</div>`:''}<div class='pt-ft2'><button class='${c.joined?'':'on'}' data-p='join:${esc(c.id)}'>${c.joined?'Leave':'Join'}</button><span class='sp'></span>${c.mine?`<button data-p='cmdel:${esc(c.id)}'>Delete</button>`:''}</div></div>`:''}
function commsView(){const e=$('#ptcm');if(!e)return;
 const cc=c=>`<div class='pt-g qz'><div class='pt-hd'>${cav(c.name,42,c.name)}<div style='flex:1;min-width:0'><div class='pt-lb'>${c.n} member${c.n===1?'':'s'}${c.joined?' · Joined ✓':''}</div><div class='pt-ttl2'>${esc(c.name)}</div></div></div>${c.about?`<div class='pt-b' style='margin-top:8px'>${esc(c.about)}</div>`:''}<button class='pt-pill' data-p='opencm:${esc(c.id)}'>Open</button></div>`;
 const j=st.comms.filter(c=>c.joined),o=st.comms.filter(c=>!c.joined);
 e.innerHTML=`<div class='pt-g'><div class='pt-lb'>Everyone</div><div class='pt-h' style='font-size:22px'>All posts</div><div class='pt-b' style='margin-top:6px'>See what everyone is sharing, across all communities.</div><button class='pt-pill' data-p='tab:feed'>Open</button></div>`+(j.length?`<div class='pt-sec'>Your communities</div>`+j.map(cc).join(''):'')+`<div class='pt-sec'>${j.length?'Popular communities':'Communities'}</div>`+(o.length?o.map(cc).join(''):`<div class='pt-g'><div class='pt-sub'>${st.comms.length?'You have joined all of them.':'No communities yet. Create the first one.'}</div></div>`)+`<button class='pt-pill alt' data-p='newcm'>＋ Create community</button>`}
function card(p){
 const mine=p.uid===me(),fid=p.file&&p.file.id;let fh='';
 if(fid)fh=String(p.file.type||'').indexOf('image/')===0?`<img data-fid='${esc(fid)}' alt='' class='cmimg' style='min-height:120px;background:#e6e2dc;width:100%;border-radius:20px;margin-top:12px;display:block'>`:`<button class='pt-fl' data-a='cmfile:${esc(fid)}'><span class='pt-fi'>${esc((String(p.file.name).split('.').pop()||'file').slice(0,4).toUpperCase())}</span><span style='flex:1;min-width:0;text-align:left'><b>${esc(p.file.name)}</b><i>${p.file.size?'File size: '+(p.file.size>=1048576?(p.file.size/1048576).toFixed(1)+' MB':Math.max(1,Math.round(p.file.size/1024))+' KB'):''}</i></span></button>`;
 const lb=p.cname&&!st.cid?`<button data-p='opencm:${esc(p.cid)}'>${esc(p.cname)}</button>`:esc(KIND[p.kind]||'Discussion');
 const who=`<button data-p='user:${esc(p.uid)}'>${esc(p.name||'Learner')}</button>`;
 const body=(p.text?`<div class='pt-b'>${esc(p.text)}</div>`:'')+fh+(p.poll?pollHtml(p):'')+(p.kind==='showcase'?`<div class='pt-bar'><i style='width:${p.progress|0}%'></i></div><div class='pt-sub' style='margin-top:4px'>${p.progress|0}% done${p.link?` · <a href='${esc(p.link)}' target='_blank' rel='noopener'>Open demo</a>`:''}</div>`:'');
 return `<div class='pt-g' id='pc${esc(p.id)}'><div class='pt-hd'>${cav(p.uid,42,p.name,p.photo)}<div style='flex:1;min-width:0'><div class='pt-lb'>${lb} · ${p.title?who+' · ':''}${ago(p.at)}</div><div class='pt-ttl2'>${p.title?esc(p.title):`<span class='pt-nm'>${who}</span>`}</div></div><button class='pt-bm${p.saved?' on':''}' data-p='save:${esc(p.id)}' aria-label='Save'>${I('bm')}</button></div>
 ${body?`<div class='pt-in'>${body}</div>`:''}
 <div class='pt-ft2'><button class='${p.liked?'on':''}' data-p='like:${esc(p.id)}'>${p.liked?'♥':'♡'} ${p.likes|0}</button><button data-p='com:${esc(p.id)}'>💬 ${p.ncom|0}</button><span class='sp'></span>${mine?`<button data-p='del:${esc(p.id)}' aria-label='Delete'>🗑</button>`:`<button data-p='more:${esc(p.id)}:${esc(p.uid)}' aria-label='More'>⋯</button>`}<button class='pt-sh' data-p='share:${esc(p.id)}' aria-label='Share'>${I('share')}</button></div></div>`}
function paintList(){const l=$('#ptl');if(!l)return;const v=st.day==='all'?st.posts:st.posts.filter(p=>dayOf(p.at)===+st.day);
 l.innerHTML=v.length?v.map(card).join(''):`<div class='pt-g'><div class='pt-sub'>${st.ok?(st.day!=='all'?'No posts on this day.':st.f==='saved'?'Nothing saved yet.':'No posts yet. Be the first to share.'):'Loading…'}</div></div>`;if(typeof cmLoadImgs==='function')cmLoadImgs()}
function build(){const f=$('#feed');if(!f)return;
 if(!signed()){f.innerHTML=signCard();return}
 const T={proj:'Projects',champ:'Champions',tools:'Tools'};
 if(T[st.tab]){f.innerHTML=`<div class='pt'><button class='pt-lb' style='text-decoration:underline' data-p='tab:comm'>← Communities</button><div class='pt-ttl'>${T[st.tab]}</div><div id='pv'></div></div>`;st.tab==='proj'?projView():st.tab==='champ'?champView():toolsView();bell();return}
 if(st.tab==='comm'&&!st.cid){f.innerHTML=`<div class='pt'><div class='pt-sub' style='margin:4px 4px 0'>Choose a community to see what people are sharing there.</div><div id='ptcm'></div></div>`;commsView();loadComms();bell();return}
 const canPost=!st.cid||(st.cur&&st.cur.joined);
 f.innerHTML=`<div class='pt'>${st.cid?`<div id='pth'></div>`:`<div class='row' style='justify-content:space-between;margin:2px 0'><button class='pt-pick' data-p='pick'><span>Everyone</span><svg width='14' height='14' viewBox='0 0 24 24' fill='none' stroke='currentColor' stroke-width='2.2' stroke-linecap='round' stroke-linejoin='round'><path d='M6 9l6 6 6-6'/></svg></button><span class='pt-sub'>${esc(FL[st.f]||'All')}</span></div>`}${dayStrip()}${canPost?`<button class='pt-pill' data-p='newpost' style='height:46px;margin-top:2px'>＋ New post</button>`:`<div class='pt-g'><div class='pt-sub'>Join this community to post.</div></div>`}<div id='ptl'></div></div>`;
 cmHead();paintList();load();loadComms();bell()}
async function bell(){msgBadge();try{const r=await api('GET','/community/notifs');st.nb=r.unseen|0;dot()}catch(x){}}
async function msgBadge(){try{const r=await api('GET','/community/unread');st.mb=r.n|0;dot()}catch(x){}}
function drawerHtml(){const t=st.tab,it=(act,ic,lb,on,bd)=>`<button class='ptd-i${on?' on':''}' data-p='${act}'><span class='ptd-ic'>${ic?I(ic):''}</span><span style='flex:1;text-align:left'>${lb}</span>${bd||''}</button>`,
 bd=(id,n)=>`<b class='ptd-b' id='${id}'${n?'':' hidden'}>${n>9?'9+':n||''}</b>`;
 return `<div class='ptd-s' data-p='dclose'></div><div class='ptd-p'><div class='row' style='justify-content:space-between;margin-bottom:6px'><div class='serif' style='font-size:22px'>Community</div><button class='pt-ib' style='width:34px;height:34px;font-size:22px' data-p='dclose' aria-label='Close'>×</button></div><div class='ptd-sc'>
 <div class='ptd-g'>Browse</div>${it('dnav:comm','users','Communities',t==='comm')}${it('dnav:feed','home','Home feed',t==='feed'&&!st.cid)}${it('dnav:proj','proj','Projects',t==='proj')}${it('dnav:champ','cup','Champions',t==='champ')}${it('dnav:tools','tool','Tools',t==='tools')}
 <div class='ptd-g'>Feed</div>${Object.keys(FL).map(k=>it('dflt:'+k,'',FL[k],t==='feed'&&st.f===k)).join('')}
 <div class='ptd-g'>You</div>${it('dme:user','user','My profile',false)}</div></div>`}

{const c2=document.createElement('style');c2.id='pt2css';c2.textContent=`
.cmv{background:radial-gradient(75% 28% at 100% 0%,rgba(222,236,226,.55),transparent 70%),radial-gradient(80% 30% at 0% 100%,rgba(250,228,205,.5),transparent 70%)}
.cmv .cmhd{height:auto;margin:8px 0 2px;padding:4px 0}.cmv .cmhd h1{font-family:var(--serif);font-weight:400;font-size:28px;letter-spacing:-.2px;margin:0;color:var(--ink)}
.cmv .pt-ib{width:46px;height:46px;background:#fff;border:0;box-shadow:0 6px 18px rgba(0,0,0,.06),0 0 0 1px rgba(0,0,0,.03)}
.pt-chips{gap:8px;margin:12px -16px 0;padding:0 16px 6px}
.pt-chip{height:40px;padding:0 17px;font:500 14px var(--sans);background:#fff;border:0;box-shadow:0 2px 10px rgba(0,0,0,.035)}
.pt-chip.on{background:#0b0b0b;color:#fff;box-shadow:0 6px 16px rgba(0,0,0,.18)}
.pt-g{margin-top:16px;padding:16px;border-radius:30px;background:radial-gradient(120% 72% at 10% 0%,#FBE8D6 0%,rgba(251,232,214,0) 62%),radial-gradient(90% 60% at 100% 4%,#E4EBDC 0%,rgba(228,235,220,0) 66%),#fbfbfa;border:1px solid rgba(255,255,255,.85);box-shadow:0 12px 34px rgba(30,30,20,.06)}
.pt-g.qz{background:linear-gradient(115deg,#F8D9CC 0%,#FFF 50%,#D3E8F6 100%)}
.pt-hd{display:flex;align-items:center;gap:12px}.pt-hd .pt-lb{font-size:12px;color:#7a7a7a;line-height:1.3}
.pt-ttl2{font-family:var(--serif);font-size:18px;line-height:1.2;color:#111;margin-top:3px;overflow-wrap:anywhere}.pt-ttl2 .pt-nm{font:inherit;font-weight:400}.pt-ttl2 .pt-nm button{font:inherit}
.pt-bm{width:42px;height:42px;background:linear-gradient(145deg,#fff,#fff3e8);box-shadow:0 4px 14px rgba(255,150,60,.13);color:#F08A3C}.pt-bm.on{color:#F08A3C}.pt-bm.on svg{fill:#F08A3C}
.pt-in{margin-top:14px;padding:16px;border-radius:28px;background:#f5f5f4}
.pt-in .pt-b{font-family:var(--serif);font-size:20px;line-height:1.27;color:#141414;margin-top:0}
.pt-fl{background:#fff;padding:9px;border-radius:18px;gap:12px;box-shadow:0 2px 12px rgba(0,0,0,.04);margin-top:14px}
.pt-fi{width:46px;height:46px;border-radius:13px;background:#fbefef;color:#E5484D;font-size:11px;font-weight:700}
.pt-fl b{display:block;font:500 13.5px var(--sans);color:#1b1b1b;overflow-wrap:anywhere}.pt-fl i{display:block;font:normal 11px var(--sans);color:#8a8a8a;margin-top:2px}
.pt-ft2{margin-top:12px;gap:2px;padding:0 2px}
.pt-ft2 button[data-p^=like],.pt-ft2 button[data-p^=com],.pt-ft2 button[data-p^=del],.pt-ft2 button[data-p^=more],.pt-ft2 button.pt-sh{background:transparent;height:34px;padding:0 10px;color:#777;font-size:12.5px;border-radius:99px}
.pt-ft2 button[data-p^=like].on{background:transparent;color:#E5484D}.pt-ft2 button.pt-sh{width:36px;padding:0;display:grid;place-items:center}
.pt-pill{height:46px;background:#0a0a0a;color:#fff;font-size:14.5px;box-shadow:0 8px 20px rgba(0,0,0,.2)}.pt-pill.alt{background:#fff;color:#111;box-shadow:0 2px 12px rgba(0,0,0,.05)}
.pt-sec{font-family:var(--serif);font-size:20px;margin:26px 4px 0;color:var(--ink)}
:root[data-theme="dark"] .cmv{background:none}
:root[data-theme="dark"] .pt-g{background:linear-gradient(135deg,#2b2320,#212823 60%,#1f2631);border-color:rgba(255,255,255,.06);box-shadow:none}
:root[data-theme="dark"] .pt-g.qz{background:linear-gradient(115deg,#35261f,#1b1b1b 50%,#1d2a36)}
:root[data-theme="dark"] .pt-in{background:rgba(0,0,0,.3)}:root[data-theme="dark"] .pt-in .pt-b,:root[data-theme="dark"] .pt-ttl2,:root[data-theme="dark"] .pt-fl b{color:#f1f1f1}
:root[data-theme="dark"] .pt-fl,:root[data-theme="dark"] .pt-chip,:root[data-theme="dark"] .cmv .pt-ib{background:#1d1d1d;color:#eee}:root[data-theme="dark"] .pt-chip.on{background:#f5f5f5;color:#000}
:root[data-theme="dark"] .pt-pill{background:#f5f5f5;color:#000}
`;document.head.appendChild(c2)}
window.community=shell;window.feed=build;
function sheet(h){const d=$('#dlg');d.innerHTML=`<div class='box tmenu' style='max-height:80vh;overflow:auto'>${h}<button class='pill full' data-a='dlgno' style='margin-top:14px;background:var(--chip);color:var(--ink);box-shadow:none;border:1px solid var(--line)'>Close</button></div>`;d.classList.add('open')}
async function openCom(id){sheet(`<div class='serif' style='font-size:22px'>Comments</div><div id='ptcl' class='pt-sub' style='margin-top:8px'>Loading…</div><div class='row' style='margin-top:10px'><input id='ptci' maxlength='500' placeholder='Write a comment…' style='flex:1;min-width:0;border-radius:14px;padding:11px 13px'><button class='pt-chip on' data-p='csend:${id}'>Send</button></div>`);
 try{const r=await api('GET','/community/comments/'+id),m=me();$('#ptcl').innerHTML=(r.comments||[]).length?r.comments.map(c=>`<div class='pt-cm'><b>${esc(c.name||'Learner')}</b> <span class='pt-sub'>${ago(c.at)}</span>${c.uid===m?` <button class='pt-sub' data-p='cdel:${id}:${c.id}'>delete</button>`:''}<div>${esc(c.text)}</div></div>`).join(''):'No comments yet.'}catch(e){const c=$('#ptcl');if(c)c.textContent='Could not load comments'}}
const upd=(id,fn)=>{const p=st.posts.find(x=>x.id===id);if(p){fn(p);const e=$('#pc'+id);if(e){e.outerHTML=card(p);if(typeof cmLoadImgs==='function')cmLoadImgs()}}};
async function doPost(){const ti=($('#ptit')||{}).value.trim(),t=($('#ptxt')||{}).value.trim(),k=st.k;
 if(!t&&!ti&&!FILE){toast('Write something first');return}
 const body={kind:k,title:ti||t.split('\n')[0].slice(0,50),text:t};body.cid=st.cid||(+(($('#ptcs')||{}).value))||0;
 if(k==='poll'){const o=[...document.querySelectorAll('.ptopt')].map(x=>x.value.trim()).filter(Boolean);if(o.length<2){toast('Add at least 2 options');return}body.poll=o}
 if(k==='showcase'){body.progress=+($('#ptpr')||{}).value||0;body.link=($('#ptlk')||{}).value.trim()}
 const b=$('#ptbtn');b.disabled=true;
 try{if(FILE){try{body.file=await cmPrepFile(FILE)}catch(e){toast(typeof e==='string'?e:'Could not read the file');b.disabled=false;return}}
  await api('POST','/community/post',body);FILE=null;st.opts=['',''];st.prog=30;toast('Posted');$('#dlg').classList.remove('open');showFile();st.f='all';await load()}
 catch(e){const er=e&&e.body&&e.body.error;toast(er==='not_member'?'Join this community first':er==='daily_limit'?'Daily post limit reached':er==='file_too_big'?'File is too big (max 700 KB)':'Could not post, try again')}
 const b2=$('#ptbtn');if(b2)b2.disabled=false}
/* Phase 3: profile, follow, notifications. Phase 4: project pages, tools. */
const STAT=['Idea','Building','Testing','Launched'],TCAT=['AI','Dev tools','Free offers','Study','Design','Other'];
const tabs=()=>chip('feed','Feed',st.tab==='feed','tab')+chip('comm','Communities',st.tab==='comm','tab')+chip('proj','Projects',st.tab==='proj','tab')+chip('champ','Champions',st.tab==='champ','tab')+chip('tools','Tools',st.tab==='tools','tab');
const close=()=>$('#dlg').classList.remove('open');
const fld='width:100%;box-sizing:border-box;margin-top:8px;border-radius:14px;padding:10px 12px';
async function openInbox(){sheet(`<div class='serif' style='font-size:22px'>Messages</div><div id='pil' class='pt-sub' style='margin-top:8px'>Loading…</div>`);
 try{const r=await api('GET','/community/threads'),l=r.threads||[];$('#pil').innerHTML=l.length?l.map(t=>`<button class='opt' data-p='chat:${esc(t.uid)}' style='${t.unseen?'font-weight:600':''}'><span class='row'>${cav(t.uid,32,t.name,t.photo)}<span style='flex:1;min-width:0'>${esc(t.name||'Learner')}<span class='pt-sub' style='display:block;font-weight:400;overflow:hidden;text-overflow:ellipsis;white-space:nowrap'>${t.mine?'You: ':''}${esc(t.last)}</span></span><span class='pt-sub'>${ago(t.at)}${t.unseen?' · '+t.unseen:''}</span></span></button>`).join(''):'No messages yet. Open a profile and tap Message.'}catch(x){$('#pil').textContent='Could not load'}}
const bub=m=>m.kind==='collab'?`<div class='pt-card' style='box-shadow:none;background:var(--chip);margin:8px 0'><div class='pt-nm'>🤝 Collaboration request</div><div class='pt-sub'>${m.mine?'You asked to join':'Wants to join'} <b>${esc(m.ptitle||'a project')}</b></div>${m.body?`<div class='pt-b'>${esc(m.body)}</div>`:''}</div>`:`<div style='display:flex;justify-content:${m.mine?'flex-end':'flex-start'};margin:6px 0'><div style='max-width:80%;padding:9px 13px;border-radius:16px;background:${m.mine?'#090909':'var(--chip)'};color:${m.mine?'#fff':'var(--ink)'};white-space:pre-wrap;overflow-wrap:anywhere;font-size:14px'>${esc(m.body)}</div></div>`;
async function chatPaint(uid){const e=$('#pch');if(!e)return;
 try{const r=await api('GET','/community/messages/'+uid);e.innerHTML=`<div class='row'>${cav(uid,36,r.name,r.photo)}<div class='serif' style='font-size:22px'>${esc(r.name||'Learner')}</div></div><div id='pcm' style='max-height:45vh;overflow:auto;margin-top:8px'>${r.messages.length?r.messages.map(bub).join(''):`<div class='pt-sub'>Say hello 👋</div>`}</div>${r.blocked?`<div class='pt-sub' style='margin-top:8px'>You cannot message this person.</div>`:`<div class='row' style='margin-top:10px'><input id='pci' maxlength='1000' placeholder='Write a message…' style='flex:1;min-width:0;border-radius:14px;padding:11px 13px'><button class='pt-chip on' data-p='msgsend:${esc(uid)}'>Send</button></div>`}`;
  const c=$('#pcm');if(c)c.scrollTop=c.scrollHeight;msgBadge()}catch(x){e.textContent='Could not open this chat'}}
async function openNotifs(){sheet(`<div class='serif' style='font-size:22px'>Notifications</div><div id='pnl' class='pt-sub' style='margin-top:8px'>Loading…</div>`);
 try{const [r,t]=await Promise.all([api('GET','/community/notifs'),api('GET','/community/threads').catch(()=>({threads:[]}))]),l=r.notifs||[],th=t.threads||[];
  const mh=th.length?`<div class='ptd-g' style='margin:6px 0 2px'>Messages</div>`+th.slice(0,6).map(x=>`<button class='opt' data-p='chat:${esc(x.uid)}' style='${x.unseen?'font-weight:600':''}'><span class='row'>${cav(x.uid,32,x.name,x.photo)}<span style='flex:1;min-width:0;text-align:left'>${esc(x.name||'Learner')}<span class='pt-sub' style='display:block;font-weight:400;overflow:hidden;text-overflow:ellipsis;white-space:nowrap'>${x.mine?'You: ':''}${esc(x.last)}</span></span><span class='pt-sub'>${ago(x.at)}${x.unseen?' · '+x.unseen:''}</span></span></button>`).join(''):'';
  const ah=l.length?`<div class='ptd-g' style='margin:10px 0 2px'>Activity</div>`+l.map(n=>`<div class='pt-cm' data-p='user:${esc(n.actor)}' style='cursor:pointer;${n.seen?'':'font-weight:600'}'><b>${esc(n.name||'Someone')}</b> ${n.kind==='like'?'liked your post':n.kind==='comment'?'commented on your post':'started following you'} <span class='pt-sub'>${ago(n.at)}</span></div>`).join(''):'';
  $('#pnl').innerHTML=(mh+ah)||'Nothing yet. Messages, likes, comments and new followers show up here.';
  if(r.unseen){await api('POST','/community/notifs/seen',{});st.nb=0;dot()}}catch(x){$('#pnl').textContent='Could not load'}}
async function openUser(uid){sheet(`<div id='pu' class='pt-sub'>Loading…</div>`);
 try{const u=await api('GET','/community/user/'+uid);
  $('#pu').outerHTML=`<div class='row'>${cav(u.uid,52,u.name,u.photo)}<div style='flex:1;min-width:0'><div class='serif' style='font-size:22px'>${esc(u.name||'Learner')}</div><div class='pt-sub'>${u.posts} posts · ${u.followers} followers · ${u.following} following</div></div></div>
  ${u.public||u.mine?(u.bio?`<div class='pt-b'>${esc(u.bio)}</div>`:''):`<div class='pt-sub' style='margin-top:10px'>This profile is private.</div>`}
  ${u.mine?`<input id='pbio' maxlength='200' placeholder='Write your bio' value='${esc(u.bio)}' style='${fld}'><label class='pt-sub' style='display:flex;gap:8px;margin-top:8px'><input type='checkbox' id='ppub' ${u.public?'checked':''}> Public profile (others can see your bio and projects)</label><div class='pt-ft'><button class='on' data-p='savebio'>Save</button></div>`:`<div class='pt-ft'><button class='${u.isFollowing?'':'on'}' data-p='follow:${esc(u.uid)}'>${u.isFollowing?'Following ✓':'Follow'}</button><button data-p='chat:${esc(u.uid)}'>✉️ Message</button></div>`}
  ${(u.projects||[]).length?`<div class='pt-sub' style='margin-top:12px'>Projects</div>`+u.projects.map(p=>`<button class='pt-po' data-p='proj:${esc(p.id)}'><span><b>${esc(p.title)}</b><span>${esc(p.status)} · ${p.progress}%</span></span></button>`).join(''):''}`;trophyRoom(uid)}
 catch(x){$('#pu').textContent='Could not load this profile'}}
const projCard=p=>`<div class='pt-card' data-p='proj:${esc(p.id)}' style='cursor:pointer'><div class='pt-nm'>${esc(p.title)}<span class='pt-bd'>${esc(p.status)}</span></div><div class='pt-sub'>${esc(p.name||'Learner')}${p.tech?' · '+esc(p.tech):''} · ${ago(p.at)}</div>${p.about?`<div class='pt-b'>${esc(p.about.slice(0,140))}</div>`:''}<div class='pt-bar'><i style='width:${p.progress|0}%'></i></div></div>`;
async function champView(){const e=$('#pv');if(!e)return;e.innerHTML=`<div class='pt-card'><div class='pt-sub'>Loading…</div></div>`;
 try{st.ch=await api('GET','/community/champ');paintChamp()}catch(x){e.innerHTML=`<div class='pt-card'><div class='pt-sub'>Could not load.</div></div>`}}
function paintChamp(){const e=$('#pv'),r=st.ch;if(!e||!r)return;const c=r.cats.includes(st.cc)?st.cc:r.cats[0];st.cc=c;
 const list=r.entries.filter(x=>x.cat===c),voted=r.myvotes[c];
 e.innerHTML=`<div class='pt-card'><div class='pt-t' style='margin:0'>🏆 Championship</div><div class='pt-sub'>${esc(r.month)} · ${r.daysLeft} day${r.daysLeft===1?'':'s'} left · one vote per category</div><div class='pt-b' style='font-size:13px'>Enter a project in a category. Everyone gets one vote in each category. The most votes at month end makes that month's Verified Champion, and the trophy stays on the profile for good.</div></div>
 <div class='pt-chips'>${r.cats.map((x,i)=>`<button class='pt-chip${x===c?' on':''}' data-p='ccat:${i}'>${esc(x)}</button>`).join('')}</div>
 <div class='pt-ft' style='margin-top:12px'><button class='on' data-p='center'>Enter ${esc(c)}</button></div>
 ${list.length?list.map((x,i)=>`<div class='pt-card'><div class='row'><div class='serif' style='font-size:24px;width:30px'>${i+1}</div><div style='flex:1;min-width:0'><div class='pt-nm'>${esc(x.title||'Project')}${x.status?`<span class='pt-bd'>${esc(x.status)}</span>`:''}</div><div class='pt-sub'>by <button class='pt-sub' style='text-decoration:underline' data-p='user:${esc(x.uid)}'>${esc(x.name||'Learner')}</button> · ${x.votes} vote${x.votes===1?'':'s'}</div></div><button class='pt-chip${String(voted)===x.id?' on':''}' data-p='cvote:${esc(x.id)}'${voted||x.uid===me()?' disabled style="opacity:.55"':''}>${String(voted)===x.id?'Voted ✓':x.uid===me()?'Yours':'Vote'}</button></div></div>`).join(''):`<div class='pt-card'><div class='pt-sub'>No entries in ${esc(c)} yet. Be the first.</div></div>`}
 ${r.winners.length?`<div class='pt-sub' style='margin-top:16px'>✅ Verified Champions, ${esc(r.winnersMonth)}</div>`+r.winners.map(w=>`<div class='pt-card'><div class='pt-nm'>🏅 ${esc(w.cat)}</div><div class='pt-sub'><button class='pt-sub' style='text-decoration:underline' data-p='user:${esc(w.uid)}'>${esc(w.name||'Learner')}</button> · ${esc(w.title)} · ${w.votes} vote${w.votes===1?'':'s'}</div></div>`).join(''):''}`}
async function enterChamp(){const c=st.cc;sheet(`<div class='serif' style='font-size:22px'>Enter ${esc(c)}</div><div id='pcl' class='pt-sub' style='margin-top:8px'>Loading your projects…</div>`);
 try{const r=await api('GET','/community/projects?uid='+me());$('#pcl').innerHTML=(r.projects||[]).length?`<div class='pt-sub' style='margin-bottom:6px'>Pick the project to enter. You can enter up to 3 categories a month.</div>`+r.projects.map(p=>`<button class='opt' data-p='center2:${esc(p.id)}'>${esc(p.title)} · ${esc(p.status)}</button>`).join(''):'You need a project first. Add one in the Projects tab.'}catch(x){$('#pcl').textContent='Could not load'}}
async function trophyRoom(uid){try{const t=await api('GET','/community/trophies/'+uid);const box=document.querySelector('#dlg .box');if(!box||t.private||!(t.monthly.length||t.yearly.length))return;
 const d=document.createElement('div');d.innerHTML=`<div class='pt-sub' style='margin-top:14px'>🏆 Trophy room</div>`+t.yearly.map(y=>`<div class='pt-cm'>🥇 <b>${esc(y.year)} Yearly Winner</b>, ${esc(y.cat)} · ${y.wins} monthly win${y.wins===1?'':'s'}</div>`).join('')+t.monthly.map(x=>`<div class='pt-cm'>🏅 <b>${esc(x.month)}</b> Verified Champion, ${esc(x.cat)}${x.title?' · '+esc(x.title):''}</div>`).join('');
 const b=box.querySelector('[data-a="dlgno"]');box.insertBefore(d,b||null)}catch(x){}}
async function projView(){const e=$('#pv');if(!e)return;
 e.innerHTML=`<div class='pt-ft' style='margin-top:12px'><button class='on' data-p='newproj'>+ New project</button><button data-p='myproj'>${st.mp?'All projects':'My projects'}</button></div><div id='ppl'><div class='pt-card'><div class='pt-sub'>Loading…</div></div></div>`;
 try{const r=await api('GET','/community/projects'+(st.mp?'?uid='+me():''));$('#ppl').innerHTML=(r.projects||[]).length?r.projects.map(projCard).join(''):`<div class='pt-card'><div class='pt-sub'>No projects yet. Add yours.</div></div>`}catch(x){$('#ppl').innerHTML=`<div class='pt-card'><div class='pt-sub'>Could not load.</div></div>`}}
async function openProj(id){sheet(`<div id='pp' class='pt-sub'>Loading…</div>`);
 try{const p=await api('GET','/community/project/'+id);
  $('#pp').outerHTML=`<div class='serif' style='font-size:22px'>${esc(p.title)}</div><div class='pt-sub'><button class='pt-sub' style='text-decoration:underline' data-p='user:${esc(p.uid)}'>${esc(p.name||'Learner')}</button> · ${esc(p.status)}${p.tech?' · '+esc(p.tech):''}</div>
  <div class='pt-bar'><i style='width:${p.progress}%'></i></div><div class='pt-sub' style='margin-top:4px'>${p.progress}% done${p.link?` · <a href='${esc(p.link)}' target='_blank' rel='noopener'>Demo / link</a>`:''} · ${p.open?'Open source':'Private'}</div>
  ${p.about?`<div class='pt-b'>${esc(p.about)}</div>`:''}
  ${p.mine?'':`<div class='pt-ft'><button class='on' data-p='collab:${esc(p.id)}:${esc(p.uid)}'>🤝 Collaborate</button><button data-p='chat:${esc(p.uid)}'>✉️ Message owner</button></div>`}
  ${p.mine?`<div class='pt-card' style='box-shadow:none;background:var(--chip)'><select id='pus' style='${fld};margin-top:0'>${STAT.map(s=>`<option${s===p.status?' selected':''}>${s}</option>`).join('')}</select><div class='pt-sub' style='margin-top:8px'>Progress: <b id='pupv'>${p.progress}</b>%</div><input id='pupr' type='range' min='0' max='100' value='${p.progress}' style='padding:0'><input id='pubd' maxlength='500' placeholder='What did you do today?'><div class='pt-ft'><button class='on' data-p='projupd:${esc(p.id)}'>Post update</button><span class='sp'></span><button data-p='projdel:${esc(p.id)}' aria-label='Delete'>🗑</button></div></div>`:''}
  <div class='pt-sub' style='margin-top:12px'>Updates</div>${(p.updates||[]).length?p.updates.map(u=>`<div class='pt-cm'>${esc(u.body)} <span class='pt-sub'>${ago(u.at)}</span></div>`).join(''):`<div class='pt-sub'>No updates yet.</div>`}`}
 catch(x){$('#pp').textContent='Could not open this project'}}
function newProj(){sheet(`<div class='serif' style='font-size:22px'>New project</div><input id='nptit' maxlength='80' placeholder='Project name' style='${fld}'><textarea id='npab' rows='3' maxlength='1000' placeholder='What is it about?' style='${fld};resize:none'></textarea><select id='npst' style='${fld}'>${STAT.map(s=>`<option>${s}</option>`).join('')}</select><div class='pt-sub' style='margin-top:8px'>Progress: <b id='nppv'>0</b>%</div><input id='nppr' type='range' min='0' max='100' value='0' style='padding:0'><input id='nptec' maxlength='100' placeholder='Tech used (e.g. Kotlin, Notion)' style='${fld}'><input id='nplk' maxlength='200' placeholder='Demo link (https://…)' style='${fld}'><label class='pt-sub' style='display:flex;gap:8px;margin-top:8px'><input type='checkbox' id='npop' checked> Open source (untick for private)</label><div class='pt-ft'><button class='on' data-p='projmake'>Create</button></div>`)}
async function toolsView(){const e=$('#pv');if(!e)return;
 e.innerHTML=`<div class='pt-chips'>${['All',...TCAT].map(c=>`<button class='pt-chip${(st.tc||'')===(c==='All'?'':c)?' on':''}' data-p='tcat:${c==='All'?'':esc(c)}'>${esc(c)}</button>`).join('')}</div><div class='pt-card'><input id='tq' maxlength='40' placeholder='Search tools' value='${esc(st.tq||'')}' style='margin:0'><div class='pt-ft'><button class='on' data-p='newtool'>+ Add a tool</button></div></div><div id='tll'></div>`;loadTools()}
async function loadTools(){const l=$('#tll');if(!l)return;
 try{const r=await api('GET','/community/tools?cat='+encodeURIComponent(st.tc||'')+'&q='+encodeURIComponent(st.tq||''));
  l.innerHTML=(r.tools||[]).length?r.tools.map(t=>`<div class='pt-card'><div class='pt-nm'>${esc(t.title)}<span class='pt-bd'>${esc(t.category)}</span></div>${t.about?`<div class='pt-b'>${esc(t.about)}</div>`:''}<div class='pt-ft'><a href='${esc(t.link)}' target='_blank' rel='noopener' class='pt-sub' style='text-decoration:underline'>Open link</a><span class='pt-sub'>by ${esc(t.name||'Learner')}</span><span class='sp'></span>${t.mine?`<button data-p='tooldel:${esc(t.id)}' aria-label='Delete'>🗑</button>`:''}</div></div>`).join(''):`<div class='pt-card'><div class='pt-sub'>No tools here yet. Add the first one.</div></div>`}catch(x){l.innerHTML=`<div class='pt-card'><div class='pt-sub'>Could not load.</div></div>`}}
function newTool(){sheet(`<div class='serif' style='font-size:22px'>Add a tool</div><input id='ntt' maxlength='60' placeholder='Tool name' style='${fld}'><select id='ntc' style='${fld}'>${TCAT.map(c=>`<option>${c}</option>`).join('')}</select><input id='ntl' maxlength='200' placeholder='Link (https://…)' style='${fld}'><input id='nta' maxlength='200' placeholder='What is it good for?' style='${fld}'><div class='pt-ft'><button class='on' data-p='toolmake'>Add</button></div>`)}
document.addEventListener('click',async e=>{const b=e.target.closest('[data-p]');if(!b)return;const m=b.dataset.p.split(':'),a=m[0],id=m[1],x=m[2];
 try{
 if(a==='notifs')openNotifs();
 else if(a==='user')openUser(id);
 else if(a==='follow'){const r=await api('POST','/community/follow',{uid:id});toast(r.on?'Following':'Unfollowed');openUser(id)}
 else if(a==='savebio'){await api('POST','/community/bio',{bio:$('#pbio').value.trim(),public:$('#ppub').checked});toast('Saved')}
 else if(a==='proj')openProj(id);
 else if(a==='myproj'){st.mp=!st.mp;projView()}
 else if(a==='newproj')newProj();
 else if(a==='projmake'){try{await api('POST','/community/project',{title:$('#nptit').value.trim(),about:$('#npab').value.trim(),status:$('#npst').value,progress:+$('#nppr').value,tech:$('#nptec').value.trim(),link:$('#nplk').value.trim(),open:$('#npop').checked});close();toast('Project added');projView()}catch(x){const s=x&&x.body&&x.body.error;toast(s==='bad_title'?'Give it a name (3+ letters)':s==='limit'?'Project limit reached':'Could not save')}}
 else if(a==='projupd'){await api('POST','/community/project/update',{id,status:$('#pus').value,progress:+$('#pupr').value,body:$('#pubd').value.trim()});toast('Updated');openProj(id);projView()}
 else if(a==='projdel')ask('Delete this project?','Its updates are removed too.','Delete',async()=>{try{await api('DELETE','/community/project/'+id);close();toast('Deleted');projView()}catch(x){toast('Could not delete')}});
 else if(a==='tcat'){st.tc=id||'';toolsView()}
 else if(a==='newtool')newTool();
 else if(a==='toolmake'){try{await api('POST','/community/tool',{title:$('#ntt').value.trim(),category:$('#ntc').value,link:$('#ntl').value.trim(),about:$('#nta').value.trim()});close();toast('Tool added');loadTools()}catch(x){const s=x&&x.body&&x.body.error;toast(s==='daily_limit'?'Daily limit reached':'Add a name and an https:// link')}}
 else if(a==='inbox')openInbox();
 else if(a==='chat'){sheet(`<div id='pch' class='pt-sub'>Loading…</div>`);chatPaint(id)}
 else if(a==='msgsend'){const i=$('#pci'),t=i&&i.value.trim();if(!t)return;try{await api('POST','/community/message',{to:id,body:t});chatPaint(id)}catch(x){const s=x&&x.body&&x.body.error;toast(s==='daily_limit'?'Daily message limit reached':s==='blocked'?'You cannot message this person':'Could not send')}}
 else if(a==='collab')sheet(`<div class='serif' style='font-size:22px'>Collaborate</div><div class='pt-sub' style='margin-top:6px'>Tell the owner how you can help. They get it as a message.</div><textarea id='cbn' rows='3' maxlength='300' placeholder='I can help with the UI design…' style='${fld};resize:none'></textarea><div class='pt-ft'><button class='on' data-p='collabsend:${esc(id)}:${esc(x)}'>Send request</button></div>`);
 else if(a==='collabsend'){try{await api('POST','/community/collab',{project_id:id,note:$('#cbn').value.trim()});toast('Request sent');sheet(`<div id='pch' class='pt-sub'>Loading…</div>`);chatPaint(x)}catch(er){const s=er&&er.body&&er.body.error;toast(s==='already_sent'?'You already sent a request recently':s==='own_project'?'This is your project':'Could not send')}}
 else if(a==='drawer'){const d=$('#ptdr');d.innerHTML=drawerHtml();d.classList.add('open')}
 else if(a==='dclose'){$('#ptdr').classList.remove('open')}
 else if(a==='dnav'){$('#ptdr').classList.remove('open');st.tab=id;st.cid=0;st.cur=null;st.f='all';st.day='all';build()}
 else if(a==='dflt'){$('#ptdr').classList.remove('open');st.tab='feed';st.cid=0;st.cur=null;st.f=id;st.day='all';build()}
 else if(a==='dme'){$('#ptdr').classList.remove('open');id==='inbox'?openInbox():id==='notifs'?openNotifs():openUser(me())}
 else if(a==='day'){st.day=id;const e=$('#ptdy');if(e)e.outerHTML=dayStrip();paintList()}
 else if(a==='newpost'){sheet(`<div class='pt'><div id='ptcw'>${composer()}</div></div>`)}
 else if(a==='share'){const p=st.posts.find(x=>x.id===id);if(p){const t=(p.title||'')+(p.text?'\n'+p.text:'');try{if(navigator.share)await navigator.share({title:p.title||'LearnVault',text:t});else{await navigator.clipboard.writeText(t);toast('Copied')}}catch(er){}}}
 else if(a==='pick'){const j=st.comms.filter(c=>c.joined),o=st.comms.filter(c=>!c.joined),rw=c=>`<button class='opt' data-p='opencm:${esc(c.id)}'><span class='row'>${cav(c.name,30,c.name)}<span style='flex:1;text-align:left'>${esc(c.name)}<span class='pt-sub' style='display:block'>${c.n} member${c.n===1?'':'s'}${c.joined?' · Joined':''}</span></span></span></button>`;
  sheet(`<div class='serif' style='font-size:22px'>Choose a community</div><button class='opt' data-p='tab:feed' style='text-align:left'><b>Everyone</b><span class='pt-sub' style='display:block'>All posts from all communities</span></button>${j.length?`<div class='ptd-g' style='margin:10px 0 2px'>Your communities</div>`+j.map(rw).join(''):''}${o.length?`<div class='ptd-g' style='margin:10px 0 2px'>More communities</div>`+o.map(rw).join(''):''}<button class='opt' data-p='newcm'>＋ Create community</button>`)}
 else if(a==='ccat'){st.cc=st.ch.cats[+id];paintChamp()}
 else if(a==='center')enterChamp();
 else if(a==='center2'){try{await api('POST','/community/champ/enter',{project_id:id,cat:st.cc});close();toast('Entered');champView()}catch(x){const s=x&&x.body&&x.body.error;toast(s==='already_entered'?'You already entered this category':s==='limit'?'Up to 3 entries a month':'Could not enter')}}
 else if(a==='cvote'){try{await api('POST','/community/champ/vote',{entry_id:id});toast('Vote counted');champView()}catch(x){const s=x&&x.body&&x.body.error;toast(s==='already_voted'?'You already voted in this category':s==='own_entry'?'You cannot vote for your own project':'Could not vote')}}
 else if(a==='tooldel'){await api('DELETE','/community/tool/'+id);loadTools()}
 }catch(x){toast('Something went wrong, try again')}},true);
document.addEventListener('input',e=>{const t=e.target;if(!t)return;
 if(t.id==='nppr'||t.id==='pupr'){const v=$(t.id==='nppr'?'#nppv':'#pupv');if(v)v.textContent=t.value}
 if(t.id==='tq'){st.tq=t.value.trim();clearTimeout(st.tt);st.tt=setTimeout(loadTools,350)}});
document.addEventListener('click',async e=>{const b=e.target.closest('[data-p]');if(!b)return;const m=b.dataset.p.split(':'),a=m[0],id=m[1],x=m[2];
 try{
 if(a==='flt'){st.f=id;chips();st.ok=false;paintList();load()}
 else if(a==='kind'){st.k=id;$('#ptcw').innerHTML=composer()}
 else if(a==='addopt'){st.opts=[...document.querySelectorAll('.ptopt')].map(i=>i.value);if(st.opts.length<4)st.opts.push('');$('#ptcw').innerHTML=composer()}
 else if(a==='post')doPost();
 else if(a==='tab'){$('#dlg').classList.remove('open');st.tab=id;st.cid=0;st.cur=null;st.f='all';build()}
 else if(a==='opencm'){$('#dlg').classList.remove('open');st.cid=id;st.cur=st.comms.find(c=>c.id===id)||{id,name:'…',n:0};st.f='all';st.tab='comm';st.posts=[];st.ok=false;try{st.cur=await api('GET','/community/c/'+id)}catch(er){toast('Could not open it');st.cid=0;st.cur=null}build()}
 else if(a==='back'){st.cid=0;st.cur=null;st.tab='comm';st.f='all';build()}
 else if(a==='join'){const r=await api('POST','/community/join',{id});toast(r.joined?'Joined':'Left');if(st.cid&&st.cur){st.cur.joined=r.joined;st.cur.n=r.n;build()}else loadComms()}
 else if(a==='newcm'){if(st.wait>0){toast('You can create a community after '+Math.ceil(st.wait/86400000)+' more day(s)');return}sheet(`<div class='serif' style='font-size:22px'>New community</div><input id='cmn' maxlength='30' placeholder='Name (3 to 30 letters or numbers)' style='width:100%;box-sizing:border-box;margin-top:10px;border-radius:14px;padding:11px 13px'><input id='cma' maxlength='200' placeholder='What is it about?' style='width:100%;box-sizing:border-box;margin-top:8px;border-radius:14px;padding:11px 13px'><textarea id='cmr' rows='3' maxlength='500' placeholder='Rules, one per line' style='width:100%;box-sizing:border-box;margin-top:8px;border-radius:14px;padding:11px 13px;resize:none'></textarea><div class='pt-ft'><button class='on' data-p='cmcreate'>Create</button></div>`)}
 else if(a==='cmcreate'){const nm=$('#cmn').value.trim();try{await api('POST','/community/create',{name:nm,about:$('#cma').value.trim(),rules:$('#cmr').value.trim()});$('#dlg').classList.remove('open');toast('Community created');loadComms()}catch(er){const s=er&&er.body&&er.body.error;toast(s==='name_taken'?'This name is taken':s==='too_new'?'New accounts must wait 3 days':s==='bad_name'?'Name: 3 to 30 letters or numbers':s==='limit'?'You can create up to 3 communities':'Could not create')}}
 else if(a==='cmdel'){ask('Delete this community?','Members are removed. Posts stay but leave the community.','Delete',async()=>{try{await api('DELETE','/community/c/'+id);st.cid=0;st.cur=null;st.tab='comm';build();toast('Deleted')}catch(er){toast('Could not delete')}})}
 else if(a==='signin'){try{Android.googleSignIn()}catch(er){toast('Sign in from Settings')}}
 else if(a==='like'||a==='save'){const r=await api('POST','/community/'+a,{id});upd(id,p=>{if(a==='like'){p.liked=r.on;p.likes=r.n}else p.saved=r.on});if(a==='save'&&st.f==='saved'&&!r.on){st.posts=st.posts.filter(p=>p.id!==id);paintList()}}
 else if(a==='vote'){const r=await api('POST','/community/vote',{id,opt:+x});upd(id,p=>{p.poll.counts=r.counts;p.poll.mine=r.mine})}
 else if(a==='com')openCom(id);
 else if(a==='csend'){const i=$('#ptci'),t=i&&i.value.trim();if(!t)return;await api('POST','/community/comment',{id,text:t});upd(id,p=>p.ncom=(p.ncom|0)+1);openCom(id)}
 else if(a==='cdel'){await api('DELETE','/community/comment/'+x);upd(id,p=>p.ncom=Math.max(0,(p.ncom|0)-1));openCom(id)}
 else if(a==='del'){ask('Delete this post?','It is removed for everyone, with its comments.','Delete',async()=>{try{await api('DELETE','/community/post/'+id);st.posts=st.posts.filter(p=>p.id!==id);paintList();toast('Deleted')}catch(er){toast('Could not delete')}})}
 else if(a==='more'){const mine=x===me();sheet(`<div class='serif' style='font-size:22px;margin-bottom:6px'>Options</div>${mine?'':`<button class='opt' data-p='rep:${id}'>Report this post</button><button class='opt' data-p='blk:${x}'>Block this user</button>`}${mine?`<div class='pt-sub'>This is your post.</div>`:''}`)}
 else if(a==='rep'){$('#dlg').classList.remove('open');await api('POST','/community/report',{id});st.posts=st.posts.filter(p=>p.id!==id);paintList();toast('Reported. Thank you')}
 else if(a==='blk'){$('#dlg').classList.remove('open');await api('POST','/community/block',{uid:id});st.posts=st.posts.filter(p=>p.uid!==id);paintList();toast('User blocked')}
 }catch(er){const s=er&&er.body&&er.body.error;toast(s==='daily_limit'?'Daily limit reached':'Something went wrong, try again')}
},true);
document.addEventListener('input',e=>{if(e.target&&e.target.id==='ptpr'){st.prog=+e.target.value;const v=$('#ptpv');if(v)v.textContent=e.target.value}});
{const dr=document.createElement('div');dr.id='ptdr';document.body.appendChild(dr)}
try{if(S.auth&&S.tab==='community')render()}catch(e){}
})();
