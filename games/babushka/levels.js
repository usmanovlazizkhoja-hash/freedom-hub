// 50 уровней. Уровень собирается из кусков по 16 единиц; сложность растёт от номера. LV.make(n) всегда даёт одно и то же.
const LV={};
{
// места: ключ -> мир, картинка
LV.WORLDS=[{n:'Родной городок',c:'#f2a81d',t:'market'},{n:'Деревня',c:'#5fae48',t:'field'},{n:'Море',c:'#2f9ec9',t:'pier'},{n:'Зима',c:'#5f8fd0',t:'ice'},{n:'Луна',c:'#7a5fc4',t:'crater'}];
const HOME=['home','vhome','bhome','shome','mhome'];
// имя, куски, новинка (подсказка)
const T=[
['Первый вынос','market'],['Машины не ждут','road'],['Генеральная уборка','wash market'],['Чужая свадьба','wed road'],['Базарный день','market road wash'],
['Мыло на дороге','wash road market'],['Танцы на базаре','market wed road'],['Час пик','road market road wash'],['Скользкая свадьба','wash wed road market'],['Весь городок','market road wash wed road'],
['Бык по кличке Нежный','field river field'],['Мостик без перил','river mud field river'],['Грязь по колено','mud river vroad mud'],['Гуси против','field river mud field'],['Трактор важнее','vroad mud field river'],
['Два моста','river mud river vroad'],['Дождливая ферма','mud field river vroad river'],['Бык и трактор','field vroad mud field'],['Сенокос','river field mud vroad field'],['Прощай, деревня','field vroad field mud river'],
['Пирс зигзагом','pier sand tide pier'],['Песок в тапках','sand tide sand broad'],['Гонки у моря','broad tide broad pier sand'],['Прилив','tide sand broad tide'],['Набережная','broad sand pier tide broad'],
['Большая волна','tide pier tide sand broad'],['Штормовой пирс','pier tide sand pier broad'],['Кокосовый дождь','sand tide pier sand broad'],['Крабья почта','sand pier sand broad tide'],['Последний день отпуска','sand broad pier tide broad sand'],
['Первый снег','hill ice svil hill sroad'],['Лыжники','svil ice svil hill ice'],['Каток','ice svil hill ice sroad'],['Снежный ком','svil hill svil ice sroad'],['Чёрный лёд','ice hill ice svil sroad ice'],
['Снегоуборка','sroad hill ice sroad svil'],['Метель','hill ice sroad svil hill ice'],['Мороз крепчает','sroad ice svil sroad hill ice'],['Лавина','hill svil hill ice sroad hill'],['Через перевал','ice sroad ice hill svil'],
['Маленький шаг для бабушки','crater base dust crater mroad base'],['Метеориты к чаю','dust crater base dust mroad crater'],['Танцы роботов','base dust base crater mroad base'],['Быки в космосе','dust crater mroad base dust crater'],['Лунная трасса','mroad base mroad crater dust mroad'],
['Звездопад','dust mroad dust crater base dust'],['Кратеры, кратеры','crater crater dust base crater mroad'],['Обратная сторона','crater dust mroad base crater dust base'],['Станция «Самовар»','base crater mroad base dust crater mroad'],['Через весь мир','road river pier ice hill crater dust base mroad']];
LV.N=T.length;LV.name=n=>T[n-1][0];LV.world=n=>(n-1)/10|0;LV.tiles=n=>[HOME[LV.world(n)],...T[n-1][1].split(' '),HOME[LV.world(n)]];
const rng=s=>()=>{s|=0;s=s+0x6D2B79F5|0;let t=Math.imul(s^s>>>15,1|s);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296};
const W={market:0,road:0,wash:0,wed:0,home:0,field:1,river:1,mud:1,vroad:1,vhome:1,sand:2,tide:2,pier:2,broad:2,bhome:2,svil:3,ice:3,hill:3,sroad:3,shome:3,crater:4,dust:4,base:4,mroad:4,mhome:4};
const WALL=['wall','wallv','wallb','walls','wallm'],BIG=['stall','wagon','boat','stall','pod'],POT=['pot','stump','castle','snowman','rock'],STUFF=['melon','pumpkin','ball','lump','carton'],HEN=['hen','goose','crab','hen','alien'];
LV.make=n=>{
 const d=(n-1)/49,r=rng(n*7919+13),R=(a,b)=>a+r()*(b-a),K=LV.tiles(n),mix=(a,b)=>a+(b-a)*d,I=(a,b)=>Math.floor(R(a,b+.999));
 const L={n,d,name:LV.name(n),w:LV.world(n),K,flip:[],len:K.length*16,box:[],rnd:[],zone:[],pit:[],lane:[],run:[],line:[],drop:[],tide:[],wind:null,item:[],stuff:[],hen:[],cp:[],way:[],
  spill:mix(.62,1.5)*(LV.world(n)===4?1.75:LV.world(n)===3?.85:1),regen:Math.max(0,.55-d*.65),sneeze:mix(44,12),cpTea:mix(12,5),grav:[]};
 const box=(k,x,y,w,h)=>L.box.push([k,x,y,w,h]),rnd=(k,x,y,q)=>L.rnd.push([k,x,y,q]),st=(k,x,y)=>L.stuff.push([k,x,y]),way=(x,y,o)=>L.way.push([x,y,o||{}]);
 K.forEach((k,i)=>{const X=i*16,w=W[k],f=(i>0&&i<K.length-1&&r()<.5&&k!=='pier'&&k!=='river'&&!/road/.test(k))?1:0;L.flip.push(f);const x=u=>X+(f?16-u:u),items=[];
  if(w===4)L.grav.push([X,X+16]);
  if(i===0){for(let j=0;j<3+n%3;j++)st(j%2?'carton':STUFF[w],X+12.6+R(-.3,.3),1.4+j*1.3+R(-.2,.2));L.hen.push([HEN[w],X+4,1.2,0]);way(X+14.9,4,{hop:X+11});rnd(POT[w],X+10.5,7,.42);return}
  if(i===K.length-1){way(X+3,4);way(X+8,4);L.goal=X+8;rnd(POT[w],X+12.5,1,.42);return}
  L.cp.push(X+1.1);const gate=(u,c,g)=>{const lo=c-g/2,hi=7.7-(c+g/2),ww=WALL[w];if(lo>.3)box(ww,x(u),lo-1.2,.6,2.4);if(hi>.3)box(ww,x(u),c+g/2+1.2,.6,2.4)};
  const G=mix(3.5,2.35),speed=mix(5.2,8.8);
  if(/road$/.test(k)||k==='broad'){const kd={road:'car',vroad:'tractor',broad:'buggy',sroad:'plow',mroad:'rover'}[k],slow=k==='vroad'?.8:k==='sroad'?.66:n<8?.82+n*.02:1,gap=k==='sroad'?1.45:k==='mroad'?.8:n<8?1.35-n*.04:1;
   L.lane.push({x:X+6.1,d:-1,k:kd,v:speed*slow,a:mix(4.8,3.6)*gap},{x:X+9.9,d:1,k:kd,v:speed*slow,a:mix(5,3.7)*gap});way(X+2,4);way(X+14,4,{road:1});items.push([X+14.4,1],[X+1.2,6.8]);if(d>.3)L.hen.push([HEN[w],X+14,6,d>.5?1:0]);return done()}
  if(k==='market'||k==='svil'){const big=(u,top)=>{const D=4.4,y=top?7.75-D/2+mix(.35,0):D/2-mix(.35,0);box(BIG[w]+(BIG[w]==='stall'?I(0,2):''),x(u),y,1.9,D)};
   if(n===1){big(7.5,0);way(X+4,5.8);way(X+11,5.8);way(X+15,4)}
   else if(k==='svil'&&n>31){const t=r()<.5;big(f?11.4:4.6,t);line('ski',X+10.6,.9);if(d>.7)rnd('snowman',X+8,t?6.4:1.3,.5);way(X+2.2,t?1.7:6);way(X+7.4,t?2:5.8);way(X+13.6,4,{line:1})}
   else{const a=[5,11],t=r()<.5?1:0;big(a[0],t);big(a[1],1-t);const A=f?[a[1],a[0]]:a,o=f?1-t:t;const y1=o?1.6:6.1,y2=o?6.1:1.6;way(X+2.2,y1);way(X+(f?16-A[0]:A[0])+3,y1);way(X+(f?16-A[1]:A[1])-3,y2);way(X+(f?16-A[1]:A[1])+2.6,y2)}
   for(let j=0;j<4+d*5;j++)st(STUFF[w],X+8+R(-1.5,1.5),R(1,6.8));L.hen.push([HEN[w],X+8,4,0]);items.push([X+8,1],[X+8,6.8]);
   }
  if(k==='wash'){L.zone.push(...[[6,5.2,1.9],[8.8,2.6,2.1],[12,5,1.8],[12.8,1.5,1.3]].map(q=>({t:'ice',x:x(q[0]),y:q[1],r:q[2]})));rnd('tyres',x(5),2,.52);rnd('tyres',x(9),5.9,.52);rnd('tyres',x(13),3.2,.52);if(d>.12)rnd('tyres',x(7),4,.52);st('bucket',x(7),6.8);st('bucket',x(11),1.2);way(X+3,f?5.6:4.2);if(f)way(X+3,5.6);way(x(f?9:7),f?3.4:d>.12?6.4:4,{});way(X+14.6,4.6);items.push([x(9),.9],[x(5),6.9])}
  function line(kd,u,s=1){L.line.push({x:u,k:kd,n:d>.7&&kd!=='ski'?4:3,sp:mix(.75,1.45)*s,ph:R(0,6),a:d>.7?1.95:2.35})}
  if(k==='wed'){line('dance',X+6);if(n>3)line('dance',X+10.8);way(X+8.3,4,{line:1});way(X+14.8,4,{line:1});items.push([X+8.4,1],[X+8.4,6.9]);for(let j=0;j<3;j++)L.hen.push(['hen',X+R(3,14),R(1,7),0])}
  if(k==='base'){line('rob',X+4.8);line('rob',X+13.4);way(X+9,4,{line:1});way(X+16.4,4,{line:1});items.push([X+6.6,.9],[X+10.2,7])}
  if(k==='field'){box('bale',X+4.4,R(.9,1.7),1.6,1.25);box('bale',X+8.6,R(5.9,6.7),1.6,1.25);box('bale',X+13,R(1,2),1.6,1.25);L.run.push({a:X+1,b:X+15.5,k:'bull',v:mix(8.4,12),n:n>=16?2:1,p:mix(2.5,1.3)});way(X+8,4,{run:1});way(X+15,4,{run:1});items.push([X+10.8,6.9],[X+6.5,.9]);if(n>=12)L.hen.push(['goose',X+9,2,1],['goose',X+12,5.6,1]);else L.hen.push(['hen',X+6,5.4,0])}
  if(k==='river'){L.pit.push({x0:X+5.2,x1:X+10.8,y0:-9,y1:2.35},{x0:X+5.2,x1:X+10.8,y0:5.65,y1:19});way(X+3.4,4);way(X+12.6,4,{care:1});items.push([X+3.4,1],[X+13,6.7]);if(n>=15)L.hen.push(['goose',X+13.5,3,1]);if(n>=16)st('pumpkin',X+8,4);rnd('stump',X+2,6.6,.45)}
  if(k==='mud'){L.zone.push(...[[5.6,2.4,1.75],[9.2,5.4,1.95],[12.4,2.2,1.65]].map(q=>({t:'mud',x:x(q[0]),y:q[1],r:q[2]})));rnd('stump',x(5.4),6.3,.45);rnd('stump',x(8.6),1.3,.45);way(X+3,4.2);way(X+15,4.2);L.hen.push(['goose',X+8,4,n>13?1:0],['goose',X+12,5,d>.25?1:0]);items.push([x(9.2),6.9],[x(5.6),.9])}
  if(k==='sand'){L.drop.push({a:X+1.5,b:X+15,k:'coconut',p:mix(2.6,1.0),w:1.25});rnd('parasol',X+4.8,R(1,2),.32);rnd('parasol',X+8.4,R(5.7,6.6),.32);rnd('castle',X+12,R(1.2,2.6),.6);if(d>.5)rnd('castle',X+12.4,6.7,.6);L.hen.push(['crab',X+7,3,n>21?1:0],['crab',X+13,5,n>23?1:0]);st('ball',X+6,4.6);st('ball',X+10,2.4);way(X+8,4,{drop:1});way(X+15,4.4,{drop:1});items.push([X+8.4,.9],[X+14,6.8])}
  if(k==='tide'){L.tide.push({a:X,b:X+16,p:mix(6.5,4.2),f:mix(4.2,7.5)});rnd('castle',X+4.6,f?1.8:6,.6);rnd('castle',X+8.6,f?5.9:1.8,.6);rnd('castle',X+12.6,f?1.9:5.7,.6);st('ball',X+7,4);st('ball',X+12,3);way(X+4.6,f?4.6:3.4);way(X+8.6,f?3.3:4.8);way(X+12.6,f?4.6:3.1);way(X+15,4);items.push([X+7.6,.8],[X+11.6,.8]);L.hen.push(['crab',X+11,4,n>25?1:0])}
  if(k==='pier'){L.pit.push({x0:X+3.7,x1:X+12.3,y0:-9,y1:.85},{x0:X+3.7,x1:X+12.3,y0:7.15,y1:19},{x0:X+3.7,x1:X+5.5,y0:4.1,y1:7.2},{x0:X+8.7,x1:X+12.3,y0:.8,y1:3.9});way(X+2.2,2.5);way(X+6.9,2.6,{care:1});way(X+7.0,5.3,{care:1});way(X+13.4,5.5,{care:1});items.push([X+2,6.6],[X+14.6,1]);if(n>26)L.hen.push(['crab',X+10.5,5.5,0])}
  if(k==='ice'){L.zone.push({t:'ice',x:X+8,y:3.9,rx:5.7,ry:3.75});L.pit.push({x:x(6.6),y:6.0,r:.62},{x:x(9.4),y:2.0,r:.62});if(n>32)rnd('snowman',x(12.2),4.9,.5);way(X+3,f?5.4:3.0);way(X+8,4,{care:1});way(X+13.6,f?3.4:3.6);if(n>=36)L.wind=L.wind||[];if(L.wind)L.wind.push({a:X,b:X+16,p:mix(6,4.4),f:mix(1.6,3.2),dir:r()<.5?1:-1});items.push([X+8,.9],[X+8,6.9])}
  if(k==='hill'){L.run.push({a:X+1,b:X+15.5,k:'snowball',v:mix(6,9.5),n:n>=45?2:1,p:mix(2.6,1.3)});rnd('snowman',x(5),1.2,.5);rnd('snowman',x(10),6.6,.5);if(n>35)rnd('snowman',x(13.4),2,.5);way(X+8,4,{run:1});way(X+15,4,{run:1});items.push([X+8,.9],[X+13,6.8])}
  if(k==='crater'){L.pit.push({x:x(6),y:2.2,r:1.15},{x:x(9.9),y:5.4,r:1.15});way(X+3,3.8);way(X+12.8,3.8,{care:1});way(X+15,4);L.hen.push(['alien',X+8,4,n>43?1:0],['alien',X+13,4,n>45?1:0]);items.push([X+8,.9],[X+13,6.8]);if(n>42)L.run.push({a:X+1,b:X+15.5,k:'mbull',v:9,n:1,p:3.4})}
  if(k==='dust'){L.drop.push({a:X+1,b:X+15.5,k:'meteor',p:mix(1.5,.4),w:1.1});rnd('rock',X+4.6,R(1,2),.5);rnd('rock',X+9,R(5.7,6.6),.5);rnd('rock',X+13,R(1,2.2),.5);if(n>43)L.run.push({a:X+1,b:X+15.5,k:'mbull',v:9.4,n:1,p:3});way(X+8,4,{drop:1,run:1});way(X+15,4,{drop:1,run:1});items.push([X+7,.9],[X+11.4,6.8]);L.hen.push(['alien',X+10,3,n>42?1:0])}
  done();
  function done(){L.item.push(...items)}
 });
 // пять вещей (в коротких уровнях три)
 const N=n<6?3:n<11?4:5,KK=['ficus','cat','samovar','radio','jar'],P=L.item.slice();L.item=[];
 for(let i=0;i<N;i++){const p=P[Math.floor((i+.5)*P.length/N)]||[10,1.4+i];L.item.push([KK[i],p[0],p[1]])}
 {const s=new Set();L.item.forEach((it,i)=>{const q=it[1]+','+it[2];if(s.has(q)){it[1]=8+i*1.7;it[2]=i%2?1.2:6.8}s.add(it[1]+','+it[2])})}
 return L}}
if(typeof module!=='undefined')module.exports=LV;
