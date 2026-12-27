const $=q=>document.querySelector(q);
/* v: colours of the page, c: card colours by taste [ground, text] */
const base={r:'26px',r2:'18px',ink:IN,mut:'#8A4A66',tile:'#fff',bi:'#fff',bar:'#fff',rest:'#fff',cold:'#2262A0',arc:'#8A4B2A'};
const TH=[
 {v:{...base,bg:'#FFD6E4',btn:'#D42A66',line:'#F2A3BF',due:'#C01F58',arc2:'#D42A66'},c:{dark:['#CDB2FF','#331560'],red:['#FF9CB0','#560B22'],none:['#FFE7A3','#4A1730'],choc:['#EFC39A','#4B2308']}},
 {v:{...base,bg:'#D9C6FF',ink:'#33195E',mut:'#5F4A8C',btn:'#D42A66',line:'#B498EC',due:'#B3164F',arc2:'#7A3FE0'},c:{dark:['#fff','#4A1730','#F0B98C'],red:['#FFD3DE','#560B22','#F0A07C'],none:['#FFF0B8','#4A1730','#E5AE78'],choc:['#FFF6E6','#4A1730','#E5AE78']}},
 {v:{...base,bg:'#FFDCC8',mut:'#8A4A3E',btn:'#C2303F',line:'#F0AE90',due:'#B3262F',arc2:'#C2303F'},c:{dark:['#A8E3D2','#0F3D35'],red:['#FFA3AF','#560B22'],none:['#FFDF85','#4A2A08'],choc:['#BFDBFF','#12315E']}},
 {v:{...base,bg:'#C2F0DE',mut:'#3F6E60',btn:'#D42A66',line:'#8FD6BC',due:'#B31A54',arc2:'#1F8A6A'},c:{dark:['#FFB8D2','#560B2E'],red:['#FFF3C4','#4A2A08'],none:['#FFCDAE','#4A1F0C'],choc:['#D9C6FF','#33195E']}},
 {v:{...base,bg:'#C6E4FF',ink:'#1B2A5E',mut:'#476391',btn:'#3348C8',line:'#93C2EE',due:'#B31A54',arc2:'#3348C8'},c:{dark:['#FFE27A','#4A2A08'],red:['#FFB0C6','#560B22'],none:['#B9F0D8','#0F3D35'],choc:['#CDB2FF','#331560']}},
 {v:{...base,bg:'#3A1B33',ink:'#FFEBD6',mut:'#D3A9BC',tile:'#572B4C',btn:'#FFB84D',bi:'#3A1B33',bar:'#2A1125',line:'#7A4469',due:'#FFB84D',arc:'#FFB84D',arc2:'#FF8FA8',rest:'#572B4C',cold:'#A9D4FF'},c:{dark:['#6B3F9E','#fff'],red:['#B5315A','#fff'],none:['#6A4560','#fff'],choc:['#8F5030','#fff']}}];
