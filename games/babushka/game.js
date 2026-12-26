// Экран, управление, меню. Правила живут в sim.js.
{
const $=i=>document.getElementById(i),cv=$('c'),cx=cv.getContext('2d',{alpha:false}),PI=Math.PI,SN=.7660444,CS=.6427876;
const clamp=(v,a,b)=>v<a?a:v>b?b:v,rnd=(a,b)=>a+Math.random()*(b-a),pick=a=>a[Math.random()*a.length|0];
const touch=matchMedia('(pointer:coarse)').matches||!!window.APP&&navigator.maxTouchPoints>0,PC=['#ff5a4f','#2f8fe0','#f2a81d','#2f9c62'];
let save={};try{save=JSON.parse(localStorage.getItem('babushka-1'))||{}}catch(e){}const keep=()=>{try{localStorage.setItem('babushka-1',JSON.stringify(save))}catch(e){}};
const IM={},src=p=>(window.INLINE&&INLINE[p])||'img/'+p;
let S=null,mode='menu',W=0,H=0,sc=1,oy=0,sceneH=0,Q=1,cam=8,shake=0,np=1,level=1,parts=[],pops=[],hz=.42,tm=0,gb=[],paper;
function load(){return fetchImgs(ATLAS.sheets,q=>$('lb').style.width=q*100+'%')}
function fetchImgs(L,pr){L=L.filter(p=>!IM[p]);let n=0;return Promise.all(L.map(p=>new Promise(r=>{const i=new Image();i.onload=i.onerror=()=>{IM[p]=i;++n;pr&&pr(n/L.length);r()};i.src=src(p)})))}
function size(){W=innerWidth;H=innerHeight;const port=H>W*1.15,d=Math.min(devicePixelRatio||1,2)*Q;sceneH=port?Math.min(H*.66,W*1.42):H;oy=port?Math.min(84,H*.1):0;sc=sceneH/960;cv.width=W*d|0;cv.height=H*d|0;cv._d=d;$('hint').style.bottom=port?H-oy-sceneH+10+'px':touch&&np===2&&!NET.role?'106px':'18px'}
addEventListener('resize',size);
const X=x=>x*100,Y=(y,z=0)=>(8.5-y*SN-z*CS)*100;
function sp(n,x,y,z=0,o){const f=ATLAS.f[n];if(!f)return;const im=IM[ATLAS.sheets[f[0]]],px=X(x),py=Y(y,z);if(!o){cx.drawImage(im,f[1],f[2],f[3],f[4],px-f[5],py-f[6],f[3],f[4]);return}
  cx.save();cx.translate(px,py);if(o.piv)cx.translate(0,-o.piv);if(o.rot)cx.rotate(o.rot);cx.scale((o.flip?-1:1)*(o.s||1)*(o.sx||1),(o.s||1)*(o.sy||1));if(o.a!=null)cx.globalAlpha=o.a;cx.drawImage(im,f[1],f[2],f[3],f[4],-f[5],-f[6]+(o.piv||0),f[3],f[4]);cx.restore()}
// мягкая тень
const sh=document.createElement('canvas');sh.width=sh.height=64;{const g=sh.getContext('2d'),r=g.createRadialGradient(32,32,4,32,32,31);r.addColorStop(0,'rgba(45,25,60,.5)');r.addColorStop(.6,'rgba(45,25,60,.36)');r.addColorStop(1,'rgba(45,25,60,0)');g.fillStyle=r;g.fillRect(0,0,64,64)}
const sr=document.createElement('canvas');sr.width=200;sr.height=100;{const g=sr.getContext('2d');for(let i=0;i<14;i++){g.fillStyle='rgba(45,25,60,.04)';g.beginPath();const k=i*1.7;g.roundRect?g.roundRect(4+k,4+k,192-2*k,92-2*k,26):g.rect(4+k,4+k,192-2*k,92-2*k);g.fill()}}
const shad=(x,y,rx,ry,z=0,a=1)=>{const k=1/(1+z*.35);cx.globalAlpha=a*k;cx.drawImage(sh,X(x+.10+z*.45)-rx*100*k,Y(y+.05+z*.28)-ry*76*k,rx*200*k,ry*152*k);cx.globalAlpha=1};
function puff(x,y,z,n,c,o={}){if(parts.length>260)return;for(let i=0;i<n;i++)parts.push({x:x+rnd(-.2,.2),y:y+rnd(-.1,.1),z:z+rnd(0,.2),vx:rnd(-1,1)*(o.v||1.6),vy:rnd(-1,1)*(o.v||1.6)*.6,vz:rnd(.4,1)*(o.up||2),g:o.g??3,c:Array.isArray(c)?pick(c):c,r:rnd(.6,1.2)*(o.r||.13),t:0,l:rnd(.6,1.1)*(o.l||.6),k:o.k||0,rot:rnd(0,6)})}
const pop=(x,y,z,t,c)=>pops.push({x,y,z,t:0,s:t,c:c||'#fff'});
const CONF=['#ff5a4f','#ffd447','#4fb0e8','#8cc63f','#ff8fb8'];
const buzz=n=>{try{navigator.vibrate&&navigator.vibrate(n)}catch(e){}};
function events(E){for(const e of E){SND.play(e.t,e.o);const{x,y,z}=e;
  switch(e.t){case'step':S.foam?puff(x,y,0,2,'#fff',{r:.12}):puff(x,y,0,1,'rgba(255,246,227,.75)',{r:.09,up:1,l:.4});break;
  case'bump':shake=Math.max(shake,e.o*2.2);puff(x,y,z,6,'#fff6e3',{r:.14});buzz(15);break;
  case'tea':puff(S.x,S.y,1.6,Math.min(12,3+e.o),'#b9601f',{r:.06,up:4.2,g:12,v:1.8,l:.9});pop(S.x+1.7,S.y,1.2,'−'+Math.round(e.o)+'% чая','#ffd9b0');break;
  case'splash':shake=16;for(let i=0;i<26;i++)puff(x,y,.1,1,e.o?['#d8f3ff','#7cc8f0','#fff']:['#b8b2d2','#8d86ad'],{r:.17,v:3,up:7,g:10,l:1.1});pop(x,y,2.2,e.o?'ПЛЮХ!':'В ЯМУ!','#bff0ff');buzz(60);break;
  case'peck':puff(x,y,z,6,'#fff',{r:.08,up:3});pop(x,y,1.3,e.o==='crab'?'ЩИП!':e.o==='alien'?'ПИ-У!':'КУСЬ!','#ffd447');break;case'honk':pop(x,y,1.3,'!','#ff5a4f');break;
  case'boom':puff(x,y,z,e.o==='meteor'?16:6,e.o==='meteor'?['#ff9a2e','#ffd447','#8d86ad']:'#fff6e3',{r:.17,v:3.4,up:4});if(e.o==='meteor')shake=Math.max(shake,8);break;
  case'smash':puff(x,y,z,20,'#fff',{r:.22,v:4,up:4,g:7});pop(x,y,1.8,'ПУФ!','#fff');break;case'wave':puff(x,y,.2,8,'#fff',{r:.14,v:3});break;
  case'crash':shake=22;puff(x,y,z,16,'#fff6e3',{r:.24,v:4,l:.8});puff(x,y,1,9,'#ffd447',{r:.17,v:4,up:5,g:9,k:2,l:1.1});pop(x,y,2.2,e.o==='bull'?'БОДНУЛ!':e.o==='snowball'?'ЗАКАТАЛ!':'БА-БАХ!','#ffd447');buzz(80);break;
  case'hop':puff(x,y,0,8,'#fff6e3',{v:2.6});break;case'land':puff(x,y,0,7,'#fff6e3',{v:2.6});shake=Math.max(shake,3);break;case'thud':puff(x,y,0,5,'#fff6e3');break;
  case'hen':puff(x,y,z,8,'#fff',{r:.08,up:3,g:2,l:1.1});break;case'item':puff(x,y,z,8,'#ffd447',{k:2,up:4,g:6,r:.12});pop(x,y,1.4,'+ '+G.ITNAME[e.o],'#ffd447');break;
  case'ole':pop(x,y,3,'ОЛЕ! +4% чая','#ffd447');puff(x,y,1,14,CONF,{k:1,up:6,g:7,l:1.3,v:3});break;case'bale':puff(x,y,z,14,'#e9b949',{r:.09,v:3});pop(x,y,1.8,'БУМ!','#ffd447');break;
  case'conf':if(Math.random()<.2)puff(x,y,z,3,CONF,{k:1,up:4,g:6,l:1});break;case'ahh':S.m[e.o].sn=1.5;break;case'choo':S.m[e.o].sn=0;pop(x,y,1.9,'АПЧХИ!','#bff0ff');puff(x,y,1.2,8,'#dff7ff',{r:.07,v:3});break;
  case'cp':pop(x,y,3,e.o===-2?'Привал! Все снова в строю':e.o<0?'Привал! +1 жизнь':'Привал! +'+e.o+'% чая','#c9ffb0');break;
  case'slap':{const m=S.m[e.o];m.hit=1.1;shake=Math.max(shake,14);{const d=x<S.x?-1.1:1.1;pop(x+d,y,1.5,'ШЛЁП!','#fff');pop(x+d,y,.8,'−1 жизнь','#ff7d8f')};puff(x,y,z,12,'#ffd447',{k:2,r:.13,v:4,up:4});$('hp').classList.remove('hit');void $('hp').offsetWidth;$('hp').classList.add('hit');buzz(90);break}case'out':pop(x,y,2.9,'Наказан до привала!','#ffd447');break;case'warn':pop(x,y,3.2,'!','#ff5a4f');break;case'refill':pop(x,y,2.6,'Новая чашка!','#c9ffb0');break;
  case'grab':pop(x,y,1.9,'Держу!',PC[who(e.o)]);puff(x,y,.2,6,'#fff6e3',{r:.1});break;case'oops':shake=Math.max(shake,10);pop(x,y,1.6,'ОЙ!','#ffd447');puff(x,y,z,10,'#fff6e3',{r:.14,v:3});buzz(40);break;case'kick':puff(x,y,z,4,e.o==='melon'||e.o==='pumpkin'?'#ff5a4f':'#fff6e3',{r:.08});break;case'sit':puff(x,y,z,6,'#fff6e3');break;
  case'win':puff(x,y,2,60,CONF,{k:1,up:9,g:7,l:2.2,v:5});break}}
  }
const SKY=[['#8fc6e6','#7ab650'],['#8ec25a','#8ec25a'],['#2f9ec9','#38a9d9'],['#e6ebf5','#e6ebf5'],['#1b1836','#aaa3cf']],TW={vhome:1,field:1,river:1,mud:1,vroad:1,bhome:2,sand:2,tide:2,pier:2,broad:2,shome:3,ice:3,hill:3,svil:3,sroad:3,mhome:4,crater:4,dust:4,base:4,mroad:4},W_=x=>TW[S.L.K[clamp(x/16|0,0,S.L.K.length-1)]]||0;
// чьи грузчики бегут к дивану: на общем экране все, по сети только свой
const mine=()=>{const l=G.leads(S.np);return NET.role&&S.np>1?(NET.slot>=0&&l[NET.slot]!=null&&!G.out(NET.slot)?[l[NET.slot]]:[]):G.live()},onFoot=m=>S.state==='play'&&(m.mode==='down'||m.mode==='run');
function aim(vw,wide){const F=mine().map(i=>S.m[i]).filter(m=>m.mode!=='hold');if(!F.length||S.state!=='play')return S.x+(wide?S.dir*1.6:S.dir*.5);const a=F.map(m=>m.x),lo=Math.min(...a),hi=Math.max(...a),c=(Math.min(lo,S.x)+Math.max(hi,S.x))/2,e=Math.max(.2,vw/2-.8);return hi-lo<2*e?clamp(c,hi-e,lo+e):(lo+hi)/2}
function draw(dt){const d=cv._d;cx.setTransform(1,0,0,1,0,0);{const c=S?SKY[W_(S.x)]:SKY[0];cx.fillStyle=c[0];cx.fillRect(0,0,cv.width,cv.height/2);cx.fillStyle=c[1];cx.fillRect(0,cv.height/2,cv.width,cv.height/2)}if(!S)return;
  const vw=W/sc/100,wide=vw>13,tx=clamp(aim(vw,wide),vw/2,Math.max(vw/2,S.L.len-vw/2));cam+=(tx-cam)*(1-Math.exp(-5*dt));shake*=Math.exp(-7*dt);
  const sx=shake>.3?rnd(-1,1)*shake:0,sy=shake>.3?rnd(-1,1)*shake:0,k=sc*d;cx.setTransform(k,0,0,k,(W/2/sc-cam*100+sx)*k,(oy/sc+sy)*k);cx.save();cx.beginPath();cx.rect(cam*100-vw*50-40,0,vw*100+80,960);cx.clip();
  const L=cam-vw/2-1,R=cam+vw/2+1;for(let i=Math.max(0,L/16|0);i<=Math.min(S.L.K.length-1,R/16|0);i++){const g=IM[`t_${S.L.K[i]}.webp`];if(g&&g.width){if(S.L.flip[i]){cx.save();cx.translate((i+1)*1600,0);cx.scale(-1,1);cx.drawImage(g,0,-1,1601,962);cx.restore()}else cx.drawImage(g,i*1600,-1,1601,962)}}
  const see=(x,m=3)=>x>L-m&&x<R+m,Z=[];
  // прилив
  S.L.tide.forEach((q,i)=>{const f=S.front[i];if(f<-.3||!see(q.a+8,10))return;const y=x=>f+.14*Math.sin(x*1.7+tm*2)+.08*Math.sin(x*3.1-tm*3);cx.beginPath();cx.moveTo(X(q.a),Y(-1.3));for(let x=q.a;x<=q.b;x+=.4)cx.lineTo(X(x),Y(y(x)));cx.lineTo(X(q.b),Y(-1.3));cx.closePath();cx.fillStyle='rgba(56,169,217,.62)';cx.fill();cx.beginPath();for(let x=q.a;x<=q.b;x+=.4)cx.lineTo(X(x),Y(y(x)));cx.lineWidth=15;cx.lineJoin='round';cx.strokeStyle='rgba(255,255,255,.9)';cx.stroke();cx.lineWidth=5;cx.strokeStyle='rgba(255,255,255,.45)';cx.beginPath();for(let x=q.a;x<=q.b;x+=.4)cx.lineTo(X(x),Y(y(x)-.7));cx.stroke()});
  // куда упадёт
  for(const o of S.drops){const q=1-o.t/1.35;cx.save();cx.translate(X(o.x),Y(o.y));cx.scale(1,SN);cx.fillStyle=`rgba(255,60,50,${.14+.22*q})`;cx.beginPath();cx.arc(0,0,o.w*100*q,0,7);cx.fill();cx.strokeStyle='rgba(255,60,50,.9)';cx.lineWidth=7;cx.beginPath();cx.arc(0,0,o.w*100,0,7);cx.stroke();cx.restore()}
  // полоса быка
  for(const b of S.bulls)if(b.st==='wait'){cx.fillStyle=`rgba(255,60,50,${.20+.12*Math.sin(tm*18)})`;cx.fillRect(X(L),Y(b.y+.5),X(R-L),100*SN)}
  if(S.state==='play'){const gx=S.L.goal;if(see(gx)){cx.save();cx.translate(X(gx),Y(4,2.4+.15*Math.sin(tm*4)));cx.fillStyle='#e8437f';cx.strokeStyle='#fff';cx.lineWidth=7;cx.beginPath();cx.moveTo(0,34);cx.lineTo(-30,-4);cx.lineTo(-13,-4);cx.lineTo(-13,-40);cx.lineTo(13,-40);cx.lineTo(13,-4);cx.lineTo(30,-4);cx.closePath();cx.stroke();cx.fill();cx.restore()}}
  const hold=S.m.filter(m=>m.mode==='hold').length;hz+=((hold>1?.42:0)-hz)*(1-Math.exp(-9*dt));const bz=S.z+hz+Math.abs(Math.sin(S.m[0].ph))*.03*Math.min(1,S.m[0].sp);
  // тени
  {const q=1/(1+S.z*.25);cx.save();cx.translate(X(S.x+.12+S.z*.45),Y(S.y+.06+S.z*.28));cx.scale(q,SN*q);cx.rotate(-S.a);cx.globalAlpha=q;cx.drawImage(sr,-175,-78,350,156);cx.restore()}
  for(const m of S.m)shad(m.x,m.y,.42,.34,m.z);for(const h of S.hens)if(see(h.x))shad(h.x,h.y,.32,.26,h.z);for(const o of S.stuff)if(see(o.x))shad(o.x,o.y,o.r*1.25,o.r,o.z);
  for(const c of S.cars)if(see(c.x))shad(c.x,c.y,1.35,2.35,0,.95);for(const b of S.bulls)shad(b.x,b.y,1.4,.75);for(const D of S.dance)if(see(D.x))for(let i=0;i<D.n;i++)shad(D.x,D.y+(i-(D.n-1)/2)*.95,.4,.32);
  if(!S.gr.on)shad(S.gr.x,S.gr.y,.7,.55,S.gr.z*.4);
  for(const it of S.items)if(it.st==='ground'&&see(it.x)){shad(it.x,it.y,.36,.28);cx.save();cx.translate(X(it.x),Y(it.y));cx.scale(1,SN);cx.strokeStyle=`rgba(255,230,120,${.6+.3*Math.sin(tm*5)})`;cx.lineWidth=7;cx.beginPath();cx.arc(0,0,52+5*Math.sin(tm*5),0,7);cx.stroke();cx.restore()}
  if(S.np>1&&S.state==='play')for(const m of S.m){const p=who(m.i);if(NET.role&&p===NET.slot){cx.save();cx.translate(X(m.x),Y(m.y,1.95+.08*Math.sin(tm*6)));cx.fillStyle=PC[p];cx.strokeStyle='#fff';cx.lineWidth=5;cx.beginPath();cx.moveTo(0,16);cx.lineTo(-15,-8);cx.lineTo(15,-8);cx.closePath();cx.stroke();cx.fill();cx.restore()}cx.save();cx.translate(X(m.x),Y(m.y));cx.scale(1,SN);cx.strokeStyle=PC[p];cx.lineWidth=8;cx.beginPath();cx.arc(0,0,40,0,7);cx.stroke();cx.restore()}
  // место у дивана, куда бежать
  for(const i of mine()){const m=S.m[i];if(!onFoot(m))continue;const h=G.hand(i),q=(tm*1.4)%1;cx.save();cx.translate(X(h[0]),Y(h[1]));cx.scale(1,SN);cx.strokeStyle=PC[who(i)];for(const e of[q,(q+.5)%1]){cx.globalAlpha=1-e;cx.lineWidth=9;cx.beginPath();cx.arc(0,0,25+75*e,0,7);cx.stroke()}cx.restore();
    cx.strokeStyle='#fff';cx.lineWidth=7;cx.lineCap='round';cx.setLineDash([3,24]);cx.lineDashOffset=-tm*60;cx.beginPath();cx.moveTo(X(m.x),Y(m.y));cx.lineTo(X(h[0]),Y(h[1]));cx.stroke();cx.setLineDash([])}
  // всё стоящее, от дальнего к ближнему
  for(const b of S.L.box)if(see(b[1]))Z.push([b[2]-(b[4]>2?b[4]/2-.25:0),()=>sp(b[0],b[1],b[2])]);for(const b of S.L.rnd)if(see(b[1]))Z.push([b[2],()=>sp(b[0],b[1],b[2])]);
  const dd=a=>((Math.round(a/(PI/6))%12)+12)%12;
  for(const m of S.m)Z.push([m.y,()=>{const c=G.CAST[m.i];
    if(m.mode==='fly')sp(`${c}_f_${dd(m.dir)}`,m.x,m.y,m.z,{rot:m.rot,piv:60});else if(m.mode==='down'){sp(`${c}_f_0`,m.x,m.y,0,{rot:PI/2*(m.vr>0?1:-1),piv:28});for(let i=0;i<3;i++){const a=tm*5+i*2.1;star(X(m.x)+(m.vr>0?46:-46)+Math.cos(a)*30,Y(m.y,.75)+Math.sin(a)*10,9)}}
    else{const mv=m.mode==='run'||m.sp>.35,f=((m.ph/(PI/3)|0)%6+6)%6;let n=m.mode==='run'?`w${f}`:mv?`c${f}`:'h';if(S.state==='win')n=Math.sin(tm*9+m.i)>0?'f':'s';
      const jig=S.state==='win'?Math.abs(Math.sin(tm*7+m.i))*.35:0;sp(`${c}_${n}_${S.state==='win'?0:dd(m.dir)}`,m.x,m.y,m.z+jig,m.hit>.75?{sx:1.28,sy:.62}:m.sn>0?{sx:1+.06*Math.sin(tm*40),sy:1+.1*(1.5-m.sn)}:null);if(m.hit>0){m.hit-=dt;for(let i=0;i<4;i++){const a=tm*7+i*1.57;star(X(m.x)+Math.cos(a)*38,Y(m.y,1.75)+Math.sin(a)*12,10)}};
      if(m.mode==='hold'&&m.sp>3.2&&Math.random()<.03)puff(m.x,m.y,1.3,1,'#9fe2ff',{r:.05,up:2,g:7})}
    if(m.sn>0){m.sn-=dt;txt('А… А…',X(m.x),Y(m.y,1.75),24,'#bff0ff')}}]);
  Z.push([S.y,()=>sofaDraw(bz)]);
  for(const h of S.hens)if(see(h.x))Z.push([h.y,()=>sp(h.k==='hen'&&h.z>.05?'hen2':h.k+(h.ph%1>.5&&Math.abs(h.vx)+Math.abs(h.vy)>.1?1:0),h.x,h.y,h.z,{flip:h.f<0&&h.k!=='crab'&&h.k!=='alien',rot:h.fly?Math.sin(tm*20)*.25:0})]);
  for(const o of S.stuff)if(see(o.x))Z.push([o.y,()=>sp(o.k,o.x,o.y,o.z,o.rot?{rot:o.rot,piv:o.k==='ball'?27:o.k==='melon'?20:24}:null)]);
  for(const c of S.cars)Z.push([c.y-1.4,()=>sp(`${c.k}${c.k==='car'?c.c:''}${c.d>0?'u':'d'}`,c.x,c.y,Math.abs(Math.sin(tm*22))*.03)]);
  for(const b of S.bulls)Z.push([b.y,()=>{if(b.k==='snowball'){sp('snowball',b.x+(b.st==='wait'?Math.sin(tm*30)*.04:0),b.y,b.st==='run'?Math.abs(Math.sin(b.ph*.5))*.1:0,{rot:b.st==='run'?-b.ph*.55:0,piv:42,s:.78});if(b.st==='run'&&Math.random()<.6)puff(b.x+.6,b.y,0,1,'#fff',{r:.17});return}const f=b.st==='run'?((b.ph/(PI/3)|0)%6):b.st==='wait'?(b.ph%2>1?1:0):0;sp(b.k+f,b.x+(b.st==='wait'?Math.sin(tm*30)*.03:0),b.y,0,{flip:b.d<0});if(b.st==='run'&&Math.random()<.5)puff(b.x-b.d,b.y,0,1,'#e8d5a0',{r:.16});if(b.st==='wait'&&Math.random()<.2)puff(b.x+b.d*1.5,b.y,.7,1,'#fff',{r:.12});if(b.st==='stun')for(let i=0;i<4;i++){const a=tm*5+i*1.57;star(X(b.x+b.d)+Math.cos(a)*48,Y(b.y,2)+Math.sin(a)*14,12)}}]);
  for(const D of S.dance)if(see(D.x))for(let i=0;i<D.n;i++){const y=D.y+(i-(D.n-1)/2)*.95;Z.push([y,()=>sp(`${D.k}${1+i%2}_w${((tm*7+i*2)|0)%(D.k==='rob'?2:6)}_0`,D.x+Math.sin(tm*5+i)*.06,y,Math.abs(Math.sin(tm*6+i))*.16)])}
  for(const it of S.items){if(it.st==='ground'){if(see(it.x))Z.push([it.y,()=>sp(it.k,it.x,it.y,.06+.08*Math.sin(tm*4),null)])}else if(it.st==='fly')Z.push([it.y,()=>sp(it.k,it.x,it.y,it.z,{rot:it.t*7*(it.vx>0?1:-1),piv:40})]);
    else if(it.st==='jump'){const q=it.t/.55,p=G.loc(G.SLOT[it.k][0],G.SLOT[it.k][1]),z=G.SLOT[it.k][2]+bz;Z.push([S.y-9,()=>sp(it.k,it.x0+(p[0]-it.x0)*q,it.y0+(p[1]-it.y0)*q,z*q+Math.sin(q*PI)*1.6,{rot:q*2*PI,piv:40})])}}
  if(!S.gr.on)Z.push([S.gr.y-6,()=>sp('umb',S.gr.x,S.gr.y,S.gr.z,{rot:Math.sin(tm*3)*.13,piv:240})]);
  for(const o of S.drops)Z.push([o.y-.3,()=>sp(o.k,o.x,o.y,Math.max(0,o.t)*8.5,{rot:o.k==='meteor'?.18:o.t*6,piv:o.k==='meteor'?40:18})]);
  if(S.sl&&S.state!=='win'){const q=S.sl,m=S.m[q.i],t=q.t,z0=bz+1.75,x0=S.x+(m.x<S.x?-1:1);Z.push([-9,()=>{if(t<.5)sp('tapok',x0,S.y,z0+.15*Math.sin(t*25),{rot:-.6+.5*Math.sin(t*25),piv:10,s:1.5});else if(t<.8){const k=(t-.5)/.3;sp('tapok',x0+(m.x-x0)*k,S.y+(m.y-S.y)*k,z0+(1.5-z0)*k+Math.sin(k*PI)*.7,{rot:k*9,piv:10,s:1.5})}else{const k=(t-.8)/.6;if(k<1){cx.globalAlpha=1-k;sp('tapok',m.x+k*.8,m.y,1.5+k*1.6-k*k*1.8,{rot:9+k*8,piv:10,s:1.5});cx.globalAlpha=1}}}])}
  Z.sort((a,b)=>b[0]-a[0]);for(const z of Z)z[1]();
  for(const h of S.hens)if(h.c&&h.al&&h.cd<0)txt('!',X(h.x),Y(h.y,1.35),34,'#ff5a4f');
  for(const i of mine()){const m=S.m[i];if(!onFoot(m))continue;cx.save();cx.translate(X(m.x),Y(m.y,(m.mode==='down'?1.2:1.95)+.12*Math.sin(tm*8)));cx.fillStyle=PC[who(i)];cx.strokeStyle='#fff';cx.lineWidth=7;cx.lineJoin='round';cx.beginPath();cx.moveTo(0,20);cx.lineTo(-24,-14);cx.lineTo(24,-14);cx.closePath();cx.stroke();cx.fill();cx.restore();
    if(Math.abs(S.x-cam)>vw/2+.4){const s=S.x>cam?1:-1;cx.save();cx.translate(X(cam+s*(vw/2-.55)),Y(clamp(S.y,1,6.5)));cx.scale(s*(1+.12*Math.sin(tm*9)),1);cx.fillStyle='#1f9e94';cx.strokeStyle='#fff';cx.lineWidth=8;cx.beginPath();cx.moveTo(34,0);cx.lineTo(-18,-34);cx.lineTo(-18,34);cx.closePath();cx.stroke();cx.fill();cx.restore()}}
  if(S.wind){cx.strokeStyle=`rgba(255,255,255,${S.wind.on?.85:.35})`;cx.lineWidth=5;cx.lineCap='round';for(let i=0;i<16;i++){const h=S.wind.on?120:50,y=((i*137+tm*(S.wind.on?1500:500))%1100),yy=S.wind.d>0?1000-y:y-60,xx=X(L)+((i*0.6180339)%1)*X(R-L);cx.beginPath();cx.moveTo(xx,yy);cx.quadraticCurveTo(xx+14,yy+h/2,xx,yy+h);cx.stroke()}}
  // частицы
  for(const p of parts){p.t+=dt;p.vz-=p.g*dt;p.x+=p.vx*dt;p.y+=p.vy*dt;p.z+=p.vz*dt;if(p.z<0){p.z=0;p.vz=0;p.vx*=.8;p.vy*=.8}const q=1-p.t/p.l;if(q<=0)continue;cx.fillStyle=p.c;const x=X(p.x),y=Y(p.y,p.z);if(p.k===1){cx.save();cx.translate(x,y);cx.rotate(p.rot+tm*6);cx.fillRect(-7,-4*Math.cos(tm*9+p.rot),14,8*Math.cos(tm*9+p.rot));cx.restore()}else if(p.k===2)star(x,y,p.r*100*q+3);else{cx.globalAlpha=Math.min(1,q*1.6);cx.beginPath();cx.arc(x,y,p.r*100*(p.g>5?1:.6+.6*(1-q)),0,7);cx.fill();cx.globalAlpha=1}}
  parts=parts.filter(p=>p.t<p.l);
  // предупреждения
  for(const c of S.cars)if((c.d<0&&c.y>8.2)||(c.d>0&&c.y<-1.6))warn(X(c.x),c.d<0?(oy?70:110):890);
  for(const b of S.bulls)if(b.st!=='stun'&&(b.x>R-1.2||b.x<L+1.2))warn(X(b.x>cam?R-1.7:L+1.7),Y(b.y,.5));
  for(const p of pops){p.t+=dt;const q=p.t/1.25,s=q<.12?q/.12*1.25:q<.2?1.25-(q-.12)*3:1;cx.globalAlpha=q>.7?(1-q)/.3:1;if(q<1)txt(p.s,X(p.x),Y(p.y,p.z)-q*70,40*s,p.c);cx.globalAlpha=1}pops=pops.filter(p=>p.t<1.25);
  cx.restore();
  // пузырь бабушки
  const b=$('say');if(S.say&&mode==='play'){b.hidden=false;if(b._t!==S.say){b.textContent=S.say;b._t=S.say;b._w=b.offsetWidth;b._h=b.offsetHeight}const g=S.gr,gx=(X(g.on?S.x:g.x)-cam*100)*sc+W/2,gy=oy+Y(g.on?S.y:g.y,(g.on?bz+2.5:g.z+3.3))*sc,x=clamp(gx-b._w/2,8,W-b._w-8),y=Math.max(oy?oy+6:64,gy-b._h-10);b.style.setProperty('--tx',clamp(gx-x,22,b._w-22)+'px');b.style.transform=`translate(${x|0}px,${y|0}px)`}else b.hidden=true}
function sofaDraw(bz){const st=PI/24,d=Math.round(S.a/st),n=((d%48)+48)%48,rot=-(S.a-d*st)*.7;sp('sofa_'+n,S.x,S.y,bz,{rot,piv:60});
  const A=[];const c=Math.cos(S.a),s=Math.sin(S.a);if(S.gr.on)A.push([S.y+.0,()=>{const wow=S.mood>0||S.z>.35||S.inv>5;const b=clamp(S.gr.b,-.12,.5);sp((wow?'wow_':'calm_')+n,S.x,S.y,bz+Math.max(0,b),{rot,piv:60,sy:1-clamp(-b,-.1,.12)})}]);
  for(const it of S.items)if(it.st==='sofa'){const q=G.SLOT[it.k],p=G.loc(q[0],q[1]);it.b=(it.b||0)*.9;const w=Math.sin(tm*9+q[0]*5)*.02*Math.hypot(S.vx,S.vy);A.push([p[1],()=>sp(it.k,p[0],p[1],bz+q[2]+Math.max(0,S.gr.b)*.7,{rot:rot+w,sy:1-it.b})])}
  A.sort((a,b)=>b[0]-a[0]);for(const a of A)a[1]()}
function star(x,y,r){cx.fillStyle='#ffd447';cx.strokeStyle='#c9851a';cx.lineWidth=2;cx.beginPath();for(let i=0;i<10;i++){const a=i*PI/5-PI/2,q=i%2?r*.45:r;cx.lineTo(x+Math.cos(a)*q,y+Math.sin(a)*q)}cx.closePath();cx.fill();cx.stroke()}
function txt(t,x,y,s,c){cx.font=`900 ${s}px Rubik,sans-serif`;cx.textAlign='center';cx.lineJoin='round';cx.lineWidth=s*.26;cx.strokeStyle='#3b2140';cx.strokeText(t,x,y);cx.fillStyle=c;cx.fillText(t,x,y)}
function warn(x,y){const s=1+.12*Math.sin(tm*16);cx.save();cx.translate(x,y);cx.scale(s,s);cx.fillStyle='#ff3c32';cx.strokeStyle='#fff';cx.lineWidth=8;cx.lineJoin='round';cx.beginPath();cx.moveTo(0,-44);cx.lineTo(46,34);cx.lineTo(-46,34);cx.closePath();cx.stroke();cx.fill();cx.fillStyle='#fff';cx.fillRect(-5,-20,10,30);cx.fillRect(-5,16,10,10);cx.restore()}
// ---- управление
const K={},who=i=>S.np===2?i>>1:S.np===3?[0,0,1,2][i]:S.np===4?i:0;let press={};
const MAP=[['KeyA','KeyD','KeyS','KeyW'],['ArrowLeft','ArrowRight','ArrowDown','ArrowUp'],['KeyJ','KeyL','KeyK','KeyI'],['Numpad4','Numpad6','Numpad5','Numpad8']],JUMP=[['Space','KeyF'],['Enter','ShiftRight','Slash'],['KeyO','KeyU'],['Numpad0','NumpadEnter','Numpad9']];
addEventListener('keydown',e=>{if(e.target.tagName==='INPUT')return;if(e.repeat){if(/Arrow|Space/.test(e.code))e.preventDefault();return}K[e.code]=1;press[e.code]=1;if(mode==='play'&&/Arrow|Space|Enter/.test(e.code))e.preventDefault();if(e.target.tagName==='INPUT')return;if(e.code==='Escape'||e.code==='KeyP')pause()});
addEventListener('keyup',e=>{K[e.code]=0});addEventListener('blur',()=>{for(const k in K)K[k]=0;while(ST.length)ST.pop().el.remove();if(mode==='play'&&!NET.role)pause()});
const ST=[],btn={};
function pads(){try{return[...(navigator.getGamepads?navigator.getGamepads():[])].filter(p=>p&&p.connected)}catch(e){return[]}}
function input(){const net=!!NET.role,np=net?1:S.np,P=[],gp=pads();for(let i=0;i<np;i++){const M=np===1?[0,1]:[i],p={x:0,y:0,r:0,j:0};for(const m of M){p.x+=(K[MAP[m][1]]?1:0)-(K[MAP[m][0]]?1:0);p.y+=(K[MAP[m][3]]?1:0)-(K[MAP[m][2]]?1:0);for(const c of JUMP[m])if(press[c])p.j=1}
  if(np===1){p.r=(K.KeyQ?1:0)-(K.KeyE?1:0)+(btn.L?1:0)-(btn.R?1:0)}if(btn.J===1){p.j=1}
  for(const s of ST)if(s.p===i){p.x+=s.dx;p.y+=s.dy}
  const g=gp[i];if(g){const z=v=>Math.abs(v)>.2?v:0;p.x+=z(g.axes[0]||0);p.y-=z(g.axes[1]||0);const b=k=>g.buttons[k]&&g.buttons[k].pressed;p.x+=(b(15)?1:0)-(b(14)?1:0);p.y+=(b(12)?1:0)-(b(13)?1:0);if(np===1)p.r+=(b(4)?1:0)-(b(5)?1:0)-z(g.axes[2]||0);if(b(0)&&!g0[i])p.j=1;g0[i]=b(0)}
  const l=Math.hypot(p.x,p.y);if(l>1){p.x/=l;p.y/=l}p.r=clamp(p.r,-1,1);P.push(p)}btn.J=btn.J?2:0;press={};if(net&&S.np>1)P[0].r=0;return P}
const g0=[];
for(const[id,k]of[['bL','L'],['bR','R'],['bJ','J']]){const b=$(id);b.addEventListener('pointerdown',e=>{e.preventDefault();e.stopPropagation();btn[k]=1;b.classList.add('on');try{b.setPointerCapture(e.pointerId)}catch(_){}});for(const u of['pointerup','pointercancel'])b.addEventListener(u,()=>{btn[k]=0;b.classList.remove('on')})}
cv.addEventListener('pointerdown',e=>{if(mode!=='play'||e.pointerType==='mouse')return;e.preventDefault();const p=!NET.role&&np===2&&e.clientX>W/2?1:0;if(ST.some(s=>s.p===p))return;const el=document.createElement('div');el.className='stick';el.innerHTML='<i></i>';el.style.left=e.clientX+'px';el.style.top=e.clientY+'px';if(np===2)el.style.borderColor=PC[p];$('pad').appendChild(el);ST.push({id:e.pointerId,p,x:e.clientX,y:e.clientY,dx:0,dy:0,el})});
addEventListener('pointermove',e=>{const s=ST.find(s=>s.id===e.pointerId);if(!s)return;let dx=(e.clientX-s.x)/48,dy=(e.clientY-s.y)/48,l=Math.hypot(dx,dy);if(l>1){dx/=l;dy/=l}s.dx=l<.15?0:dx;s.dy=l<.15?0:-dy;s.el.firstChild.style.transform=`translate(${dx*44}px,${dy*44}px)`});
for(const u of['pointerup','pointercancel'])addEventListener(u,e=>{const i=ST.findIndex(s=>s.id===e.pointerId);if(i>=0){ST[i].el.remove();ST.splice(i,1)}});
document.addEventListener('gesturestart',e=>e.preventDefault());document.addEventListener('contextmenu',e=>e.preventDefault());
// ---- подсказки
let hint=null,hT=0,hA=0,seen={};
const kb=t=>t.replace(/\[(.+?)\]/g,'<kbd>$1</kbd>');
function say(id,pc,ph,t=5){if(seen[id])return;seen[id]=1;$('hint').innerHTML=kb(touch?ph:pc);$('hint').hidden=false;hint=id;hT=t;hA=0}
const MOVE=[0,'Несите диван: [W][A][S][D] или стрелки','Первый: [W][A][S][D], задний край. Второй: [←][↑][↓][→], передний край. Несите вместе!','Первый: [W][A][S][D], зад. Второй: стрелки, третий: [I][J][K][L], перед дивана','У каждого свой угол: [WASD], стрелки, [IJKL], цифры [8456] или джойстики'];
const near=(L,f)=>L.some(q=>f(q)-S.x>2&&f(q)-S.x<7);
const RUN=[0,'Бегите к дивану! [W][A][S][D] или стрелки','Бегите к дивану! Первый: [WASD], второй: стрелки','Бегите к дивану! [WASD], стрелки, [IJKL]','Бегите к дивану! [WASD], стрелки, [IJKL], [8456]'];
let runH=0,outH=0;
function hints(dt){const w=S.state==='play'&&S.inv>5?(mine().some(i=>S.m[i].mode==='run'||S.m[i].mode==='down')?1:NET.role&&G.live().some(i=>S.m[i].mode==='run')?2:0):0;if(w!==runH){runH=w;hint=null;$('hint').hidden=!w;if(w)$('hint').innerHTML=w===2?'Ждём друга: он бежит к дивану':kb(touch?'Бегите к дивану! Ведите пальцем':NET.role?RUN[1]:RUN[S.np])}if(w)return;if(NET.role&&S.np>1&&NET.slot>=0&&G.out(NET.slot)&&S.state==='play'){hint=null;outH=1;$('hint').hidden=false;$('hint').textContent='Бабушка вас наказала. На следующем привале вернётесь';return}else if(outH){outH=0;$('hint').hidden=true}hA+=dt;if(hint&&(hT-=dt)<=0){hint=null;$('hint').hidden=true}if((hint&&hA<1.6)||S.state!=='play')return;const L=S.L,j=NET.role?'[Пробел]':['','[Пробел]','[Пробел] или [Enter]','[Пробел], [Enter] или [O]','[Пробел], [Enter], [O] или [0]'][S.np],two=(id,t,s=4)=>say(id,t,t.replace(j,'«Прыг!»'),s);
  if(!seen.m)return NET.role&&S.np>1?say('m','Вы держите свой угол дивана: [W][A][S][D]. Несите дружно!','Вы держите свой угол дивана. Ведите пальцем слева. Несите дружно!',5):say('m',MOVE[S.np],S.np===2?'Левый палец ведёт задний край дивана, правый передний':'Ведите пальцем по левой стороне экрана: туда и понесём диван',S.n<3?6:3);
  if(near(L.stuff.slice(0,1),q=>q[1]))return two('j','Коробки! Перепрыгните: '+j);if(near(L.lane,q=>q.x))return two('c','Ждите просвет между машинами');
  if(S.np===1&&near(L.box.filter(b=>b[4]>4),q=>q[1]))return say('r','Обходите змейкой. Повернуть диван: [Q] и [E]','Обходите змейкой. Круглые стрелки поворачивают диван',4.5);
  if(near(L.line,q=>q.x))return two('d','Этих можно перепрыгнуть: '+j);if(near(L.run,q=>q.a+3))return two('bull','Кто-то бежит по красной полосе! Уйдите или прыгайте, когда он рядом: '+j,5.5);if(near(L.drop,q=>q.a+3))return two('dr','Сверху падает! Уходите из красного круга');
  if(near(L.tide,q=>q.a+3))return two('t','Прилив толкает диван. Держитесь повыше');if(near(L.pit,q=>q.r?q.x-q.r:q.x0))return two('p','Не уроните диван в яму или в воду');
  for(const z of L.zone)if(z.x-S.x>1&&z.x-S.x<6)return z.t==='ice'?two('f','Скользко! Тормозите заранее'):two('mu','Грязь: диван идёт медленно');if(S.wind)return two('w','Ветер сдувает диван. Держите к середине');if(S.hens.some(h=>h.c&&Math.abs(h.x-S.x)<7))return two('g','Он кусается! Перепрыгните или убегите')}
// ---- ход игры
const fmt=t=>(t/60|0)+':'+String(t%60|0).padStart(2,'0');
function hud(){$('tea').textContent=Math.ceil(S.tea)+'%';const h=18*S.tea/100;$('tl').setAttribute('y',7+19-h);$('tl').setAttribute('height',h+1);$('tea').style.color=S.tea<30?'#d92b2b':'';const q=clamp((S.x-4)/(S.L.goal-4),0,1);$('ln').textContent=S.n;{const mx=G.HP(S.np,S.L.w),k=S.np+':'+mx+':'+S.hp.slice(0,S.np).join()+NET.slot;if($('hp')._l!==k){$('hp')._l=k;const H=(c,off)=>`<svg viewBox="0 0 24 22" class="${off?'off':''}"><path d="M12 20C3 13.500 1.500 9.500 1.500 7A5.300 5.300 0 0 1 12 5a5.300 5.300 0 0 1 10.500 2c0 2.500-1.500 6.500-10.500 13z" fill="${c}" stroke="#3b2140" stroke-width="2.200" stroke-linejoin="round"/></svg>`;$('hp').className='chip'+(S.np>1?' many':'');$('hp').innerHTML=S.np===1?Array.from({length:mx},(_,i)=>H('#f0416c',i>=S.hp[0])).join('')+`<b>${S.hp[0]}</b>`:S.hp.slice(0,S.np).map((h,p)=>`<span class="${NET.role&&p===NET.slot?'me':''}">${H(PC[p],h<=0)}<b>${Math.max(0,h)}</b></span>`).join('')}}$('wb').style.width=q*100+'%';$('wm').style.left=`calc(26px + (100% - 52px)*${q})`;[...$('its').children].forEach((e,i)=>{const o=S.items[i];e.hidden=!o;e.className=o&&o.st==='sofa'?'on':''})}
function icons(){$('its').innerHTML='';for(const k of['ficus','cat','samovar','radio','jar']){const f=ATLAS.f[k],c=document.createElement('canvas');c.width=f[3];c.height=f[4];c.getContext('2d').drawImage(IM[ATLAS.sheets[f[0]]],f[1],f[2],f[3],f[4],0,0,f[3],f[4]);const s=document.createElement('span');s.title=G.ITNAME[k];s.appendChild(c);$('its').appendChild(s)}}
function show(m){mode=m;$('menu').hidden=m!=='menu';$('map').hidden=m!=='map';$('net').hidden=m!=='net';$('hud').hidden=!S||m==='menu'||m==='map'||m==='net';$('pad').hidden=!(touch&&m==='play');$('pad').className=NET.role&&S&&S.np>1?'net':np===2&&!NET.role?'two':'';$('end').hidden=!(m==='end'||m==='pause');if(m!=='play'){$('hint').hidden=true;hint=null;$('say').hidden=true}while(ST.length)ST.pop().el.remove();for(const k in btn)btn[k]=0;for(const b of $('pad').querySelectorAll('.on'))b.classList.remove('on');press={}}
const INTRO=['Ну, поехали! Вы несите, а я чайку попью.','Утюг! Я не выключила утюг! А, нет, выключила.','Осторожно, это не диван, это память!','Кто последний, тот моет посуду!','Сегодня без падений, договорились?','Мне тут погоду обещали хорошую.','А пирожки взяли? Тогда вперёд!'],WI=['','Деревня! Воздух! Гуси…','Море! Наконец-то мой отпуск!','Зима. Хорошо, что я в тапочках.','Луна?! Ладно. Соседей меньше.'];
function open_(n){return n<=(save.max||1)||save.all}
let runId=0;
async function begin(n,p,again){const o=again===1;np=NET.role?NET.np:p;const need=[...new Set(LV.tiles(n))].map(k=>`t_${k}.webp`);if(need.some(k=>!IM[k])){$('wait').hidden=false;await fetchImgs(need);$('wait').hidden=true}
  if(IM[need[0]]&&!IM[need[0]].width)console.warn('нет картинки');S=G.start(n,np);level=n;cam=S.x+2;parts=[];pops=[];if(!o)seen={...(save.seen||{})},delete seen.m,n<12&&(seen={});acc=0;runH=0;SND.init();SND.mode=LV.world(n)%2;
  if(NET.role==='host')NET.run=Date.now()%1e9+(++runId);show('play');size();if(NET.role!=='guest')G.say(o?'Ладно. Ещё раз, с самого начала!':n%10===1&&n>1?WI[LV.world(n)]:INTRO[(n-1)%INTRO.length],1)}
const retry=()=>begin(level,np,1);
function pause(){if(mode==='play'&&S.state==='play'){show('pause');$('ec').innerHTML=`<h2>Перекур</h2><p>Уровень ${S.n}. «${S.L.name}». ${NET.role==='guest'?'Игра у друзей идёт дальше.':'Бабушка пьёт чай и смотрит на вас.'}</p><div class="row"><button class="big p" id="a1">Несём дальше</button>${NET.role==='guest'?'':'<button class="big" id="a0">Начать уровень заново</button>'}<button class="big t" id="a2">${NET.role?'Выйти из комнаты':'К уровням'}</button></div>`;$('a1').onclick=()=>show('play');if($('a0'))$('a0').onclick=()=>begin(level,np);$('a2').onclick=()=>NET.role?quit():map()}else if(mode==='pause')show('play')}
function menu(){S=null;show('menu')}
function quit(){NET.leave();S=null;menu()}
const STAR=(f,c='')=>`<svg class="${c}" viewBox="0 0 40 40"><path d="M20 3l5.2 11 12 1.500-8.800 8.300 2.300 12L20 30l-10.700 5.800 2.300-12L2.800 15.500l12-1.500z" fill="${f?'#ffc53d':'#e4d3ae'}" stroke="${f?'#c9851a':'#cdb58c'}" stroke-width="2.500" stroke-linejoin="round"/></svg>`;
function map(){S=null;show('map');const L=save.lv||{};let tot=0;for(const k in L)tot+=L[k][0];$('mt').textContent=tot+' из '+LV.N*3;$('ml').innerHTML=LV.WORLDS.map((w,i)=>`<section style="--w:${w.c};background-image:linear-gradient(#3b21401a,#3b214066),url(${src('t_'+w.t+'.webp')})"><h2>${w.n}</h2><div class="lv">${Array.from({length:10},(_,k)=>{const n=i*10+k+1,o=open_(n),q=L[n];return`<button data-l="${n}" ${o?'':'disabled'} class="${n===(save.max||1)?'cur':''}" aria-label="Уровень ${n}, ${LV.name(n)}"><b>${n}</b><span>${o?[0,1,2].map(z=>STAR(q&&z<q[0])).join(''):'<svg viewBox="0 0 20 20" class="lk"><rect x="3" y="9" width="14" height="10" rx="3" fill="#3b2140"/><path d="M6 9V6a4 4 0 0 1 8 0v3" fill="none" stroke="#3b2140" stroke-width="2.600"/></svg>'}</span></button>`}).join('')}</div></section>`).join('');
  for(const b of $('ml').querySelectorAll('[data-l]'))b.onclick=()=>begin(+b.dataset.l,np);const c=$('ml').querySelector('.cur');c&&c.scrollIntoView({block:'center'})}
const esc=t=>String(t).replace(/[&<>"']/g,c=>'&#'+c.charCodeAt(0)+';');
// кому сколько досталось тапком; главный мазила с короной из тапков
function slipStat(){if(S.np<2)return'';const nm=NET.role?NET.names():['Первый','Второй','Третий','Четвёртый'],a=S.stat.sl.slice(0,S.np),mx=Math.max(...a);return`<div class="sl">${a.map((v,i)=>`<span style="--c:${PC[i]}">${esc(nm[i]||'Игрок')} <b>${v}</b>${v===mx&&v>0&&a.filter(q=>q===mx).length===1?' главный мазила!':v===0?' ни разу!':''}</span>`).join('')}</div>`}
function finish(){const N=S.items.length,it=S.items.filter(i=>i.st==='sofa').length,st=[1,G.good(),it===N],n=st.filter(Boolean).length,lv=save.lv=save.lv||{},o=lv[S.n],rec=!o||S.t<o[1];lv[S.n]=[Math.max(n,o?o[0]:0),rec?S.t:o[1]];save.max=Math.max(save.max||1,Math.min(LV.N,S.n+1));save.seen={...(save.seen||{}),...seen};keep();show('end');const last=S.n===LV.N,g=NET.role==='guest';
  $('ec').innerHTML=`<p class="sm">Уровень ${S.n} из ${LV.N}</p><h2>${last?'Донесли! Бабушка дома.<br>А утюг она выключила?':'Донесли! «'+S.L.name+'»'}</h2><div class="stars">${st.map(f=>STAR(f)).join('')}</div><div class="st"><span>Время <b>${fmt(S.t)}${rec?' рекорд':''}</b></span><span>Чай остался <b>${Math.ceil(S.tea)}%</b></span><span>Вещи спасены <b>${it} из ${N}</b></span><span>Тапков получили <b>${S.stat.sl.reduce((a,b)=>a+b,0)}</b></span></div>${slipStat()}<p>${n===3?'Три звезды! Бабушка печёт вам пирожки.':st[1]?'Для третьей звезды соберите все вещи.':'Для трёх звёзд: сберегите больше половины жизней и все вещи.'}</p><div class="row">${g?'<p><b>Ждём, что выберет хозяин комнаты…</b></p>':`<button class="big p" id="a1">${last?'С первого уровня':'Дальше: «'+LV.name(S.n+1)+'»'}</button><button class="big" id="a2">Ещё раз</button><button class="big t" id="a3">К уровням</button>`}</div>`;
  if(!g){$('a1').onclick=()=>begin(last?1:S.n+1,np);$('a2').onclick=()=>begin(level,np);$('a3').onclick=map}}
function failed(){show('end');const g=NET.role==='guest',q=Math.round(clamp((S.x-4)/(S.L.goal-4),0,1)*100);$('ec').innerHTML=`<h2>Жизни кончились. Бабушка вызвала такси!</h2><p>Вы донесли диван на <b>${q}%</b> пути. Таксист диван не взял, так что начинаем уровень заново.</p><div class="row">${g?'<p><b>Хозяин комнаты решает, что дальше…</b></p>':'<button class="big p" id="a1">Начать заново</button><button class="big t" id="a2">К уровням</button>'}</div>`;if(!g){$('a1').onclick=retry;$('a2').onclick=map}}
// ---- комната друзей
function netUI(state){if(state==='lost'){NET.leave();$('ns').textContent='Связь с комнатой пропала. Войдите ещё раз.'}
  const r=NET.role;$('nl').hidden=!!r;$('nr').hidden=!r;if(r){$('nc').textContent=NET.code;$('np').innerHTML='';NET.names().forEach((t,i)=>{const e=document.createElement('li');e.textContent=t;e.style.setProperty('--c',PC[i]);$('np').appendChild(e)});for(let i=NET.names().length;i<4;i++){const e=document.createElement('li');e.className='bot';e.textContent='свободно, поможет компьютер';$('np').appendChild(e)}$('ngo').hidden=r!=='host';$('nw').textContent=r==='host'?'Скажите друзьям эти 4 буквы. Начать можно в любой момент.':NET.hostHere?'Ждём, когда хозяин начнёт.':'Ищу комнату с таким кодом…'}
  if(S&&r&&NET.role==='host'&&NET.np&&S.np!==NET.np){S.np=np=NET.np}
  if(r==='guest'&&S&&!NET.hostHere&&mode==='play'){S=null;show('net')}}
NET.onchange=netUI;
async function openNet(){show('net');netUI();$('nn').value=save.nm||'';$('ns').textContent='Проверяю связь…';$('nh').disabled=$('nj').disabled=true;const ok=await NET.init();$('ns').textContent=ok?'':'Здесь игра по интернету недоступна. Откройте игру по ссылке на claude.ai и войдите в свой аккаунт Claude (бесплатный подойдёт).';$('nh').disabled=$('nj').disabled=!ok}
const nm=()=>{const v=($('nn').value||'').trim().slice(0,14)||'Игрок';save.nm=v;keep();return v};
async function go(f){$('ns').textContent='Соединяю…';try{await f();$('ns').textContent='';netUI()}catch(e){$('ns').textContent=e&&e.code==='not_permitted'?'Этому аккаунту нельзя входить в комнаты. Попросите хозяина игры дать вам доступ через «Поделиться».':'Не получилось соединиться. Попробуйте ещё раз.';NET.role=null;netUI()}}
$('nh').onclick=()=>go(()=>NET.host(nm()));$('nj').onclick=()=>{const c=NET.fix($('ni').value);if(c.length<4){$('ns').textContent='Код состоит из 4 русских букв.';return}go(()=>NET.join(c,nm()))};$('ngo').onclick=map;$('nx').onclick=quit;$('nb').onclick=()=>NET.role?quit():menu();$('ni').oninput=e=>{e.target.value=NET.fix(e.target.value)};
let last=0,acc=0,ft=16,fc=0;
function frame(t){requestAnimationFrame(frame);const dt=Math.min(.1,(t-last)/1000||.016);last=t;
  if(NET.role==='guest'){const w=NET.wants();if(w){begin(w,NET.np);return}}
  if(!S)return;if(mode==='menu'||mode==='map'||mode==='net')return;tick(dt)}
function tick(dt){const guest=NET.role==='guest';
  if(guest&&(mode==='play'||mode==='pause'||(mode==='end'&&S.state!=='win'))){tm+=dt;S.np=np=NET.np||1;const P=mode==='play'?input()[0]:{x:0,y:0};NET.push(P,performance.now());events(NET.apply(S,dt));if(mode==='play'){const z=NET.paused();if(z){hint=null;$('hint').hidden=false;$('hint').textContent=z===1?'Хозяин комнаты поставил паузу':'Ждём хозяина комнаты: связь прервалась или он отошёл'}else{if(!hint)$('hint').hidden=true;hints(dt)}hud()}if(S.state!=='play'){S.failT=(S.failT||0)+dt;if(mode==='play'&&S.failT>(S.state==='win'?2.6:1.9))S.state==='win'?finish():failed()}else S.failT=0}
  else if(mode==='play'){tm+=dt;acc=Math.min(acc+dt,.1);let P=null;while(acc>=1/60){P=P?P.map(p=>({...p,j:0})):NET.role?NET.inputs(input()):input();G.step(1/60,P);acc-=1/60}if(NET.role)for(const e of G.ev)NET.event(e);events(G.ev);G.ev.length=0;hints(dt);hud();
    if(S.state==='win'&&S.failT>2.6)finish();else if(S.state==='fail'&&S.failT>1.9)failed()}
  if(NET.role==='host'&&S)NET.send(S,mode==='pause',performance.now());if(!S)return;
  if(mode==='play'||mode==='end'||guest){if(mode==='end')tm+=dt;const t0=performance.now();draw(dt);ft+=((performance.now()-t0)-ft)*.05;ftA+=(dt*1000-ftA)*.03;if(++fc>150){fc=0;if(ftA>27&&Q>.55){Q=Math.max(.55,Q*.82);size()}}}}
let ftA=16;
$('mn').innerHTML=touch?'Вдвоём на одном телефоне: каждому свой край дивана. Лучше повернуть телефон боком.':'Одному помогают трое напарников. С друзьями за одной клавиатурой: <b>WASD</b>, <b>стрелки</b>, <b>IJKL</b>, <b>цифры 8456</b>, или джойстики.';
if(touch)for(const b of document.querySelectorAll('.kb'))b.hidden=true;
for(const b of document.querySelectorAll('[data-n]'))b.onclick=()=>{np=+b.dataset.n;SND.init();map()};$('bN').onclick=()=>{SND.init();openNet()};$('mb').onclick=()=>NET.role?show('net'):menu();$('ma').onclick=()=>{save.all=!save.all;keep();$('ma').textContent=save.all?'Открывать по порядку':'Открыть все 50';map()};if(save.all)$('ma').textContent='Открывать по порядку';
$('bP').onclick=pause;$('bS').onclick=()=>{SND.set(!SND.on);$('sw').style.display=SND.on?'':'none';save.mute=!SND.on;keep()};if(save.mute){SND.on=false;$('sw').style.display='none'}
document.addEventListener('visibilitychange',()=>{if(document.hidden&&mode==='play'&&NET.role!=='guest'){pause();if(NET.role&&S)NET.send(S,true,performance.now()+99)}SND.pause(document.hidden)});
size();load().then(()=>{icons();$('load').remove();show('menu');requestAnimationFrame(frame)});
window.__g={get S(){return S},get mode(){return mode},map,begin,tick,G,get ft(){return ft},get Q(){return Q},set cam(v){cam=v}};
// приложение для Android: связи с друзьями там нет, кнопка «Назад» ходит по экранам
if(window.APP)$('bN').parentNode.hidden=true;
window.appBack=()=>{if(mode==='menu')return false;if(mode==='map'||mode==='net')menu();else if(mode==='end')map();else pause();return true};
}
