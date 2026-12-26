// Игра через интернет без своего сервера: канал room страницы Claude. Правила считает хозяин комнаты, остальные шлют свои кнопки и видят его мир.
const NET={role:null,code:'',slot:0,room:null,lobby:null,run:0,err:'',peers:[],onchange:()=>{}};
{
const r2=v=>Math.round(v*100)/100,ABC='АБВГДЕЖЗИКЛМНПРСТУФХЭЮЯ',LAT='abvgdejziklmnprstufhqxy',MODE=['hold','fly','down','run'],IST=['ground','fly','jump','sofa'];
let evs=[],seq=0,lastSeq=0,j=0,sent=0,mineI=[0,0,0],born=Date.now(),snap=null,seen={},lastRun=-1,ids=1;
NET.init=async()=>{if(NET.lobby)return true;try{if(!window.claude||!claude.use)return false;const r=await Promise.race([claude.use('room'),new Promise(q=>setTimeout(()=>q(null),20000))]);if(!r)return false;NET.lobby=r;return true}catch(e){return false}};
const toLat=c=>[...c].map(x=>LAT[ABC.indexOf(x)]||'z').join('');
NET.fix=c=>[...String(c).toUpperCase().replace(/Ё/g,'Е')].filter(x=>ABC.includes(x)).join('').slice(0,4);
async function enter(code,role,nm){if(NET.room)await NET.leave();NET.room=await NET.lobby.join('bab-'+toLat(code));NET.code=code;NET.role=role;NET.peers=[];born=Date.now();evs=[];snap=null;lastRun=-1;lastSeq=0;seen={};NET.slot=role==='host'?0:-1;
  await NET.room.presence(role==='host'?{h:1,nm,b:born}:{nm,b:born,i:[0,0,0],j:0});
  NET.room.onPeers(ch=>{NET.peers=ch.peers;roster();NET.onchange()},e=>{NET.err=e&&e.code||'';NET.role&&NET.onchange('lost')})}
NET.host=nm=>{let c='';for(let i=0;i<4;i++)c+=ABC[Math.random()*ABC.length|0];return enter(c,'host',nm)};
NET.join=(code,nm)=>enter(code,'guest',nm);
NET.leave=async()=>{const r=NET.room;NET.room=null;NET.role=null;NET.peers=[];NET.code='';if(r)try{await r.leave()}catch(e){}};
const host=()=>NET.peers.find(p=>p.presence&&p.presence.h===1&&!p.sameTab);
// список игроков: хозяин первый, остальные по времени входа, не больше четырёх
function roster(){if(NET.role==='host'){const g=NET.peers.filter(p=>!p.sameTab&&p.kind!=='agent'&&!p.presence.h&&p.presence.b).sort((a,b)=>a.presence.b-b.presence.b||(a.peer<b.peer?-1:1)).slice(0,3);NET.guests=g;NET.np=1+g.length;const sl=g.map(p=>p.peer).join();if(sl!==NET._sl){NET._sl=sl;NET.room&&NET.room.presence({sl:g.map(p=>p.peer)}).catch(()=>{})}}
  else{const h=host(),me=NET.peers.find(p=>p.sameTab);NET.hostHere=!!h;const L=h&&Array.isArray(h.presence.sl)?h.presence.sl:[];NET.slot=me?L.indexOf(me.peer)+1||-1:-1;NET.np=1+L.length;if(h&&h.presence.s)take(h.presence)}}
NET.names=()=>{const nm=p=>String(p&&p.presence&&p.presence.nm||'Игрок').slice(0,14),me=NET.peers.find(p=>p.sameTab);if(NET.role==='host')return[nm(me)+' (вы)',...(NET.guests||[]).map(nm)];const h=host(),L=h&&h.presence.sl||[];return[h?nm(h):'Хозяина нет',...(Array.isArray(L)?L:[]).slice(0,3).map(id=>{const p=NET.peers.find(q=>q.peer===id);return nm(p)+(p&&p.sameTab?' (вы)':'')})]};
// ---- хозяин
NET.inputs=P=>{(NET.guests||[]).forEach((g,i)=>{const q=(NET.peers.find(p=>p.peer===g.peer)||g).presence,a=Array.isArray(q.i)?q.i:[0,0,0],n=v=>{v=+v;return v>1?1:v<-1?-1:v||0};let x=n(a[0]),y=n(a[1]);const l=Math.hypot(x,y);if(l>1){x/=l;y/=l}const jj=+q.j||0,o=seen[g.peer];seen[g.peer]=jj;P[i+1]={x,y,r:0,j:o!=null&&jj>o?1:0}});return P};
NET.event=e=>{if(e.t==='step'||e.t==='conf')return;evs.push([++seq,e.t,r2(e.x||0),r2(e.y||0),r2(e.z||0),typeof e.o==='number'?r2(e.o):e.o??null]);if(evs.length>10)evs.shift()};
NET.send=(S,ps,now)=>{if(!NET.room||now-sent<45)return;sent=now;const near=o=>Math.abs(o.x-S.x)<13;for(const c of S.cars)c.id=c.id||ids++;for(const c of S.bulls)c.id=c.id||ids++;for(const c of S.drops)c.id=c.id||ids++;
  const s={n:S.n,ps:ps?1:0,v:[S.x,S.y,S.a,S.z,S.vx,S.vy,S.w,S.tea,S.t,S.clock,S.mood].map(r2),st:S.state,iv:S.inv>5?1:0,l:S.hp,sl:S.sl?[S.sl.p,S.sl.i,r2(S.sl.t)]:0,cp:S.cp,sy:S.say,g:[S.gr.on,r2(S.gr.x),r2(S.gr.y),r2(S.gr.z),r2(S.gr.b)],
   m:S.m.map(m=>[r2(m.x),r2(m.y),r2(m.z),MODE.indexOf(m.mode),r2(m.dir),m.vr>0?1:0]),c:S.cars.filter(near).map(c=>[c.id,c.x,r2(c.y),c.d,c.v|0,c.k,c.c]),b:S.bulls.map(b=>[b.id,r2(b.x),r2(b.y),b.k,b.st]),
   h:S.hens.map((h,i)=>near(h)?[i,r2(h.x),r2(h.y),r2(h.z),h.f]:0).filter(Boolean).slice(0,14),u:S.stuff.map((o,i)=>near(o)?[i,r2(o.x),r2(o.y),r2(o.z),r2(o.rot),o.k==='coconut'?1:0]:0).filter(Boolean).slice(0,24),it:S.items.map(i=>[IST.indexOf(i.st),r2(i.x),r2(i.y),r2(i.z)]),
   d:S.drops.map(o=>[o.id,r2(o.x),r2(o.y),r2(o.t),o.k,o.w]),f:S.front.map(r2),w:S.wind?[S.wind.on?1:0,S.wind.d]:0,q:S.stat};
  NET.room.presence({s,run:NET.run,e:evs}).catch(()=>{})};
// ---- гость
function take(p){snap={...p.s};snap.run=p.run;snap.e=p.e;if(p.s.v&&NET._h!==(NET._h=JSON.stringify(p.s.v)+p.s.ps))NET._at=performance.now()}
NET.push=(p,now)=>{const a=[r2(p.x),r2(p.y),0];if(p.j)j++;if(p.j||a.some((v,i)=>v!==mineI[i])&&now-sent>30){sent=now;mineI=a;NET.room&&NET.room.presence({i:a,j}).catch(()=>{})}};
NET.wants=()=>snap&&snap.run!==lastRun&&snap.n>=1&&snap.n<=LV.N?(lastRun=snap.run,lastSeq=Math.max(0,...(snap.e||[]).map(e=>e[0])),snap.n):0;
NET.apply=(S,dt)=>{const s=snap;if(!s||s.n!==S.n)return[];const fresh=s!==NET._s;NET._s=s;const q=1-Math.exp(-13*dt),L=(o,k,v)=>{o[k]+=(v-o[k])*(Math.abs(v-o[k])>4?1:q)};
  if(fresh){NET._v=s.v.slice();S.t=s.v[8];S.tea=s.v[7];S.clock+=(s.v[9]-S.clock)*(Math.abs(s.v[9]-S.clock)>.4?1:.2);S.mood=s.v[10];S.inv=s.iv?99:0;S.state=s.st;S.cp=s.cp;S.hp=[...s.l];S.sl=s.sl?{p:s.sl[0],i:s.sl[1],t:s.sl[2]}:null;S.say=s.sy;S.stat={...s.q};S.wind=s.w?{on:s.w[0],d:s.w[1]}:null}else{S.clock+=dt;if(S.sl)S.sl.t+=dt}
  const v=NET._v;v[0]+=v[4]*dt;v[1]+=v[5]*dt;v[2]+=v[6]*dt;S.vx=v[4];S.vy=v[5];L(S,'x',v[0]);L(S,'y',v[1]);L(S,'a',v[2]);L(S,'z',v[3]);const g=S.gr;if(g.on!==s.g[0]&&!s.g[0]){g.x=s.g[1];g.y=s.g[2];g.z=s.g[3]}g.on=s.g[0];L(g,'x',s.g[1]);L(g,'y',s.g[2]);L(g,'z',s.g[3]);L(g,'b',s.g[4]);
  s.m.forEach((a,i)=>{const m=S.m[i],md=MODE[a[3]];m.vr=a[5]?8:-8;if(md==='fly')m.rot+=m.vr*dt;else m.rot=0;m.mode=md;m.dir=a[4];const ox=m.x,oy=m.y;if(md==='hold'){const h=G.hand(i);m.x+=(h[0]-m.x)*Math.min(1,q*2);m.y+=(h[1]-m.y)*Math.min(1,q*2);m.z=S.z*.92}else{L(m,'x',a[0]);L(m,'y',a[1]);L(m,'z',a[2])}const sp=Math.hypot(m.x-ox,m.y-oy)/Math.max(dt,.001);m.sp+=(sp-m.sp)*.2;m.ph+=dt*m.sp*(md==='run'?2.9:3.3)});
  const sync=(arr,list,mk,up)=>{const M=new Map(arr.map(o=>[o.id,o]));return list.map(a=>{let o=M.get(a[0]);if(!o)o=mk(a);up(o,a);return o})};
  S.cars=sync(S.cars,s.c,a=>({id:a[0],x:a[1],y:a[2],d:a[3],v:a[4],k:a[5],c:a[6],ty:a[2]}),(o,a)=>{if(fresh)o.ty=a[2];else o.ty+=o.d*o.v*dt;L(o,'y',o.ty)});
  S.bulls=sync(S.bulls,s.b,a=>({id:a[0],x:a[1],y:a[2],k:a[3],d:-1,ph:0,tx:a[1]}),(o,a)=>{o.st=a[4];if(fresh)o.tx=a[1];else if(o.st==='run')o.tx-=9*dt;L(o,'x',o.tx);L(o,'y',a[2]);o.ph+=dt*13});
  S.drops=sync(S.drops,s.d,a=>({id:a[0],x:a[1],y:a[2],t:a[3],k:a[4],w:a[5]}),(o,a)=>{if(fresh)o.t=a[3];else o.t-=dt});
  for(const a of s.h){const h=S.hens[a[0]];if(!h)continue;const ox=h.x,oy=h.y;L(h,'x',a[1]);L(h,'y',a[2]);L(h,'z',a[3]);h.f=a[4];h.fly=a[3]>.1;const w=Math.hypot(h.x-ox,h.y-oy);h.ph+=w*4;h.vx=w/Math.max(dt,.001)}
  for(const a of s.u){let o=S.stuff[a[0]];if(!o){if(a[5])o=S.stuff[a[0]]={k:'coconut',r:.28,x:a[1],y:a[2],z:a[3],rot:a[4]};else continue}L(o,'x',a[1]);L(o,'y',a[2]);L(o,'z',a[3]);o.rot=a[4]}for(let i=0;i<S.stuff.length;i++)S.stuff[i]=S.stuff[i]||{k:'coconut',r:.28,x:-9,y:0,z:0,rot:0};
  s.it.forEach((a,i)=>{const o=S.items[i],st=IST[a[0]];if(!o)return;if(st==='jump'&&o.st!=='jump'){o.t=0;o.x0=o.x;o.y0=o.y}o.st=st;o.t+=dt;if(st==='jump')o.t=Math.min(o.t,.54);if(st==='fly')o.vx=1;if(st!=='jump'){L(o,'x',a[1]);L(o,'y',a[2]);L(o,'z',a[3])}});
  S.front=[...s.f];for(const D of S.dance)D.y=3.85+D.a*Math.sin(S.clock*D.sp+D.ph);
  const E=[];for(const e of s.e||[])if(e[0]>lastSeq){lastSeq=e[0];E.push({t:e[1],x:e[2],y:e[3],z:e[4],o:e[5]})}return E};
NET.paused=()=>snap?(snap.ps?1:snap.st==='play'&&performance.now()-NET._at>3500?2:0):0;
}
