/* Throwaway prototype: feeds the brew screens from a real Timemore Dot over Web Bluetooth.
   The phone talks to the scale; everything is also recorded on the computer that serves the page. */
{
const u=x=>`0000${x}-0000-1000-8000-00805f9b34fb`,N=u('fff1'),W=u('fff2'),ms=()=>performance.now(),sleep=t=>new Promise(r=>setTimeout(r,t));
const hex=b=>[...b].map(x=>x.toString(16).padStart(2,'0')).join('');
let ws,q=[],dev,ch={},pend=Promise.resolve(),waits=[],lock,off=0,empty=null,buf=[],held=0,watching=false;
const tx=o=>{const j=JSON.stringify({t:Date.now(),...o});if(ws?.readyState===1)ws.send(j);else if(q.length<40000)q.push(j)};
const S={w:0,f:0,t:0},L=window.__live={S,n:0,busy:false,msg:'',dose:null,peak:0,bat:null,stage:0,on:()=>!!(dev?.gatt.connected&&ch[W]),tx};
/* a weight for the screens: a vessel that was lifted off keeps its last steady weight */
L.w=()=>S.w<-1?held:S.w;/* everything standing on the scale, whatever was tared before */
L.load=()=>Math.max(0,S.w+off-(empty??0));L.fmt=v=>v<=-100||v>=1000?String(Math.round(v)):v.toFixed(1);
const crc=a=>{let c=0xffff;for(const b of a){c^=b;for(let i=0;i<8;i++)c=c&1?(c>>1)^0xa001:c>>1}return c};
const frame=(op,c,p=[])=>{const a=[0xa5,0x5a,op,c,p.length>>8,p.length&255,...p],x=crc(a);return new Uint8Array([...a,x>>8,x&255])};
/* only reads, and the few writes already tried on this scale: timer, dose, mode, tare */
const allowed=b=>{const op=b[2],c=b[3],p=[...b.slice(6,-2)],s=p.join(),n=p[1]<<24|p[2]<<16|p[3]<<8|p[4];if(op===2)return!p.length;if(op!==3)return false;
 return({2:s==='3'||s==='2',4:p.length===5&&(p[0]===4&&n>=10&&n<=1000||s==='2,0,0,0,0'),8:['2,0','2,1','2,2'].includes(s),13:s==='0,0'})[c]===true};
async function cmd(c,p,op=3){const b=frame(op,c,p);if(!allowed(b))throw Error('blocked '+hex(b));
 for(let i=0;i<2;i++){let w;const got=new Promise(r=>{w={op,c,r};waits.push(w);setTimeout(()=>{waits=waits.filter(x=>x!==w);r(null)},1500)});tx({ev:'sent',hex:hex(b)});
  if(!ch[W])throw Error('not connected');await(pend=pend.catch(()=>{}).then(()=>ch[W].writeValueWithoutResponse(b)));const a=await got;if(a){if(op===3&&a[0]!==1)throw Error('refused');return a}if(op===3&&c!==4&&c!==8)break}throw Error('no reply')}
const steady=(n,d)=>{if(buf.length<n)return false;const l=buf.slice(-n);return Math.max(...l)-Math.min(...l)<=d};
const zero=async()=>{const w=S.w;await cmd(13,[0,0]);for(let i=0;i<15&&Math.abs(S.w)>=1;i++)await sleep(100);off+=w;held=0;buf=[];lvl=0};
L.tare=async()=>{if(L.busy)return false;L.busy=true;L.msg='';let ok=true;try{await zero()}catch(e){ok=false;fail('tare',e)}L.busy=false;return ok};
const fail=(at,e)=>{tx({ev:'error',at,err:String(e)});L.msg=e.name==='NotFoundError'?'':at==='connect'?'no connection, try again':'no reply, tap again'};
/* the brew: the scale spots the first pour and the lift itself; the separate pours are read from the weight */
/* a pour after the planned ones: a pause of PAUSE seconds, then at least MORE grams that stay. Less is a swirl or a knock */
const PAUSE=6,MORE=5;let lvl=0,rise=0,stop=0,from=null,base=0,pouring=false,plan={T:[],end:()=>0},t0=null,jump=null,tried=0;
const B=L.brew={P:[[0,1/0]],A:[],i:0,armed:false,end:null,t:()=>t0===null?-1:(ms()-t0)/1000,w:()=>t0===null?0:S.w<lvl-8?lvl:Math.max(0,S.w)};
const clear=()=>{B.P=[[0,1/0]];B.A=[];B.i=0;B.end=null;t0=null;lvl=base=rise=stop=0;from=null;pouring=false;jump=null};
L.start=p=>{plan=p;clear();B.armed=false;watching=true;tried=0;buf=[]};L.leave=()=>{watching=false};
L.arm=async()=>{if(L.busy)return;L.busy=true;L.msg='';try{await cmd(8,[2,0]);await cmd(2,[3]);await zero();const d=L.ground??L.dose;if(d>=1&&d<=100){const n=Math.round(d*10);await cmd(4,[4,n>>24&255,n>>16&255,n>>8&255,n&255])}await sleep(500);if(Math.abs(S.w)>=1)await zero();clear();B.armed=true;await cmd(8,[2,2]);tx({ev:'armed',dose:d})}catch(e){B.armed=false;fail('arm',e)}L.busy=false;tried=ms()};
const begin=()=>{if(!watching||!B.armed||t0!==null)return;clear();t0=ms();pouring=true;if(S.w>=40)jump={p:0,at:ms()};tx({ev:'brew-start'})};
const close=()=>{pouring=false;stop=rise;B.P[B.i][1]=Math.max(rise,B.P[B.i][0]+.5);B.A[B.i]=Math.round(lvl);base=lvl;from=null};
/* takes an extra pour back when its weight didn't stay */
const undo=w=>{if(B.i>=Math.max(1,plan.T.length)&&w-B.A[B.i-1]<MORE){B.P.pop();B.A.pop();B.i--;base=lvl=B.A[B.i];return true}};
L.finish=w=>{if(B.end)return;watching=false;if(t0===null){B.P=[];B.A=[];B.end={w:0,t:0}}else{const t=B.t();if(pouring)close();const f=w>0?w:B.w();while(undo(f));if(w>0)B.A[B.i]=Math.round(w);B.end={w:w>0?w:lvl,t:S.t||Math.round(t)}}
 tx({ev:'brew-done',by:w===undefined?'person':'scale',...B.end,dose:L.dose,pours:B.P.map((p,i)=>[...p.map(x=>+x.toFixed(1)),B.A[i]])})};
/* put the scale back to plain weighing after a brew */
L.idle=async()=>{if(!L.on()||L.busy||L.stage<2)return;L.busy=true;try{await cmd(8,[2,0]);await cmd(8,[2,1]);await cmd(4,[2,0,0,0,0]);await cmd(2,[3])}catch(e){tx({ev:'error',at:'idle',err:String(e)})}L.busy=false};
function sample(){const w=S.w;buf.push(w);if(buf.length>20)buf.shift();if(L.busy)return;const still=steady(5,.3);if(still){if(w>-1)held=w;const a=w+off;if(empty===null||a<empty)empty=Math.min(a,empty??0)}
 if(!watching)return;const t=B.t(),load=w+off-empty;
 /* get ready by itself once something heavy stands still on the scale */
 if(!B.armed){if(steady(15,.4)&&load>=60&&ms()-tried>4000)L.arm();return}
 if(still&&w<-5&&(t0===null||t<15&&lvl<5)){B.armed=false;clear();return}
 if(t0===null){if(steady(12,.4)&&w>5)L.arm();return}
 /* something was put on, not poured: a sudden step that then stands still */
 if(t<15){const p=buf.at(-5);if(!jump&&p>-5&&w-p>=40)jump={p,at:ms()};if(jump&&ms()-jump.at>1100){const j=jump;jump=null;if(steady(6,.5)&&w>=j.p+40){L.arm();return}}}
 const m=Math.min(...buf.slice(-4));if(m>lvl+.3){lvl=m;rise=t}
 if(pouring){if(t-rise>2.2)close()}
 else if(m>base+.5&&from===null)from=t-.4;
 if(!pouring&&steady(6,.5)&&w>(B.A[B.i-1]??0)-8)undo(w);
 if(!pouring&&m>base+1.5){/* a short stop is a top-up of the same pour, unless this pour is full and the next one is due */
  const i=B.i,n=plan.T.length,full=B.A[i]/plan.T[i];
  if(i>=n-1&&t-stop>=PAUSE&&!(full<.8)){if(m>base+MORE){B.P[++B.i]=[from??t-.4,1/0];pouring=true;rise=t}return}
  const due=plan.end(i,B.P)-t,next=i<plan.T.length-1&&(t-stop>=6?full>=.8||due<=8:full>=.95&&due<=5);if(next)B.P[++B.i]=[t-.4,1/0];else B.P[B.i][1]=1/0;pouring=true;rise=t}}
function onframe(op,c,p){for(const w of waits.filter(w=>w.op===op&&w.c===c)){waits=waits.filter(x=>x!==w);w.r(p)}if(op===3)return;const d=new DataView(p.buffer,p.byteOffset,p.length);
 if(c===1&&p.length>=8){S.w=d.getInt32(0)/10;S.f=d.getInt16(4)/10;S.t=d.getUint16(6);L.n++;sample()}
 if(c===5&&p.length>1)L.bat=p[1];
 if(c===8&&p.length>1&&p[0]===2){L.stage=p[1];if(p[1]===3&&op===1)begin();if(p[1]===5&&watching&&t0!==null)L.finish(p.length>=6?d.getInt32(2)/10:0)}}
const onbytes=e=>{const v=e.target.value,b=new Uint8Array(v.buffer,v.byteOffset,v.byteLength);tx({ev:'notify',hex:hex(b)});for(let i=0;i+8<=b.length;){if(b[i]!==0xa5||b[i+1]!==0x5a){i++;continue}const n=b[i+4]<<8|b[i+5];if(i+8+n>b.length)break;onframe(b[i+2],b[i+3],b.slice(i+6,i+6+n));i+=8+n}};
const wake=async()=>{try{lock=await navigator.wakeLock.request('screen')}catch{}};
async function open(){ch={};const s=await(await dev.gatt.connect()).getPrimaryService(u('fff0')),n=await s.getCharacteristic(N),w=await s.getCharacteristic(W);n.addEventListener('characteristicvaluechanged',onbytes);await n.startNotifications();ch={[N]:n,[W]:w};tx({ev:'subscribed'});wake();
 for(const c of[8,5])await cmd(c,[],2).catch(()=>{});if(t0===null||B.end)await L.idle()}
L.connect=async()=>{if(L.busy||L.on())return;L.busy=true;L.msg='';try{if(!dev){dev=await navigator.bluetooth.requestDevice({filters:[{namePrefix:'TIMEMORE'},{services:[u('fff0')]}],optionalServices:[u('fff0')]});
  dev.addEventListener('gattserverdisconnected',async()=>{ch={};tx({ev:'disconnected'});for(let i=0;i<20&&!L.on();i++){await sleep(1500);if(!L.busy)await open().catch(()=>{})}})}
  L.busy=false;await open()}catch(e){fail('connect',e)}L.busy=false};
const link=()=>{ws=new WebSocket(new URL('ws',location.href).href.replace(/^http/,'ws'));ws.onopen=()=>{tx({ev:'hello',page:'screens',ua:navigator.userAgent,bt:!!navigator.bluetooth});q.splice(0).forEach(j=>ws.send(j))};ws.onclose=()=>setTimeout(link,2000)};link();
document.addEventListener('visibilitychange',()=>{if(!document.hidden&&lock)wake()});
if(!navigator.bluetooth)addEventListener('DOMContentLoaded',()=>{const d=document.createElement('div');d.style.cssText='position:fixed;inset:0;z-index:99;background:#000;color:#f4f3f1;font:17px/1.5 system-ui;padding:24px;overflow:auto';d.innerHTML='<h2>Chrome needs one setting to reach the scale</h2><ol><li>Open this in a new tab:<input readonly value="chrome://flags/#unsafely-treat-insecure-origin-as-secure"></li><li>Put this in the box there and choose Enabled:<input readonly value="'+location.origin+'"></li><li>Tap Relaunch, then open this page again.</li></ol>';d.querySelectorAll('input').forEach(i=>{i.style.cssText='width:100%;font:inherit;padding:10px;margin:6px 0 14px';i.onclick=()=>i.select()});document.body.append(d)});
}
