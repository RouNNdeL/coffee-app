const $=q=>document.querySelector(q),esc=s=>s.replace(/[&<>"]/g,c=>`&#${c.charCodeAt(0)};`);
const PI=d=>`<svg class="ic" viewBox="0 0 61 48" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linejoin="round" aria-hidden="true"><path d="${d}L58 43z" fill="currentColor" fill-opacity=".2" stroke="none"/><path d="${d}"/></svg>`;
const brewers=[['Hario V60 02',ic(BI[0])],['Cafec Deep 27',ic(BI[1])]],grinders=[['Fellow Ode Gen 2',ic(GI[0])],['Timemore C3 ESP',ic(GI[1])]],profile=PI('M3 43L9 36L17 36L23 29L31 29L44 7L58 7');
const bean='<svg class="ic" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true" style="padding:4px;color:var(--soft)"><path d="M17.800 3.200C14 1.800 8.500 4.500 5.500 9.300c-2.600 4.200-2.600 8.600-.4 10.700C6 14.500 9 12.800 12 11c2.600-1.600 5-3.600 5.800-7.800zM19.300 4.200c-.9 4.600-3.500 6.900-6.400 8.600-3 1.800-5.500 3.400-6.200 8.100 3.800 1.300 8.900-1.300 11.900-6 2.700-4.300 2.900-8.700.7-10.700z"/></svg>';
const tastes={Sour:'like lemon',Bitter:'like burnt toast',Dry:'like strong tea',Weak:'watery',Strong:'too intense',Flat:'little flavour',Sweet:'',Juicy:'',Floral:''};
const K='Kenya Kiambu Gititu Peaberry',E='Ethiopia Guji Shakiso Natural Anaerobic',o=(r,w=[],n='')=>({r,w,n});
/* by: who brewed it, 0 is the owner of this phone. of: what each person thinks of it */
const NAMES=['','Maja','Aleksandra','Jan','Bartłomiej'];
const all=()=>[
 {c:E,by:1,b:1,g:1,gr:'1.4.0',day:'Today',of:{1:o('Great',['Floral'],'Best one this week.'),2:o('OK',['Weak']),4:o('Great',['Sweet','Floral'])}},
 {c:K,by:2,b:0,g:0,gr:'5.4',day:'Today',of:{2:o('Bad',['Weak','Flat'])}},
 {c:K,by:0,b:0,g:0,gr:'5.0',day:'Today',of:{0:o('OK',['Sweet','Juicy'],'Let it cool a little first, it opens up a lot.')}},
 {c:K,by:0,b:0,g:0,gr:'5.1',day:'Today',of:{0:o('OK',['Sour'])}},
 {c:E,by:1,b:1,g:1,gr:'1.5.0',day:'Yesterday',of:{1:o('Bad',['Dry','Bitter'])}},
 {c:E,by:4,b:1,g:0,gr:'6.0',day:'Yesterday',of:{4:o('OK',['Sour'])}},
 {c:E,by:0,b:1,g:1,gr:'1.4.0',day:'Yesterday',of:{0:o('Great',['Floral'])}},
 {c:K,by:0,b:0,g:0,gr:'5.2',day:'Yesterday',of:{0:o('Great',['Sweet','Juicy']),1:o('OK',['Sweet'])}},
 {c:K,by:3,b:0,g:0,gr:'5.2',day:'Yesterday',of:{3:o('Great',['Juicy']),2:o('Great',['Sweet'])}},
 {c:K,by:1,b:0,g:0,gr:'5.3',day:'Fri 25',of:{1:o('OK',['Weak'])}}];
const data=()=>all().filter(b=>b.by<N).map(b=>({...b,of:Object.fromEntries(Object.entries(b.of).filter(([k])=>+k<N))}));
const go='<svg class="go" viewBox="0 0 24 24" width="20" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m9 5 7 7-7 7"/></svg>';let N=5,way=1,kind=1,page='list',at=0,L=data(),p=0,who=new Set,draft=null,wait=null,sure=false;
/* p: 0 your own list, -1 everybody else's in one, or one person's */
const title=()=>N===2?NAMES[1]:p>0?NAMES[p]:'Others';
const btn=(a,h,x='')=>`<button data-a="${a}" ${x}>${h}</button>`,on=b=>`aria-pressed="${!!b}"`;
const cir=(r,s=27,x='')=>`<span class="c ${r||'none'} ${x}" style="--s:${s}px" aria-hidden="true"></span>`,low=w=>w.join(', ').toLowerCase();
const mine=b=>b.by===0||b.of[0],others=b=>b.by>0&&(!who.size||who.has(b.by)),shown=b=>p===0?mine(b):p<0?others(b):b.by===p||b.of[p];
/* whose rating a list and the page opened from it show */
const whose=b=>p<0?b.by:p;
const row=(b,i,last)=>{const x=b.of[whose(b)];return btn('open '+i,`<span class="cc">${cir(x?.r)}</span><span class="tx">${x?`<b>${x.r}</b><span class="quiet">${x.w.length?', '+low(x.w):''}</span>`:'<span class="due">Rate</span>'}<i>${b.day}${p<0&&N>2?', '+NAMES[b.by]:''}</i></span>${grinders[b.g][1]}<span class="r"><span class="n">${b.gr}</span><i>15.0 g</i></span>`,`class="row ${last?'last':''}"`)};
const rows=()=>{let h='',c='';const l=L.map((b,i)=>[b,i]).filter(([b])=>shown(b));l.forEach(([b,i],n)=>{if(b.c!==c){h+=`<div class="grp"><span class="g">${brewers[b.b][1]}</span><span>${b.c}</span>${go}</div>`;c=b.c}h+=row(b,i,l[n+1]?.[0].c!==b.c)});return h};
const also=b=>{const w=whose(b),l=Object.keys(b.of).map(Number).filter(k=>k!==w);return l.length?`<div class="alsos">${l.map(k=>`<div>${cir(b.of[k].r,20)}<span><b>${k?NAMES[k]:'You'}</b> <span class="quiet">${b.of[k].r+(b.of[k].w.length?', '+low(b.of[k].w):'')}</span>${b.of[k].n?`<i>${esc(b.of[k].n)}</i>`:''}</span></div>`).join('')}</div>`:''};
const words=x=>x.w.length?`<div class="words">${x.w.map(w=>`<span>${esc(w)}</span>`).join('')}</div>`:'',note=x=>x.n?`<p class="note">${esc(x.n)}</p>`:'';
const rating=x=>`<div class="rate">${['Bad','OK','Great'].map(r=>btn('rate '+r,cir(r,34)+r,on(x?.r===r))).join('')}</div>`;
const facts=b=>`<div class="gear"><div>${brewers[b.b][1]}${brewers[b.b][0]}</div><div>${grinders[b.g][1]}${grinders[b.g][0]}</div><div>${profile}3x 6x 15x</div><div>${bean}12 days old</div></div><div class="cells"><div><b>15.0<small>g</small></b>beans</div><div><b>${b.gr}</b>grind</div><div><b>2:08</b>time</div><div><b>62<small>%</small></b>TWW</div><div><b>92<small>°C</small></b>temp</div><div><b>224<small>g</small></b>water</div></div>
<table><tr><th>Time<th>Poured<th>Flow</tr>${[[35,45,'5.0'],[31,90,'4.1'],[62,224,'4.2']].map(r=>`<tr><td>${r[0]}<small>s</small><td>${r[1]}<small>g</small><td>${r[2]}<small>g/s</small></tr>`).join('')}</table>`;
const chips=(who)=>`<span class="chip">${cir('Great',20)}${cir('OK',20)}${cir('Bad',20)}</span>${who&&way===1?btn('others','<svg viewBox="0 0 24 24" width="24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="9" cy="8" r="3.500"/><path d="M2.500 19.500c0-3.800 2.800-6 6.500-6s6.500 2.200 6.500 6M15.500 4.800a3.500 3.500 0 0 1 0 6.400M18 14.200c2.200.8 3.500 2.700 3.500 5.300"/></svg>',`class="chip" aria-label="Other people's brews"`):''}${btn('filter','<svg viewBox="0 0 24 24" width="24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><path d="M4 7h16M7 12h10M10 17h4"/></svg>','class="chip" aria-label="Filter"')}`;
const month=z=>`<div class="mon"><span class="mono">December</span><span class="mono">${z}<small>zł</small></span></div>`;
const pages={
 list(){p=0;return`<div class="top"><span>Brews</span>${chips(1)}</div>${month(72)}${rows()}`},
 people(){return`<div class="bar">${btn('list','← Back')}</div><h1 style="margin-bottom:16px">Others</h1><div class="box in2">${NAMES.slice(1,N).map((n,i)=>btn('person '+(i+1),`<span>${n}</span><i style="margin-left:auto">${L.find(b=>b.by===i+1)?.day||''}</i>${go}`)).join('')}</div>`},
 theirs(){return`<div class="bar">${btn(p>0?'people':'list','← Back')}<span class="r3">${chips(0)}</span></div><h1 class="t2">${title()}</h1>${p<0&&who.size?[...who].map(w=>btn('who '+w,NAMES[w]+'<span aria-hidden="true">×</span>','class="on"')).join(''):''}<div class="mon mono">December</div>${rows()}`},
 brew(){const b=L[at],w=whose(b),x=b.of[w],d=b.day.toLowerCase(),by=p===0?b.by?NAMES[b.by]:'':b.by===w&&p>0||N===2?'':b.by?NAMES[b.by]:'you';
  const right=p===0?btn('edit','Edit'):b.by===0?'':b.of[0]?'<span class="quiet">Joined</span>':btn('join','Join');
  return`<div class="bar">${btn(p?'theirs':'list','← Back')}${right}</div><h1 class="to"><span>${b.c}</span>${go}</h1>${x?`<div class="head">${cir(x.r,34)}${x.r}<i>${d}${by?', by '+by:''}</i></div>${words(x)}${note(x)}`:`<p class="d">${b.day}</p>${rating()}`}${also(b)}${facts(b)}`},
 edit(){const b=L[at],x=draft;return`<div class="bar">${wait?btn('cancel','← Back'):'<span></span>'}${btn('done','Done',x?.r?'':'disabled')}</div><h1>${b.c}</h1>${wait?`<p class="d">${b.day}, by ${NAMES[b.by]}</p>`:''}${rating(x)}<div class="taste">${Object.keys(tastes).map(w=>btn('word '+w,w+(tastes[w]?`<i>${tastes[w]}</i>`:''),on(x.w.includes(w)))).join('')}</div><label>Note<input id="note" value="${esc(x.n)}" placeholder="Add"></label>${wait?'':b.by?btn('ask','Remove from my brews','class="wide"'):'<p class="d" style="margin:26px 0 0;text-align:center">Brewer, grinder, grind and Delete, as now</p>'}`},
 filter(){return`<div class="bar">${btn(p?'theirs':'list','← Back')}</div>${!p&&way===2?`<div class="box in2">${btn('others',`<span>${N===2?NAMES[1]+'’s brews':'Other people’s brews'}</span>${go}`)}</div>`:''}${p<0&&N>2?`<h2>Brewed by</h2><div class="opts">${NAMES.slice(1,N).map((n,i)=>btn('who '+(i+1),n,on(who.has(i+1)))).join('')}</div>`:''}<h2>Brewer</h2><div class="opts">${brewers.map(x=>`<span>${x[1]}${x[0]}</span>`).join('')}</div><h2>Grinder</h2><div class="opts">${grinders.map(x=>`<span>${x[1]}${x[0]}</span>`).join('')}</div><h2>Country</h2><div class="opts c3">${['Ethiopia','Kenya'].map(x=>`<span>${x}</span>`).join('')}</div><div class="foot">${btn(p?'theirs':'list',`Show ${L.filter(shown).length} brews`)}</div>`}};
let was='';
function draw(keep){const y=keep?$('.pg')?.scrollTop:0,fresh=was!==page,f=document.activeElement?.dataset?.a;was=page;
 $('#nav').innerHTML=[['way','Way in',[1,2]],['kind','Others',[1,2]],['N','People',[2,5]]].map(([k,t,l])=>`<span>${t}</span>`+l.map(v=>`<button data-v="${k} ${v}" aria-label="${t} ${v}" ${k==='kind'&&N===2?'disabled':''} ${on({way,kind,N}[k]===v)}>${v}</button>`).join('')).join('');
 const tabs=page==='list'?`<div class="tabs">${[['Coffees','M7 20C3 15 6 5 17 4c4 5 1 15-10 16zM8 18c1-5 7-6 8-12'],['Brews','M6 6h11v7a5 5 0 0 1-5 5h-1a5 5 0 0 1-5-5zM17 8h2a2 2 0 0 1 0 5h-2'],['Scale','M5 9h14v10H5zM8 9V6h8v3M10 14h4'],['Settings','M4 8h9M17 8h3M4 16h3M11 16h9M15 6v4M9 14v4']].map(([t,d])=>`<span class="${t==='Brews'?'y':''}"><svg viewBox="0 0 24 24" width="24" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round" stroke-linecap="round" aria-hidden="true"><path d="${d}"/></svg>${t}</span>`).join('')}</div>`:'';
 $('#ph').innerHTML=`<div class="pg ${fresh?'in':''}" ${sure?'inert':''}>${pages[page]()}</div>${tabs}${sure?`<div id="dim"><div id="pop" class="up mid" role="dialog" aria-modal="true"><h2>Remove from your brews?</h2><p>${NAMES[L[at].by]} keeps it.</p>${btn('drop','Remove','class="b"')}${btn('no','Cancel','class="b keep"')}</div></div>`:''}`;
 if(y)$('.pg').scrollTop=y;if(keep&&f)document.querySelector(`#ph [data-a="${CSS.escape(f)}"]`)?.focus({preventScroll:true})}
document.addEventListener('click',e=>{const s=e.target.closest('[data-v]'),t=e.target.closest('[data-a]'),n=$('#note');if(n&&draft)draft.n=n.value.trim();
 if(s){const[k,v]=s.dataset.v.split(' ');if(k==='way')way=+v;if(k==='kind')kind=+v;if(k==='N'){N=+v;L=data()}who.clear();page='list';if(k==='kind'){p=-1;page=kind===1?'theirs':'people'}sure=false;wait=draft=null;return draw(0)}
 if(e.target.id==='dim'){sure=false;return draw(1)}
 if(!t)return;const[a,...r]=t.dataset.a.split(' '),v=r.join(' '),b=L[at];let keep=1;const to=x=>{page=x;keep=0};
 if(a==='open'){at=+v;to('brew')}else if(['list','filter','theirs','people'].includes(a))to(a);
 else if(a==='others'){p=-1;to(N>2&&kind===2?'people':'theirs')}else if(a==='person'){p=+v;to('theirs')}
 else if(a==='who')who.has(+v)?who.delete(+v):who.add(+v);
 else if(a==='edit'){draft={...b.of[0],w:[...b.of[0].w]};to('edit')}
 else if(a==='join'){wait=true;draft=o('');to('edit')}
 else if(a==='cancel'){wait=draft=null;to('brew')}
 else if(a==='done'){b.of[0]=draft;const j=wait;wait=draft=null;p=0;to(j?'list':'brew')}
 else if(a==='rate'){if(page==='brew'){draft=o(v);to('edit')}else draft.r=v}
 else if(a==='word')draft.w=draft.w.includes(v)?draft.w.filter(w=>w!==v):[...draft.w,v];
 else if(a==='ask')sure=true;else if(a==='no')sure=false;else if(a==='drop'){delete b.of[0];draft=null;sure=false;p=0;to('list')}
 draw(keep)});
draw(0);