const CO=[{n:'Kenya Kiambu Gititu Peaberry',t:['blackcurrant','grapefruit','brown sugar'],a:'Washed, 14 days old',g:148,full:250,k:'dark',o:[19],z:[50,50,51],gr:5},{n:'Ethiopia Guji Shakiso Natural Anaerobic',t:['strawberry','jasmine'],a:'Anaerobic natural, 5 days old',g:996,full:1000,k:'red',gr:1},{n:'Colombia Huila',t:[],a:'Washed',g:11,full:250,k:'none',gr:0},{n:'Brazil Fazenda Santa Inês Yellow Bourbon',t:['hazelnut','milk chocolate'],a:'Natural',k:'choc',z:[50,50],gr:2}];
let BR;const fresh=()=>BR=[{c:0,r:'OK',w:'sweet, juicy',d:'Today',g:'5.0'},{c:0,r:'OK',w:'sour',d:'Today',g:'5.1'},{c:1,r:'Great',w:'floral',d:'Today',g:'1.4.0',b:1,i:1},{c:1,r:'Bad',w:'dry, bitter',d:'Yesterday',g:'6.0',b:1},{c:0,r:'Great',w:'sweet, juicy',d:'Yesterday',g:'5.2'},{c:0,r:'Bad',w:'sour',d:'Yesterday',g:'5.0'},{c:0,r:'',w:'',d:'Thu 24',g:'5.1'}];
const dg=s=>`<span class="d">${[...String(s)].map(c=>`<span class="${/\d/.test(c)?'':'p'}">${c}</span>`).join('')}</span>`,btn=(a,h,x='')=>`<button data-a="${a}" ${x}>${h}</button>`;
const line=d=>`<svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="2.200" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="${d}"/></svg>`;
const FL=line('M12 3v18M4.200 7.500l15.600 9M19.800 7.500l-15.600 9M9.500 4.500 12 7l2.500-2.500M9.500 19.500 12 17l2.500 2.500'),BA=line('M7 4h10v3H7zM7 7l-1.500 13h13L17 7'),V=[ic(BI[0]),ic(BI[1])],G=[ic(GI[0]),ic(GI[1])];
const TB=[['Coffees','M7 20C3 15 6 5 17 4c4 5 1 15-10 16zM8 18c1-5 7-6 8-12'],['Brews','M6 6h11v7a5 5 0 0 1-5 5h-1a5 5 0 0 1-5-5zM17 8h2a2 2 0 0 1 0 5h-2'],['Scale','M5 9h14v10H5zM8 9V6h8v3M10 14h4'],['Settings','M4 8h9M17 8h3M4 16h3M11 16h9M15 6v4M9 14v4']];
const tabs=()=>`<div class="tabs">${TB.map(([n,d],i)=>i<2?btn(n.toLowerCase(),line(d)+n,`aria-pressed="${page===n.toLowerCase()}"`):`<span>${line(d)}${n}</span>`).join('')}</div>`;
const plus=line('M12 5v14M5 12h14'),back=line('M19 12H5M11 6l-6 6 6 6');
const R0=449,R1=338,CY=533,pol=(r,a)=>[206+r*Math.sin(a*Math.PI/180),CY-r*Math.cos(a*Math.PI/180)].map(v=>v.toFixed(1)).join(' ');
const band=(r,w,a,b)=>`M${pol(r,a)}A${r} ${r} 0 0 1 ${pol(r,b)}L${pol(r-w,b)}A${r-w} ${r-w} 0 0 0 ${pol(r-w,a)}z`;
const dials=(w,s,tw,ts)=>{const v=TH[t].v,A=.42,B=.86;let h=`<circle cx="206" cy="${CY}" r="${R0}" fill="${v.rest}"/>`;
 const ring=(R,k,val,to,step,big,lab,col)=>{let x=`<path d="${band(R-3,28,Math.max(-40,-val*k),0)}" fill="${col}"/>`+(to>val?`<path d="${band(R-3,28,0,Math.min(40,(to-val)*k))}" fill="${col}" opacity=".28"/>`:'');const lo=Math.max(0,Math.floor((val-36/k)/step)*step);for(let n=lo;n<=val+36/k;n+=step){const a=(n-val)*k,m=n%big===0;x+=`<path d="M${pol(R-39,a)}L${pol(R-(m?59:50),a)}" stroke="${v.ink}" stroke-width="${m?2.6:1.5}" opacity="${m?1:.5}"/>`;if(m)x+=`<text transform="translate(${pol(R-78,a)}) rotate(${a})" y="5">${lab(n)}</text>`}return x};
 h+=ring(R0,A,w,tw,2,20,n=>n,v.arc)+`<circle cx="206" cy="${CY}" r="${R1}" fill="${v.bg}"/>`+ring(R1,B,s,ts,2,20,n=>`${n/60|0}:${String(n%60).padStart(2,'0')}`,v.arc2);
 return h+`<path d="M196 ${CY-R0-14}h20l-10 17z" fill="${v.ink}"/>`};
const ST=[[0,9,0,45],[9,35,45,45],[35,53,45,90],[53,66,90,90],[66,119,90,223],[119,125,223,223]],EN=[35,66,125],TG=[45,90,225];

