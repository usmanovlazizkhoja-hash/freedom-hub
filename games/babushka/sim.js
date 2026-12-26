// Правила и физика «Бабушка переезжает». Без рисования: G.step(dt, players) двигает мир.
// Мир: x вправо 0..112, y от зрителя 0..7.6, z вверх. Диван длинный вдоль своей оси, угол a.
const G={};if(typeof module!=='undefined')globalThis.LV=require('./levels.js');
{
const PI=Math.PI, rnd=(a,b)=>a+Math.random()*(b-a), pick=a=>a[Math.random()*a.length|0], clamp=(v,a,b)=>v<a?a:v>b?b:v;
G.CAST=['boris','timur','lola','senya']; G.NAMES=['Борис','Тимур','Лола','Сеня'];
G.HANDLE=[[-1.95,-.42],[-1.95,.42],[1.95,-.42],[1.95,.42]];
const PROBE=[-1.8,-.9,0,.9,1.8], PR=.62;
G.CAR={car:[.82,1.55],tractor:[.95,1.45],buggy:[.8,1.4],plow:[1.05,1.9],rover:[.8,1.3]};
// у каждого участника свои сердечки: одному 5, в компании по 3
G.HP=(np,w)=>np===1?(w===4?4:5):3;
G.MAP=np=>np===1?[0,0,0,0]:np===2?[0,0,1,1]:np===3?[0,0,1,2]:[0,1,2,3];
G.out=p=>S.hp[p]<=0;
G.live=()=>G.leads(S.np).filter((_,p)=>!G.out(p));
G.good=()=>{let n=0;for(let p=0;p<S.np;p++)n+=Math.max(0,S.hp[p]||0);return n>=(S.np===1?3:S.np*1.5)};
// кем управляет каждый игрок, когда все разлетелись; остальные грузчики добегают сами
G.leads=np=>np===1?[0]:np===2?[0,2]:np===3?[0,2,3]:[0,1,2,3];
G.SLOT={ficus:[-1.0,-.05,.70],samovar:[.98,-.05,.70],cat:[-.66,.46,1.36],radio:[.72,.46,1.34],jar:[-1.38,-.1,1.10]};
G.ITNAME={ficus:'фикус',cat:'кот Барсик',samovar:'самовар',radio:'радио',jar:'огурцы'};
const SAY={
 bump:['Осторожней, ироды!','Чай! Мой чай!','Вы диван несёте или меня трясёте?','Угол! Там же угол!','Я в ваши годы рояль одна носила!','Нежнее! Это антиквариат! И диван тоже!','Кто учил вас ходить?'],
 car:['Ой, я лечу-у-у!','Мама дорогая!','Номер запомнили?!','А вид отсюда хороший!'],
 land:['Мягкая посадка. Продолжаем!','Ещё раз, и всем манная каша!','Поймали. Молодцы. Несите!'],
 idle:['Левее… Нет, правее. А теперь прямо.','Не спим! Несём!','Кто печёт пирожки? Пахнет пирожками.','А сахар вы положили?','Помню, в сорок лет я бегала быстрее.','Спина ровная, Борис!','Тимур, ты кушал сегодня?','Сеня, каску не снимай!','Лола, золотко, ты лучше всех несёшь.','Хорошо сидим!'],
 hop:['Оп-па!','Ух! Ещё!','Как на качелях!','Молодёжь прыгает!'],
 bull:['Оле! Какой мужчина!','Мимо! Привет корове!','Красиво прошли!'],
 bullhit:['Бычок, фу! Нельзя!','Я на корриду не записывалась!'],
 foam:['Скользко! Как на свадьбе у Зины!','Заодно и диван помоем!'],
 hen:['Кур не обижать!','Извините, курочка!','Ко-ко-ко сама такая!'],
 dance:['О, свадьба! Горько!','Подождите, я этот танец знаю!'],
 splash:['Буль-буль! Я не заказывала купание!','Мои тапочки! Они уплыли!','Вода мокрая. Проверено.'],
 crater:['Глубокая яма. Как ваши карманы.','Кто не закрыл Луну?!'],
 goose:['Брысь, пернатый!','Он меня за тапок!','Щипаться будем? Я тоже умею!'],
 drop:['По голове?! За что?!','С неба падает! А зонтик где?'],
 wind:['Держите причёску!','Ветер! Шаль улетит!'],
 tide:['Волна! Поднимаем ноги!','Морские ванны, врач советовал.'],
 mud:['Осторожно, я мыла тапочки!','Тут трактор утонул, а вы туда же!'],
 ball:['Снежный ком! А морковка где?','Это не бык, но тоже ничего.'],
 item:{ficus:'Мой фикус! Берём!',cat:'Барсик! Иди к бабушке!',samovar:'Самовар! Без него не поеду!',radio:'Радио! Там мой сериал!',jar:'Огурцы! Сама солила!'},
 lost:['Вещи! Вещи соберите!','Держите добро!']};
let S; // состояние
G.ev=[]; const ev=(t,x,y,z,o)=>G.ev.push({t,x,y,z:z||0,o});
G.start=(n,np,from)=>{
  const L=LV.make(n);
  S=G.S={L,n,np,dir:1,t:0,tea:100,cp:0,hp:Array(np).fill(G.HP(np,L.w)),sl:null,due:null,ang:0,x:4,y:4,a:0,vx:0,vy:0,w:0,z:0,vz:0,air:0,cd:0,mood:0,state:'play',inv:0,gr:{on:1,b:0,vb:0,x:0,y:0,z:0},
    m:[],cars:[],bulls:[],hens:[],stuff:[],items:[],dance:[],drops:[],say:null,sayT:0,sayCd:3,idle:8,laneT:L.lane.map((_,i)=>1+i*1.4),laneN:L.lane.map(()=>0),runT:L.run.map(()=>1.4),dropT:L.drop.map(()=>1.5),front:L.tide.map(()=>-1),wind:null,windT:3,clock:0,sneeze:rnd(.6,1)*L.sneeze,sn:null,
    stat:{hens:0,crash:0,bumps:0,ole:0,melons:0,restart:0,sl:[0,0,0,0]},winT:0,foam:0,mud:0,safe:[4,4],said:{}};
  if(from){S.cp=from;S.x=L.cp[from-1]}S.safe=[S.x,4];
  for(let i=0;i<4;i++){const h=G.hand(i);S.m.push({i,x:h[0],y:h[1],z:0,vx:0,vy:0,vz:0,mode:'hold',ph:i*1.6,sp:0,fx:0,fy:0,t:0,dir:0,rot:0})}
  for(const[k,x,y]of L.item)S.items.push({k,x,y,z:0,vx:0,vy:0,vz:0,st:'ground',t:0});
  const RR={melon:.3,bucket:.3,ball:.42,lump:.36,pumpkin:.32};
  for(const[k,x,y]of L.stuff)S.stuff.push({k,x,y,r:RR[k]||.36,z:0,vx:0,vy:0,vz:0,rot:0,vr:0});
  for(const[k,x,y,c]of L.hen)S.hens.push({k,c,x,y,vx:0,vy:0,z:0,vz:0,t:rnd(0,2),f:1,ph:0,fly:0,cd:0});
  for(const D of L.line)S.dance.push({x:D.x,k:D.k,n:D.n,sp:D.sp,a:D.a,ph:D.ph,y:3.85,vy:0});
  return S};
G.hand=i=>{const[u,v]=G.HANDLE[i],c=Math.cos(S.a),s=Math.sin(S.a);return[S.x+u*c-v*s,S.y+u*s+v*c]};
G.loc=(u,v)=>{const c=Math.cos(S.a),s=Math.sin(S.a);return[S.x+u*c-v*s,S.y+u*s+v*c]};
function say(t,force){if(!force&&S.sayCd>0)return;S.say=Array.isArray(t)?pick(t):t;S.sayT=2.6;S.sayCd=force?2.4:3.4;S.idle=rnd(9,14);ev('say',S.x,S.y)}
G.say=say;
function spill(n){n*=S.L.spill;S.tea=Math.max(0,S.tea-n);if(n>1){S.mood=1.1;ev('tea',S.x,S.y,1.6,n)}
  if(S.tea<=0&&S.state==='play'){S.tea=60;ev('refill',S.x,S.y);if(S.due==null)S.due=S.last==null?-1:S.last;say('Чай кончился! Где мой тапок?!',1)}}
// чей угол дивана ближе к удару, тот и виноват
function blame(x,y){const M=G.MAP(S.np);let b=-1,bd=99;for(const m of S.m){if(G.out(M[m.i]))continue;const h=G.hand(m.i),d=Math.hypot(h[0]-x,h[1]-y);if(d<bd){bd=d;b=M[m.i]}}return S.last=b}
// бабушкин тапок: замах, полёт, шлепок, минус жизнь
const AIM=['А ну иди сюда, голубчик!','Это кто диван уронил?!','Тапок всё видит!','Сейчас кто-то получит!'],SLAP=['Вот тебе! За диван!','И это любя!','Внимательней надо быть!','Тапок не промахивается!'];
function slipper(dt){if(S.state!=='play')return;if(S.due!=null&&!S.sl&&S.inv<=1.35&&S.gr.on&&S.z<=.02){let p=S.due;S.due=null;if(!(p>=0&&p<S.np)||G.out(p)){p=0;while(p<S.np-1&&G.out(p))p++}S.sl={p,i:G.leads(S.np)[p],t:0};S.ang=0;say(AIM,1);ev('aim',S.x,S.y)}
  const q=S.sl;if(!q)return;const o=q.t;q.t+=dt;S.mood=Math.max(S.mood,.3);if(q.t<.8)S.inv=Math.max(S.inv,1.4);
  if(o<.8&&q.t>=.8){const m=S.m[q.i];S.hp[q.p]--;S.stat.sl[q.p]++;ev('slap',m.x,m.y,1.3,q.i);say(SLAP,1);S.gr.vb+=2;if(S.hp[q.p]<=0){if(G.live().length)ev('out',m.x,m.y,2.2,q.p);else{S.state='fail';S.failT=0;ev('fail',S.x,S.y);say('Всё! Вызываю такси!',1)}}}
  if(q.t>1.4)S.sl=null}
function crash(vx,vy,why,hx,hy){ // все летят
  if(S.inv>0||S.state!=='play')return;S.stat.crash++;S.tea=Math.max(12,S.tea-8*S.L.spill);S.mood=1.1;
  S.inv=99;S.air=0;S.to=why==='pit'?S.safe:null;S.vx=vx*.55-S.dir*2.2;S.vy=vy*.55;S.w=rnd(2.5,4.5)*(Math.random()<.5?-1:1);S.vz=6.5;S.z=Math.max(S.z,.05);
  for(const m of S.m){m.mode='fly';m.vx=vx*.5+rnd(-3.5,3.5)-S.dir*1.5;m.vy=vy*.35+rnd(-3,3);m.vz=rnd(5.5,8.5);m.rot=0;m.vr=rnd(6,11)*(Math.random()<.5?-1:1);m.t=m.idle=0;m.auto=0}
  const who=blame(hx??S.x+S.vx,hy??S.y+S.vy);S.due=who;S.sl=null;for(const i of G.live()){const m=S.m[i],s=S.x<6?1:S.x>S.L.len-6?-1:(Math.random()<.7?-S.dir:S.dir);m.vx=s*rnd(3.6,5);m.vy=rnd(-3.4,3.4)}
  const g=S.gr;g.on=0;g.x=S.x;g.y=S.y;g.z=1;g.vz=9;
  let lost=0;for(const it of S.items)if(it.st==='sofa'){const p=G.loc(G.SLOT[it.k][0],G.SLOT[it.k][1]);Object.assign(it,{st:'fly',x:p[0],y:p[1],z:1.2,vx:rnd(-3,3)-S.dir*2,vy:rnd(-2.5,2.5),vz:rnd(5,8),t:0});lost++}
  ev(why==='pit'?'splash':'crash',S.x,S.y,.6,why==='pit'?S.water:why);say(why==='pit'?(S.water?SAY.splash:SAY.crater):why==='bull'?SAY.bullhit:why==='meteor'?SAY.drop:SAY.car,1)}
G.crash=crash;
function hop(){if(S.air||S.cd>0||S.inv>5||S.m.filter(m=>m.mode==='hold').length<3)return;S.air=1;S.vz=5.6;S.cd=1.15;ev('hop',S.x,S.y);if(Math.random()<.35)say(SAY.hop)}
G.step=(dt,P)=>{
  S.t+=S.state==='play'?dt:0;S.cd-=dt;S.sayCd-=dt;S.mood-=dt;if(S.sayT>0&&(S.sayT-=dt)<=0)S.say=null;
  const play=S.state==='play',holding=S.m.filter(m=>m.mode==='hold').length;
  // кто куда тянет
  const map=G.MAP(S.np);while(S.hp.length<S.np)S.hp.push(3);if(play&&!G.live().length)S.hp[0]=1;const sub=G.leads(S.np).findIndex((_,p)=>!G.out(p));for(let i=0;i<4;i++)if(G.out(map[i]))map[i]=sub;
  const LD=G.live(),wait=S.inv>5&&LD.some(i=>S.m[i].mode!=='hold');let fx=0,fy=0,tq=0,want=0;S.foam=0;S.mud=0;for(const q of S.L.zone){const rx=(q.rx||q.r)+.2,ry=(q.ry||q.r)+.2;if(((S.x-q.x)/rx)**2+((S.y-q.y)/ry)**2<1){if(q.t==='ice')S.foam=1;else S.mud=1}}if(S.z>.15)S.foam=S.mud=0;
  const moon=S.L.grav.some(q=>S.x>q[0]&&S.x<q[1]);
  const grip=S.z>.1?.25:S.foam?.42:S.mud?.62:1;
  for(const m of S.m){const p=P[map[m.i]]||{x:0,y:0,r:0};m.fx=play?p.x:0;m.fy=play?p.y:0;if(m.mode!=='hold')continue;
    if(wait)continue;const F=3.9*grip,h=G.hand(m.i),X=m.fx*F,Y=m.fy*F;fx+=X;fy+=Y;tq+=((h[0]-S.x)*Y-(h[1]-S.y)*X)/3.6;want=Math.max(want,Math.hypot(m.fx,m.fy))
    if(play&&p.r)tq+=p.r*2.3*grip}
  if(play)for(let i=0;i<S.np;i++)if(P[i]&&P[i].j&&!G.out(i))hop();
  // чих
  if(play&&S.n>3&&S.t>12&&S.inv<=0){S.sneeze-=dt;if(S.sneeze<1.3&&!S.sn){S.sn={i:Math.random()*4|0,t:1.3,a:rnd(0,2*PI)};ev('ahh',0,0,0,S.sn.i)}
    if(S.sn&&(S.sn.t-=dt)<=0){if(S.sn.t+dt>0){const h=G.hand(S.sn.i),k=3.4;S.vx+=Math.cos(S.sn.a)*k;S.vy+=Math.sin(S.sn.a)*k*.8;S.w+=rnd(-1.4,1.4);ev('choo',h[0],h[1],1,S.sn.i);S.sneeze=S.L.sneeze*rnd(.75,1.2)}if(S.sn.t<-.8)S.sn=null}}
  const dmp=S.inv>5?(S.z>.1?.4:3.5):S.z>.1?.5:S.foam?.75:S.mud?5.4:3.4;
  S.vx+=fx*dt;S.vy+=fy*dt;S.w+=tq*dt;const k=Math.exp(-dmp*dt);S.vx*=k;S.vy*=k;S.w*=Math.exp(-(S.foam?1.5:dmp*1.1+.3)*dt);
  const sp=Math.hypot(S.vx,S.vy),mx=S.inv>5?9:S.foam?5.6:4.9;if(sp>mx){S.vx*=mx/sp;S.vy*=mx/sp}
  if(play||S.state==='fail'){S.x+=S.vx*dt;S.y+=S.vy*dt;S.a+=S.w*dt}
  if(S.inv>5&&S.z<.4&&pitAt())S.to=S.safe;if(S.to&&S.inv>5){const q=1-Math.exp(-5*dt);S.x+=(S.to[0]-S.x)*q;S.y+=(S.to[1]-S.y)*q;S.vx*=.9;S.vy*=.9}
  if(play&&S.inv<=5&&S.z<=.02){if(pitAt())crash(0,0,'pit');else if(S.inv<=0&&(S.sfT=(S.sfT||0)-dt)<0){S.sfT=.4;if(!pitAt(.75)&&!S.L.lane.some(q=>Math.abs(S.x-q.x)<3.5)){S.safe=S.safe2||[S.x,S.y];S.safe2=[S.x,S.y]}}}
  // высота
  if(S.z>0||S.vz>0){S.vz-=(moon?6.6:13.5)*dt;S.z+=S.vz*dt;if(S.z<=0){const v=-S.vz;S.z=0;S.vz=0;S.air=0;ev('land',S.x,S.y,0,v);if(S.inv>5&&v>4){S.vz=2.4;S.z=.01}}}
  // стены
  walls();
  // грузчики
  let ready=0;
  for(const m of S.m){const h=G.hand(m.i);
    if(m.mode==='hold'){ready++;const ox=m.x,oy=m.y,q=1-Math.exp(-22*dt);m.x+=(h[0]-m.x)*q+S.vx*dt*.6;m.y+=(h[1]-m.y)*q+S.vy*dt*.6;m.z=S.air?S.z*.92:0;const v=Math.hypot(m.x-ox,m.y-oy)/dt;m.sp+=(v-m.sp)*.2;m.ph+=dt*(m.sp*3.3+(S.foam?want*9:0));
      m.dir=Math.atan2(S.x+Math.cos(S.a)*Math.sign(G.HANDLE[m.i][0])*.9-m.x,-(S.y+Math.sin(S.a)*Math.sign(G.HANDLE[m.i][0])*.9-m.y));
      if(v>1&&(m.st=(m.st||0)+v*dt)>.85){m.st=0;ev('step',m.x,m.y,0,m.i)}}
    else if(m.mode==='fly'){m.x+=m.vx*dt;m.y=clamp(m.y+m.vy*dt,.1,7.5);m.vz-=15*dt;m.z+=m.vz*dt;m.rot+=m.vr*dt;if(m.z<=0){m.z=0;if(m.vz<-3.5&&!m.b){m.b=1;m.vz=3;m.vx*=.4;m.vy*=.4;ev('thud',m.x,m.y)}else{m.mode='down';m.t=rnd(.5,1.1);m.b=0}}}
    else if(m.mode==='down'){if((m.t-=dt)<0&&S.z===0){m.mode='run';m.t=0;if(foot(m.x,m.y)){m.x=S.safe[0]+(m.i%2?1.2:-1.2);m.y=clamp(S.safe[1]+(m.i<2?1.4:-1.4),.5,7.2)}}}
    else if(LD.includes(m.i)&&!m.auto&&S.state==='play')runner(m,dt)
    else{const dx=h[0]-m.x,dy=h[1]-m.y,d=Math.hypot(dx,dy);m.t+=dt;if(d<.22||m.t>(m.auto?19:4)){m.mode='hold'}else{const v=6;m.x+=dx/d*Math.min(d,v*dt);m.y+=dy/d*Math.min(d,v*dt);m.ph+=dt*15;m.dir=Math.atan2(dx,-dy)}}}
  // бабушка
  const g=S.gr;if(g.on){g.vb+=(-g.b*190-g.vb*11)*dt+(sp>1?Math.sin(S.t*13)*sp*.9*dt*6:0);g.b+=g.vb*dt;if(S.z>0&&S.vz<0)g.b=Math.min(g.b+dt*.9,.32)}
  else{g.vz=Math.max(g.vz-15*dt,-1.55);g.z+=g.vz*dt;const q=1-Math.exp(-2.2*dt);g.x+=(S.x-g.x)*q;g.y+=(S.y-g.y)*q;if(g.vz<0&&g.z<S.z+.15){g.on=1;g.b=.3;g.vb=-3;ev('sit',S.x,S.y,1);say(SAY.land,1);S.mood=0}}
  if(S.inv>5&&ready===4&&g.on)S.inv=1.3;else if(S.inv<=5&&S.inv>0)S.inv-=dt;
  // вещи бабушки
  for(const it of S.items){it.t+=dt;if(it.st==='ground'){if(play&&S.inv<=5&&S.z<.9)for(const u of PROBE){const p=G.loc(u,0);if((p[0]-it.x)**2+(p[1]-it.y)**2<1.15){it.st='jump';it.t=0;it.x0=it.x;it.y0=it.y;ev('item',it.x,it.y,.5,it.k);say(SAY.item[it.k],1);S.tea=Math.min(100,S.tea+6);break}}}
    else if(it.st==='jump'){if(it.t>.55){it.st='sofa';it.b=.2;ev('put',S.x,S.y,1)}}
    else if(it.st==='fly'){it.x+=it.vx*dt;it.y=clamp(it.y+it.vy*dt,.6,7);it.vz-=15*dt;it.z+=it.vz*dt;if(it.z<0){it.z=0;if(it.vz<-3){it.vz*=-.35;it.vx*=.5;it.vy*=.5}else{it.st='ground';
      for(const L of S.L.lane)if(Math.abs(it.x-L.x)<2.2)it.x=L.x+(L.d<0?-3.6:3.6);for(const p of S.L.pit)if(p.r?Math.hypot(it.x-p.x,it.y-p.y)<p.r+.3:it.x>p.x0-.3&&it.x<p.x1+.3&&it.y>p.y0-.3&&it.y<p.y1+.3){it.x=S.safe[0]-1;it.y=clamp(S.safe[1]+rnd(-1.5,1.5),.8,6.8)}for(const b of S.L.box)if(Math.abs(it.x-b[1])<b[3]/2+.5&&Math.abs(it.y-b[2])<b[4]/2+.5)it.x=b[1]-S.dir*(b[3]/2+.9)}}}}
  slipper(dt);props(dt);traffic(dt,play);
  // чай медленно успокаивает, болтовня
  if(play){if(S.inv<=0&&S.tea<100&&sp<4.4)S.tea=Math.min(100,S.tea+dt*S.L.regen);S.idle-=dt;if(S.idle<0)say(SAY.idle);
    for(const k of['foam','mud'])if(S[k]&&!S.said[k]){S.said[k]=1;say(SAY[k])}
    const C=S.L.cp;if(S.inv<=0&&S.z===0&&C[S.cp]!=null&&S.x>C[S.cp]){S.cp++;S.ang=0;let up=0;for(let p=0;p<S.np;p++)if(G.out(p)){S.hp[p]=1;up=2}if(!up&&S.cp%[2,2,2,1,99][S.L.w]===0){let k=-1;for(let p=0;p<S.np;p++)if(S.hp[p]<G.HP(S.np,S.L.w)&&(k<0||S.hp[p]<S.hp[k]))k=p;if(k>=0){S.hp[k]++;up=1}}ev('cp',S.x,S.y,0,up?-up:Math.round(S.L.cpTea));S.tea=Math.min(100,S.tea+S.L.cpTea)}
    const tx=S.L.goal;S.dist=Math.abs(S.x-tx);if(S.inv<=0&&Math.hypot(S.x-tx,S.y-4)<1.7){S.winT+=dt;if(S.winT>.55&&S.z===0){S.state='win';S.failT=0;ev('win',S.x,S.y);S.vx=S.vy=S.w=0}}else S.winT=0}
  else S.failT+=dt;
};
// бег к дивану своими ногами
const foot=(x,y)=>S.L.pit.some(p=>p.r?Math.hypot(x-p.x,y-p.y)<p.r+.1:x>p.x0-.05&&x<p.x1+.05&&y>p.y0-.05&&y<p.y1+.05);
const solid=(x,y)=>foot(x,y)||S.L.box.some(b=>Math.abs(x-b[1])<b[3]/2+.28&&Math.abs(y-b[2])<b[4]/2+.2)||S.L.rnd.some(b=>Math.hypot(x-b[1],y-b[2])<b[3]+.25);
function runner(m,dt){const v=5.2,far=Math.hypot(m.x-S.x,m.y-S.y);m.t+=dt;let ix=m.fx,iy=m.fy;const l=Math.hypot(ix,iy);m.idle=l>.15?0:(m.idle||0)+dt;if(m.idle>6||m.t>15){m.auto=1;return}
  const stuck=solid(m.x,m.y),nx=clamp(clamp(m.x+ix*v*dt,S.x-9,S.x+9),.7,S.L.len-.7),ny=clamp(m.y+iy*v*dt,.15,7.5);if(stuck||!solid(nx,m.y))m.x=nx;if(stuck||!solid(m.x,ny))m.y=ny;m.z=0;m.sp=l*v;m.ph+=dt*l*15;if(l>.15){m.dir=Math.atan2(ix,-iy);if((m.st=(m.st||0)+l*v*dt)>.85){m.st=0;ev('step',m.x,m.y,0,m.i)}}
  const c=Math.cos(S.a),s=Math.sin(S.a),dx=m.x-S.x,dy=m.y-S.y;if(S.z===0&&!S.to_&&Math.abs(dx*c+dy*s)<2.35&&Math.abs(dy*c-dx*s)<1.1){m.mode='hold';m.sp=0;ev('grab',m.x,m.y,1,m.i);return}
  const kick=(vx,vy)=>{m.mode='fly';m.vx=vx;m.vy=vy;m.vz=7;m.z=.05;m.rot=0;m.vr=9;m.b=0;ev('oops',m.x,m.y,.8,m.i)};
  for(const q of S.cars){const[rx,ry]=G.CAR[q.k];if(Math.abs(m.x-q.x)<rx+.2&&Math.abs(m.y-q.y)<ry+.2)return kick((m.x>q.x?1:-1)*3.6,q.d*1.5)}
  for(const b of S.bulls)if(b.st==='run'&&Math.abs(m.x-b.x)<1.05&&Math.abs(m.y-b.y)<.6)return kick(-3,rnd(-2,2))}
const ROLL={melon:1,ball:1,pumpkin:1};
function hit(nx,ny,px,py,pen,e=.38){ // толчок в точке
  S.x+=nx*pen;S.y+=ny*pen;const rx=px-S.x,ry=py-S.y,vx=S.vx-S.w*ry,vy=S.vy+S.w*rx,vn=vx*nx+vy*ny;if(vn>=0)return 0;
  const rn=rx*ny-ry*nx,j=-(1+e)*vn/(1+rn*rn/2.6);S.vx+=j*nx;S.vy+=j*ny;S.w+=rn*j/2.6;return -vn}
G.hit=hit;
function bump(v,x,y,soft){if(v<1.5||S.inv>5)return;S.gr.vb+=v*.9;if((S.bt||0)>S.t-.5)return;S.bt=S.t;S.stat.bumps++;spill(clamp((v-1.2)*(soft||2.6),.5,9));ev('bump',x,y,.6,v);if(v>2.4&&S.inv<=0&&!S.sl&&S.due==null){S.ang++;const b=blame(x,y);if(S.ang>=5)S.due=b;else if(S.ang===4){ev('warn',S.x,S.y);return say('Ещё раз стукнете, и будет тапок!',1)}}if(v>2.1)say(SAY.bump)}
function pitAt(e=0){for(const u of[-.9,0,.9]){const[x,y]=G.loc(u,0);for(const p of S.L.pit)if(p.r?(x-p.x)**2+(y-p.y)**2<(p.r+e)**2:x>p.x0-e&&x<p.x1+e&&y>p.y0-e&&y<p.y1+e){S.water=p.r?(p.r<.9?1:0):1;return 1}}return 0}
function walls(){
  for(let n=0;n<2;n++)for(const u of PROBE){let[px,py]=G.loc(u,0),v;
    if(py<PR){v=hit(0,1,px,0,PR-py);bump(v,px,0)}if(py>7.7-PR){v=hit(0,-1,px,7.7,py-7.7+PR);bump(v,px,7.7)}
    if(px<.9)hit(1,0,.3,py,.9-px);if(px>S.L.len-.6)hit(-1,0,S.L.len,py,px-S.L.len+.6);
    [px,py]=G.loc(u,0);
    for(const[k,x,y,w,d]of S.L.box){if(Math.abs(px-x)>3)continue;const qx=clamp(px,x-w/2,x+w/2),qy=clamp(py,y-d/2,y+d/2);let dx=px-qx,dy=py-qy,l=Math.hypot(dx,dy);if(l>=PR)continue;
      if(l<1e-4){const s=Math.sign(px-x)||1;S.x+=s*.1;continue}v=hit(dx/l,dy/l,qx,qy,PR-l);bump(v,qx,qy)}
    for(const[k,x,y,r]of S.L.rnd){const dx=px-x,dy=py-y,l=Math.hypot(dx,dy)||1e-3;if(l<PR+r){v=hit(dx/l,dy/l,x,y,PR+r-l,k==='tyres'?.95:.38);bump(v,x,y,k==='tyres'?1.2:2.4)}}}}
const play=()=>S.state==='play';
function props(dt){
  for(const o of S.stuff){o.x+=o.vx*dt;o.y+=o.vy*dt;const f=Math.exp(-(ROLL[o.k]?.8:3.2)*dt);if(o.z<=0){o.vx*=f;o.vy*=f}o.rot+=(ROLL[o.k]?o.vx*2.6:o.vr)*dt;
    if(o.z>0||o.vz>0){o.vz-=15*dt;o.z+=o.vz*dt;if(o.z<=0){o.z=0;o.vz=o.vz<-2.5?-o.vz*.4:0;o.vr*=.3;if(!ROLL[o.k])o.rot=0}}
    if(o.y<.4){o.y=.4;o.vy=Math.abs(o.vy)*.6}if(o.y>7.3){o.y=7.3;o.vy=-Math.abs(o.vy)*.6}
    for(const[k,x,y,w,d]of S.L.box)if(Math.abs(o.x-x)<w/2+o.r&&Math.abs(o.y-y)<d/2+o.r){if(w/2+o.r-Math.abs(o.x-x)<d/2+o.r-Math.abs(o.y-y)){const s=Math.sign(o.x-x);o.x=x+s*(w/2+o.r);o.vx=s*Math.abs(o.vx)*.6}else{const s=Math.sign(o.y-y);o.y=y+s*(d/2+o.r);o.vy=s*Math.abs(o.vy)*.6}}
    if(S.z>.32||Math.abs(o.x-S.x)>3.4||o.z>.8)continue;
    for(const u of PROBE){const[px,py]=G.loc(u,0),dx=o.x-px,dy=o.y-py,l=Math.hypot(dx,dy)||1e-3,R=PR+o.r;if(l<R){const nx=dx/l,ny=dy/l,vx=S.vx-S.w*(py-S.y),vy=S.vy+S.w*(px-S.x),v=(vx-o.vx)*nx+(vy-o.vy)*ny;o.x+=nx*(R-l);o.y+=ny*(R-l);
      if(v>.6){o.vx+=nx*v*1.7;o.vy+=ny*v*1.7+rnd(-.6,.6);if(v>1.6&&o.z<=0){o.vz=v*1.1;o.vr=rnd(-9,9);S.vx*=.72;S.vy*=.72;spill(1.6);S.gr.vb+=1.6;ev('kick',o.x,o.y,.3,o.k);S.stat.melons++}}break}}}
  for(const h of S.hens){h.t-=dt;const dx=h.x-S.x,dy=h.y-S.y,d=Math.hypot(dx,dy);
    if(h.z>0||h.vz>0){h.vz-=(h.fly?7:12)*dt;h.z+=h.vz*dt;if(h.z<=0){h.z=0;h.vz=0;h.fly=0;h.vx*=.3;h.vy*=.3}}
    else if(h.c&&d<6.5&&(h.cd-=dt)<0&&S.inv<=0&&play()){const v=1.9+S.L.d*1.7;let tx=S.x,ty=S.y,bd=9;for(const u of PROBE){const p=G.loc(u,0),q=Math.hypot(p[0]-h.x,p[1]-h.y);if(q<bd){bd=q;tx=p[0];ty=p[1]}}h.vx=(tx-h.x)/bd*v;h.vy=(ty-h.y)/bd*v;if(!h.al){h.al=1;ev('honk',h.x,h.y,0,h.k)}if(bd<.95&&S.z<.45){h.cd=3.4;h.al=0;h.vx*=-2.2;h.vy*=-2.2;h.vz=4;h.fly=1;h.z=.05;S.vx+=(S.x-h.x)*.6;S.w+=rnd(-1,1);S.gr.vb+=2;spill(3.6);ev('peck',h.x,h.y,.7,h.k);say(SAY.goose)}}
    else if(d<3.1&&!h.c&&S.inv<=5){const s=2.7;h.vx=dx/d*s;h.vy=dy/d*s;h.t=.4;if(!h.al){h.al=1;ev('cluck',h.x,h.y)}}else if(h.t<0){h.t=rnd(.6,2.2);h.al=0;const q=Math.random()<.5?0:rnd(0,2*PI);h.vx=q?Math.cos(q)*.8:0;h.vy=q?Math.sin(q)*.6:0}
    h.x+=h.vx*dt;h.y=clamp(h.y+h.vy*dt,.4,7.3);h.x=clamp(h.x,1,S.L.len-1);for(const p of S.L.pit)if(!h.fly&&(p.r?Math.hypot(h.x-p.x,h.y-p.y)<p.r+.3:h.x>p.x0-.2&&h.x<p.x1+.2&&h.y>p.y0-.2&&h.y<p.y1+.2)){h.x-=h.vx*dt;h.y-=h.vy*dt;h.vx*=-1;h.vy*=-1};if(Math.abs(h.vx)>.05)h.f=Math.sign(h.vx);h.ph+=dt*Math.hypot(h.vx,h.vy)*4;
    for(const[k,x,y,w,e]of S.L.box)if(Math.abs(h.x-x)<w/2+.25&&Math.abs(h.y-y)<e/2+.25)h.x=x+Math.sign(h.x-x)*(w/2+.26);
    if(!h.c&&h.z<=.2&&S.z<.4)for(const u of PROBE){const[px,py]=G.loc(u,0),l=Math.hypot(h.x-px,h.y-py);if(l<.8){h.vx=(h.x-px)/l*4+S.vx*.5;h.vy=(h.y-py)/l*4;h.vz=5.4;h.fly=1;h.z=.21;S.stat.hens++;S.gr.vb+=1;ev('hen',h.x,h.y,.5,h.k);if(h.k==='hen'&&Math.random()<.5)say(SAY.hen);break}}}}
const over=(x,y,rx,ry)=>{for(const u of PROBE){const[px,py]=G.loc(u,0),dx=Math.max(Math.abs(px-x)-rx,0),dy=Math.max(Math.abs(py-y)-ry,0);if(dx*dx+dy*dy<.42*.42)return[px,py]}return null};
G.over=over;
function traffic(dt,play){
  const L=S.L,T=S.clock+=dt;
  L.lane.forEach((q,i)=>{if(Math.abs(S.x-q.x)<15&&(S.laneT[i]-=dt)<0){S.laneN[i]++;const s=q.d>0?-9:17;S.cars.push({x:q.x,y:s,d:q.d,v:q.v,k:q.k,c:Math.random()*3|0});const pair=S.n>4&&S.laneN[i]%2;S.laneT[i]=pair?rnd(1.5,1.9)*6/q.v:q.a*rnd(.9,1.1)}});
  for(const c of S.cars){const[rx,ry]=G.CAR[c.k];c.y+=c.d*c.v*dt;if(!c.h&&Math.abs(c.y-4)<9&&Math.abs(S.x-c.x)<3.4&&Math.abs(S.y-c.y)<9){c.h=1;ev('horn',c.x,c.y,0,c.c)}
    if(play&&S.inv<=0&&S.z<1.1){const p=over(c.x,c.y,rx,ry);if(p)crash(rnd(-1,1)*2+(S.x-c.x)*2,c.d*7,'car',p[0],p[1])}
    for(const h of S.hens)if(Math.abs(h.x-c.x)<1&&Math.abs(h.y-c.y)<1.8&&h.z<=0){h.vx=(h.x>c.x?1:-1)*3;h.vz=4;h.fly=1;h.z=.1}
    for(const o of S.stuff)if(Math.abs(o.x-c.x)<1.1&&Math.abs(o.y-c.y)<1.9&&o.z<=0){o.vx=(o.x>c.x?1:-1)*4;o.vy=c.d*3;o.vz=4;o.vr=8;ev('kick',o.x,o.y,.3,o.k)}}
  S.cars=S.cars.filter(c=>c.y>-10&&c.y<18);
  // бегущие по полосе: бык, снежный ком
  L.run.forEach((q,i)=>{if(S.x>q.a&&S.x<q.b-.8&&play&&S.inv<=5&&S.bulls.filter(b=>b.i===i).length<q.n&&(S.runT[i]-=dt)<0){S.bulls.push({i,k:q.k,v:q.v,x:Math.min(S.x+11,q.b+3),y:S.y,d:-1,t:1.25,st:'wait',ph:0});S.runT[i]=q.p*rnd(.85,1.15);ev(q.k==='snowball'?'rumble':'moo',S.x,S.y)}});
  for(const b of S.bulls){b.t-=dt;const q=L.run[b.i];if(b.st==='wait'){if(b.t>.45)b.y+=clamp(clamp(S.y,.8,6.9)-b.y,-4*dt,4*dt);b.ph+=dt*9;if(b.t<0)b.st='run'}
    else if(b.st==='run'){b.x+=b.d*b.v*dt;b.ph+=dt*13;
      if(Math.abs(b.x-S.x)<2.9&&S.z>.42&&over(b.x,b.y,.9,.5))b.ole=1;
      if(b.ole&&Math.abs(b.x-S.x)>3&&!b.done){b.done=1;S.stat.ole++;S.tea=Math.min(100,S.tea+4);ev('ole',S.x,S.y,1);say(b.k==='snowball'?SAY.ball:SAY.bull,1)}
      if(play&&S.inv<=0&&S.z<=.42&&over(b.x,b.y,.9,.42)){crash(b.d*7,0,b.k==='snowball'?'snowball':'bull',b.x,b.y);if(b.k==='snowball'){b.st='gone';ev('smash',b.x,b.y,.6)}}
      for(const e of L.box)if(Math.abs(b.x-e[1])<e[3]/2+.95&&Math.abs(b.y-e[2])<e[4]/2+.35)stun(b);
      for(const e of L.rnd)if(Math.abs(b.x-e[1])<e[3]+.8&&Math.abs(b.y-e[2])<e[3]+.35)stun(b);
      for(const h of S.hens)if(Math.hypot(h.x-b.x,h.y-b.y)<1&&h.z<=0){h.vz=5;h.z=.1;h.fly=1;h.vx=b.d*4}
      if(b.x<q.a-6)b.st='gone'}
    else if(b.t<0)b.st='gone'}
  function stun(b){if(b.k==='snowball'){b.st='gone';ev('smash',b.x,b.y,.6)}else{b.st='stun';b.t=1.6;ev('bale',b.x+b.d,b.y,.6)}}
  S.bulls=S.bulls.filter(b=>b.st!=='gone');
  for(const D of S.dance){if(Math.abs(D.x-S.x)>22)continue;const o=D.y;D.y=3.85+D.a*Math.sin(T*D.sp+D.ph);D.vy=(D.y-o)/dt;
    if(S.z<.5&&S.inv<=5)for(let i=0;i<D.n;i++){const y=D.y+(i-(D.n-1)/2)*.95;for(const u of PROBE){const[px,py]=G.loc(u,0),dx=px-D.x,dy=py-y,l=Math.hypot(dx,dy)||1e-3;if(l<.98){const v=hit(dx/l,dy/l,D.x,y,(.98-l)*.6,.5);S.vy+=D.vy*dt*5;if(v>.8){if(!D.s&&D.k==='dance'){D.s=1;say(SAY.dance)}if(v>1.4&&(S.dt||0)<S.t-1.4){S.dt=S.t;S.stat.bumps++;S.gr.vb+=2;spill(3);ev('bump',D.x,y,.6,2)}if(D.k==='dance')ev('conf',D.x,y,1)}}}}}
  // сверху падает
  L.drop.forEach((q,i)=>{if(play&&S.inv<=0&&S.x>q.a&&S.x<q.b&&(S.dropT[i]-=dt)<0){S.dropT[i]=q.p*rnd(.8,1.2);S.drops.push({k:q.k,w:q.w,x:clamp(S.x+S.vx*rnd(.3,1.1)+rnd(-1.6,1.6),q.a,q.b+1),y:clamp(S.y+S.vy*.5+rnd(-1.7,1.7),.7,7),t:1.35})}});
  for(const o of S.drops){o.t-=dt;if(o.t<=0){let near=0;for(const u of PROBE){const p=G.loc(u,0);if(Math.hypot(p[0]-o.x,p[1]-o.y)<o.w*.86)near=1}ev('boom',o.x,o.y,.2,o.k);if(near&&S.z<1.2&&play&&S.inv<=0){if(o.k==='meteor')crash((S.x-o.x)*4,(S.y-o.y)*3,'meteor',o.x,o.y);else{spill(6);S.gr.vb+=3;S.w+=rnd(-1.6,1.6);S.vx*=.4;ev('bump',o.x,o.y,.6,3);say(SAY.drop)}}
      else if(o.k==='coconut'&&S.stuff.length<40)S.stuff.push({k:'coconut',x:o.x,y:o.y,r:.28,z:.05,vx:rnd(-2,2),vy:rnd(-1,1),vz:3,rot:0,vr:5})}}
  S.drops=S.drops.filter(o=>o.t>0);
  // прилив
  L.tide.forEach((q,i)=>{const w=T%q.p/q.p,o=S.front[i];S.front[i]=w<.62?-.6+5.7*Math.sin(w/.62*PI):-.6;const up=S.front[i]>o;if(S.x>q.a&&S.x<q.b&&S.y<S.front[i]+.4&&S.z<.3&&S.front[i]>0&&S.inv<=5){S.vy+=(up?q.f:-q.f*.95)*dt;S.wet=1;if(!S.said.tide){S.said.tide=1;say(SAY.tide)}if((S.wd||0)<S.t-2.5){S.wd=S.t;spill(1.6);ev('wave',S.x,S.y)}}});
  // ветер
  S.wind=null;const q=L.wind&&L.wind.find(q=>S.x>q.a&&S.x<q.b);if(q&&play){S.windT-=dt;if(S.windT<1&&!S.wd1){S.wd1=1;ev('wind',S.x,S.y);say(SAY.wind)}if(S.windT<1)S.wind={on:S.windT<0,d:S.wdir=S.wdir||q.dir};if(S.windT<0&&S.z<2)S.vy+=S.wdir*q.f*dt*1.6;if(S.windT<-1.4){S.windT=q.p*rnd(.8,1.2);S.wd1=0;S.wdir=Math.random()<.5?1:-1}}
}
}
if(typeof module!=='undefined')module.exports=G;
