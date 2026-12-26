// Весь звук сделан кодом: музыка, голос бабушки, бык, куры.
const SND={on:true};
{
let A,out,mus,nb;const now=()=>A.currentTime;
SND.init=()=>{if(A){A.resume&&A.resume();return}try{A=new(window.AudioContext||window.webkitAudioContext)()}catch(e){return}
 out=A.createGain();out.gain.value=SND.on?.8:0;const c=A.createDynamicsCompressor();out.connect(c);c.connect(A.destination);mus=A.createGain();mus.gain.value=.30;mus.connect(out);
 nb=A.createBuffer(1,A.sampleRate,A.sampleRate);const d=nb.getChannelData(0);for(let i=0;i<d.length;i++)d[i]=Math.random()*2-1;next=now()+.1;setInterval(tick,90)};
SND.set=v=>{SND.on=v;if(out)out.gain.value=v?.8:0};SND.pause=p=>{if(A)p?A.suspend():A.resume()};
function tone(f,t,d,{ty='triangle',v=.2,f2,to,a=.005}={}){const o=A.createOscillator(),g=A.createGain();o.type=ty;o.frequency.setValueAtTime(f,t);if(f2)o.frequency.exponentialRampToValueAtTime(f2,t+d);g.gain.setValueAtTime(0,t);g.gain.linearRampToValueAtTime(v,t+a);g.gain.exponentialRampToValueAtTime(.001,t+d);o.connect(g);g.connect(to||out);o.start(t);o.stop(t+d+.02);return o}
function noise(t,d,{f=1000,q=1,v=.3,ty='bandpass',f2,to}={}){const s=A.createBufferSource(),b=A.createBiquadFilter(),g=A.createGain();s.buffer=nb;s.loop=true;b.type=ty;b.frequency.setValueAtTime(f,t);if(f2)b.frequency.exponentialRampToValueAtTime(f2,t+d);b.Q.value=q;g.gain.setValueAtTime(v,t);g.gain.exponentialRampToValueAtTime(.001,t+d);s.connect(b);b.connect(g);g.connect(to||out);s.start(t,Math.random()*.5);s.stop(t+d+.02)}
function voice(f,t,d,F,v,to){const o=A.createOscillator(),g=A.createGain();o.type='sawtooth';o.frequency.setValueAtTime(f*1.05,t);o.frequency.linearRampToValueAtTime(f*.93,t+d);g.gain.setValueAtTime(0,t);g.gain.linearRampToValueAtTime(v,t+.02);g.gain.linearRampToValueAtTime(0,t+d);for(const q of F){const b=A.createBiquadFilter();b.type='bandpass';b.frequency.value=q;b.Q.value=7;o.connect(b);b.connect(g)}g.connect(to||out);o.start(t);o.stop(t+d+.02)}
const VOW=[[760,1250],[480,950],[330,2100],[560,1750],[360,820]];
const X={
 say(){const t=now(),n=4+Math.random()*4|0;for(let i=0;i<n;i++)voice(255+Math.random()*90+(i===n-1?50:0),t+i*.105,.1,VOW[Math.random()*5|0],.5)},
 step(){noise(now(),.05,{f:220+Math.random()*120,v:.10,q:1.5})},
 bump(o){const t=now();tone(150,t,.16,{f2:60,v:.4});noise(t,.1,{f:700,v:.25});tone(2100,t+.03,.12,{ty:'sine',v:.07});tone(2650,t+.06,.1,{ty:'sine',v:.05})},
 tea(){noise(now()+.05,.18,{f:1800,f2:600,v:.09,q:3})},
 crash(){const t=now();noise(t,.5,{f:900,f2:150,v:.6,q:.6});tone(190,t,.35,{f2:45,v:.6,ty:'square'});for(let i=0;i<5;i++)tone(900+Math.random()*1900,t+.05+i*.05,.16,{ty:'sine',v:.08});tone(420,t+.1,.9,{f2:1500,ty:'sine',v:.16})},
 hop(){tone(230,now(),.26,{f2:660,ty:'sine',v:.26})},land(v){tone(120,now(),.12,{f2:55,v:Math.min(.5,v*.07)})},thud(){tone(140,now(),.12,{f2:60,v:.25})},
 horn(k){const t=now(),f=[392,330,466][k||0];for(const q of[0,.22])for(const m of[1,1.26])tone(f*m,t+q,.16,{ty:'square',v:.07,a:.01})},
 cluck(){const t=now();for(let i=0;i<3;i++)tone(700+i*60,t+i*.09,.07,{f2:480,ty:'square',v:.05})},hen(){const t=now();tone(620,t,.3,{f2:1250,ty:'sawtooth',v:.10});noise(t,.25,{f:3000,v:.08})},
 moo(){const t=now();voice(98,t,.85,[300,700],1.1);voice(147,t,.85,[300,900],.4)},bale(){const t=now();noise(t,.3,{f:400,v:.5});for(let i=0;i<5;i++)tone(1300+i*180,t+.2+i*.1,.12,{ty:'sine',v:.08})},
 ole(){const t=now();[523,659,784,1047].forEach((f,i)=>tone(f,t+i*.07,.22,{ty:'square',v:.08}))},item(){const t=now();[587,880].forEach((f,i)=>tone(f,t+i*.08,.2,{v:.22}))},put(){tone(330,now(),.1,{f2:200,v:.2})},cp(){const t=now();[523,784].forEach((f,i)=>tone(f,t+i*.1,.25,{v:.2}))},
 kick(k){k==='melon'?tone(210,now(),.12,{f2:110,ty:'sine',v:.4}):k==='bucket'?tone(720,now(),.25,{f2:640,v:.12,ty:'square'}):noise(now(),.12,{f:380,v:.35})},
 ahh(){const t=now();voice(190,t,.35,[700,1200],.5);voice(230,t+.55,.45,[700,1200],.6)},choo(){const t=now();noise(t,.3,{f:2500,f2:700,v:.6,q:.7});voice(260,t,.25,[400,2100],.6)},
 conf(){},grab(){const t=now();tone(420,t,.09,{f2:640,v:.22});tone(840,t+.08,.12,{v:.18})},oops(){const t=now();tone(500,t,.3,{f2:160,v:.3});noise(t,.2,{f:500,v:.35})},life(){const t=now();tone(330,t,.18,{f2:240,ty:'triangle',v:.3});tone(220,t+.18,.32,{f2:140,ty:'triangle',v:.3})},refill(){const t=now();for(let i=0;i<4;i++)tone(600+i*110,t+i*.07,.1,{v:.14})},splash(o){const t=now();noise(t,.6,{f:o?1400:300,f2:300,v:.6,q:.7});tone(300,t,.4,{f2:80,ty:'sine',v:.3})},honk(k){const t=now();k==='goose'?(voice(330,t,.16,[600,1400],.9),voice(300,t+.2,.2,[600,1400],.9)):tone(k==='alien'?900:500,t,.18,{f2:k==='alien'?1500:380,ty:'square',v:.07})},peck(){const t=now();tone(900,t,.08,{f2:300,ty:'square',v:.12});noise(t,.08,{f:1800,v:.2})},boom(k){const t=now();k==='meteor'?(noise(t,.5,{f:300,f2:80,v:.7,q:.6}),tone(110,t,.4,{f2:38,v:.5})):tone(260,t,.14,{f2:110,ty:'sine',v:.4})},smash(){noise(now(),.35,{f:1200,f2:400,v:.4,q:.6})},rumble(){noise(now(),.9,{f:140,f2:260,v:.7,q:1})},wind(){noise(now(),2.2,{f:500,f2:1100,v:.35,q:2.5})},wave(){noise(now(),1.2,{f:900,f2:350,v:.25,q:.6})},sit(){tone(180,now(),.25,{f2:90,ty:'sine',v:.35})},
 win(){const t=now();[523,659,784,1047,784,1047].forEach((f,i)=>{tone(f,t+i*.13,.3,{ty:'square',v:.09});tone(f/2,t+i*.13,.3,{v:.16})})},fail(){const t=now();[392,370,349,311].forEach((f,i)=>tone(f,t+i*.24,.34,{ty:'sawtooth',v:.10}))}};
SND.play=(n,o)=>{if(A&&A.state==='running'&&X[n])try{X[n](o)}catch(e){}};
// полька собственного сочинения: бас, аккорд, гармошка
let next=0,bt=0;SND.mode=0;
const CH=[[57,[60,64]],[57,[60,64]],[52,[59,62]],[57,[60,64]],[50,[57,62,65]],[57,[60,64]],[52,[56,59,62]],[57,[60,64]]],MEL=[[69,72,76,72],[71,69,68,69],[71,74,76,74],[72,71,69,0],[74,77,74,72],[76,72,69,72],[71,68,71,74],[72,69,69,0]],hz=n=>440*2**((n-69)/12);
function tick(){if(!A||A.state!=='running')return;if(next<now()-.5)next=now()+.05;while(next<now()+.25){const sp=SND.mode?.135:.155,b=(bt>>2)%8,q=bt%4,part=(bt>>5)%3;const c=CH[b];if(q%2===0)tone(hz(c[0]-12+(q?-5:0)),next,.18,{v:.5,to:mus});else for(const n of c[1])tone(hz(n),next,.09,{ty:'square',v:.07,to:mus});
 if(part!==1){const n=MEL[b][q];if(n)tone(hz(n+(part===2?12:0)),next,.17,{ty:'sawtooth',v:.085,to:mus,a:.02})}noise(next,.03,{f:q%2?5000:2500,v:q%2?.12:.05,to:mus});next+=sp;bt++}}
}