let t=0,page='coffees',mark=null,sim=0,raf=0;fresh();
const ink2=()=>t===5?'#FFEBD6':IN;
const rate=(r,s)=>{const c={Great:'#FF8FA8',OK:'#FFD98A',Bad:'#E3CBD6'}[r],b='M3 5h20v11a9 9 0 0 1-9 9h-2a9 9 0 0 1-9-9z',due=TH[t].v.due;return svg(32,30,c?S('M23 9h2a4 4 0 0 1 0 8h-2',ink2(),2.600)+P(b,c)+S(b,ink2(),2.400)+face(13,13,.42,{Great:'joy',OK:'meh',Bad:'sad'}[r],IN,r==='Great'?'#FF4F7E':c):`<g stroke-dasharray="4 3.500">${S('M23 9h2a4 4 0 0 1 0 8h-2',due,2.200)+S(b,due,2.200)}</g>`,`width="${s}" height="${s}"`)};
/* a character that laughs when it's touched */
const pal=(h,m='happy',x='')=>`<button class="pal ${x}" data-mood="${m}" data-m="${m}" aria-label="Tickle">${h}</button>`;
const own=c=>({dark:'mug',red:'latte',none:'espresso',choc:'iced'}[c.k]);
const lvl=c=>c.g?c.g/c.full:.8,md=c=>c.g?c.g<20?'sad':'happy':'sleep';
const LEG=()=>t===5?'#FFD9A8':t===4?'#1B2A5E':t===1?'#33195E':IN;
const TOPS={dark:()=>top2('blackcurrant','grapefruit'),red:()=>top2('strawberry','jasmine'),none:()=>bear,choc:()=>top2('hazelnut','milk chocolate')},DRESS={dark:'crown',red:'bow',none:'night',choc:'cold'};
/* the small ones on the tiles */
const mini=c=>pal([()=>cup('mug',lvl(c),null,{legs:0}),()=>'',()=>cup(own(c),lvl(c),null,{leg:TH[2].c[c.k][1]}),()=>cup('mug',lvl(c),null,{legs:0,on:TOPS[c.k]()}),()=>cup('mug',lvl(c),null,{on:WEAR[DRESS[c.k]],leg:TH[4].c[c.k][1]}),()=>''][t](),md(c));
const strip=(x,cold)=>x?.length?`<div class="strip ${cold?'cold':''}">${cold?FL:BA}${x.map(n=>`<span>${n}</span>`).join('')}</div>`:'';
const cs=k=>{const[a,b,l]=TH[t].c[k];return`style="--c:${a};--ci:${b};--l:${l||a}"`},cap=s=>s[0].toUpperCase()+s.slice(1);
const fill=p=>`<span class="fill" style="height:${p*100}%"><svg viewBox="0 0 400 16" preserveAspectRatio="none"><path d="M0 9q25-9 50 0t50 0 50 0 50 0 50 0 50 0 50 0 50 0v8H0z" fill="var(--l)"/></svg></span>`,bigface=m=>svg(66,46,face(33,20,1.3,null,'#32101E'));
const legs=()=>`<svg class="legs" viewBox="0 0 120 30" width="120" height="30">${S('M34 0v17q-1 8-11 7M86 0v17q1 8 11 7',LEG(),6)}</svg>`;
const body=c=>`<b>${c.n}</b>${c.t.length?`<p>${cap(c.t.join(', '))}</p>`:''}<p class="q">${c.a}</p>`,gr=c=>`<span class="g">${c.g?`${dg(c.g)}<small>g</small>`:''}</span>`;
const tile=c=>t===1?`<div class="vessel sm" data-mood="${md(c)}" ${cs(c.k)}><i class="hd"></i>${legs()}<div class="card tile">${fill(lvl(c))}${body(c)}<div class="low">${gr(c)}${bigface()}</div>${strip(c.z,1)}</div></div>`
 :t===5?`<div class="slot"><div class="stand">${pal(cup(own(c),lvl(c),null,{leg:LEG(),st:c.g>20,steam:'#FFE6CC'}),md(c))}</div><div class="plank"></div><div class="card tile" ${cs(c.k)}>${body(c)}<div class="low">${gr(c)}</div>${strip(c.z,1)}</div></div>`
 :`<div class="card tile" ${cs(c.k)}>${body(c)}<div class="low">${gr(c)}${mini(c)}</div>${strip(c.z,1)}</div>`;
const lights=()=>`<svg class="lights" viewBox="0 0 412 44" aria-hidden="true">${S('M-4 4q52 34 104 8t104 6 104-4 108-8','#8A5A78',2.500)}${[[28,19],[66,23],[106,15],[146,18],[186,24],[226,21],[266,20],[308,15],[350,11],[390,8]].map(([x,y],i)=>`<g class="bulb" style="--d:${i*.37%2}s">${E(x,y+9,6,8,['#FFD27A','#FF9DB0','#8FD8FF','#B9F0A8'][i%4])}</g>`).join('')}</svg>`;
const hero=c=>{const p=lvl(c);return[
 ()=>`<div class="sit">${pal(cup('mug',p,null,{st:1}))}</div>`,()=>`<div class="stm">${svg(120,60,steam(W,60,56))}</div>`,
 ()=>`<div class="sit fam">${pal(cup('espresso',.8,null,{leg:LEG()}),'joy')}${pal(cup('latte',.9,null,{leg:LEG()}))}${pal(cup('mug',p,null,{st:1}),'happy')}</div>`,
 ()=>`<div class="sit">${pal(cup('mug',p,null,{on:TOPS.dark()}))}</div>`,()=>`<div class="sit">${pal(cup('mug',p,null,{on:WEAR.crown,leg:LEG()}),'joy')}</div>`,
 ()=>`${lights()}<div class="stand big1">${pal(cup('mug',p,null,{st:1,leg:LEG(),steam:'#FFE6CC'}))}</div><div class="plank"></div>`][t]()};
/* while pouring, and when rating */
const scene=()=>`<span class="jump">${[()=>cup('mug',null,null,{st:1}),()=>cup('mug',null,null,{st:1,leg:LEG()}),()=>`<span class="duo">${cup('mug',null,null,{leg:LEG()})}${cup('espresso',null,null,{leg:LEG()})}</span>`,()=>cup('mug',null,null,{on:[`<g class="only">${TOPS.dark()[0]}</g>`,'']}),()=>cup('mug',null,null,{leg:LEG(),on:['',`<g class="only">${WEAR.crown[1]}</g>`]}),()=>cup('latte',null,null,{leg:LEG(),st:1,steam:'#FFE6CC'})][t]()}</span>`;
const big=c=>{const h=`<h1>Kenya Kiambu<br>Gititu Peaberry</h1><p>${cap(c.t.join(', '))}</p><p class="q">${c.a}</p><div class="last">${rate('Great',28)}${V[0]}${G[0]}${dg('5.2')}Yesterday</div><div class="act">${gr(c)}${btn('pour','Brew','class="btn"')}</div>${strip(c.o)}${strip(c.z,1)}`;
 return t===1?`<div class="vessel" data-mood="happy" ${cs(c.k)}><i class="hd"></i>${legs()}<div class="card big">${fill(lvl(c))}<span class="bf">${bigface()}</span>${h}</div></div>`:`<div class="card big" ${cs(c.k)}>${h}</div>`};
const pages={
 coffees(){return`<div class="top">Coffees<i>Purchases</i><button aria-label="Add">${plus}</button></div>${hero(CO[0])}${big(CO[0])}<div class="two">${tile(CO[1])}${tile(CO[2])}</div><div class="fz" style="color:var(--cold)">${FL}Only in the freezer</div><div class="two">${tile(CO[3])}</div>`},
 brews(){let h='',c=-1;BR.forEach((b,i)=>{if(b.c!==c){h+=`<div class="grp"><span>${V[b.b||0]}</span>${CO[b.c].n}</div>`;c=b.c}h+=btn('rate '+i,`<span>${rate(b.r,31)}</span><span>${b.r?`<b>${b.r}</b>${b.w?', '+b.w:''}`:'<span class="due">Rate</span>'}<i>${b.d}</i></span>${G[b.i||0]}<span class="r"><b>${b.g}</b><i>15.0 g</i></span>`,`class="row ${BR[i+1]?.c===c?'':'end'}"`)});
  return`<div class="top">Brews<span class="chip">${['Great','OK','Bad'].map(r=>rate(r,25)).join('')}</span></div><div class="mon"><span>December</span><span><b>72</b> zł</span></div>${h}`},
 rate(){const b=BR[mark.i];return`<div class="rate"><div class="bar">${btn('brews',back,'aria-label="Back"')}${btn('done','Done',mark.r?'':'disabled')}</div><h1>${CO[b.c].n}</h1><i>${b.d}</i><div class="show" data-mood="${{Great:'joy',OK:'meh',Bad:'sad'}[mark.r]||'happy'}" style="--p:${{Bad:.35,OK:.7}[mark.r]||1}">${scene()}</div><div class="three">${['Bad','OK','Great'].map(r=>btn('mark '+r,rate(r,44)+r,`aria-pressed="${mark.r===r}"`)).join('')}</div></div>`}};
function pour(now){const q=matchMedia('(prefers-reduced-motion:reduce)').matches,s=Math.min(125,(now-sim)/1000*(q?60:7)),x=ST.find(a=>s<=a[1]),w=x[2]+(x[3]-x[2])*(s-x[0])/(x[1]-x[0]),on=x[3]>x[2],k=s<35?0:s<66?1:2,end=s>=125,g=Math.round(w),z=$('#sc'),p=w/223;
 $('.dial').innerHTML=dials(w,s,TG[k],EN[k]);const str=String(g).padStart(3,'0'),l=str.match(/^0{0,2}/)[0].length;$('.num').innerHTML=[...str].map((c,i)=>`<span class="d ${i<l?'o':''}"><span>${c}</span></span>`).join('')+'<small>g</small>';$('.of').innerHTML=end?'':`of <b>${TG[k]}</b> g`;
 z.dataset.mood=end?'joy':on?'wow':'happy';z.style.setProperty('--p',p);
 $('.next').innerHTML=!end&&k<2?dg(Math.ceil(EN[k]-s))+'s to next pour':'';$('.foot').innerHTML=end?btn('finish','Done','class="btn"'):`<span>time${dg(`${s/60|0}:${String(Math.floor(s%60)).padStart(2,'0')}`)}</span><span>${dg(on?((x[3]-x[2])/(x[1]-x[0])).toFixed(1):'0.0')}g/s</span>`;
 if(!end)raf=requestAnimationFrame(pour)}
function draw(){cancelAnimationFrame(raf);const o=$('.pg')?.scrollTop||0;$('#ph').className='t1 v'+(t+1);$('#ph').style.cssText=Object.entries(TH[t].v).map(([k,v])=>`--${k}:${v}`).join(';')+`;--font:'Fredoka',system-ui,sans-serif`;
 $('nav').innerHTML=TH.map((_,i)=>`<button data-t="${i}" aria-pressed="${i===t}" aria-label="Look ${i+1}">${i+1}</button>`).join('');
 if(page==='pour'){$('#ph').innerHTML=`<div class="pour">${btn('coffees',back,'class="x" aria-label="Back"')}<div class="ttl">Pour</div><svg class="dial" viewBox="0 0 412 560" aria-hidden="true"></svg><div class="num"></div><div class="of"></div><div class="scene" id="sc" data-mood="happy">${scene()}</div><div class="next"></div><div class="foot"></div></div>`;pour(performance.now())}
 else $('#ph').innerHTML=`<div class="pg">${pages[page]()}</div>${page==='rate'?'':tabs()}`;return o}
document.addEventListener('click',e=>{const n=e.target.closest('[data-t]'),b=e.target.closest('[data-a]'),f=e.target.closest('.pal,.vessel');if(n){t=+n.dataset.t;const y=draw();if($('.pg'))$('.pg').scrollTop=y;return}
 if(!b){if(f){f.dataset.m??=f.dataset.mood;f.dataset.mood='joy';f.classList.remove('hey');void f.offsetWidth;f.classList.add('hey');clearTimeout(f.w);f.w=setTimeout(()=>{f.dataset.mood=f.dataset.m;f.classList.remove('hey')},1300)}return}
 const[a,v]=b.dataset.a.split(' ');if(a==='pour'){page='pour';sim=performance.now()}else if(a==='finish'){BR.unshift({c:0,r:'',w:'',d:'Today',g:'5.2'});mark={i:0,r:''};page='rate'}else if(a==='rate'){mark={i:+v,r:BR[v].r};page='rate'}else if(a==='mark'){mark.r=v}else if(a==='done'){BR[mark.i].r=mark.r;page='brews'}else page=a;draw()});
draw();
