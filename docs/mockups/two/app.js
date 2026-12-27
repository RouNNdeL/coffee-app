const $=q=>document.querySelector(q),esc=s=>s.replace(/[&<>"]/g,c=>`&#${c.charCodeAt(0)};`);
const PI=d=>`<svg class="ic" viewBox="0 0 61 48" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linejoin="round" aria-hidden="true"><path d="${d}L58 43z" fill="currentColor" fill-opacity=".2" stroke="none"/><path d="${d}"/></svg>`;
const brewers=[['Hario V60 02',ic(BI[0])],['Cafec Deep 27',ic(BI[1])]],grinders=[['Fellow Ode Gen 2',ic(GI[0])],['Timemore C3 ESP',ic(GI[1])]],profile=PI('M3 43L9 36L17 36L23 29L31 29L44 7L58 7');
const bean='<svg class="ic" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true" style="padding:4px;color:var(--soft)"><path d="M17.800 3.200C14 1.800 8.500 4.500 5.500 9.300c-2.600 4.200-2.600 8.600-.4 10.700C6 14.500 9 12.800 12 11c2.600-1.600 5-3.600 5.800-7.800zM19.300 4.200c-.9 4.600-3.500 6.900-6.400 8.600-3 1.800-5.500 3.400-6.200 8.100 3.800 1.300 8.900-1.300 11.900-6 2.700-4.300 2.900-8.700.7-10.700z"/></svg>';
const tastes={Sour:'like lemon',Bitter:'like burnt toast',Dry:'like strong tea',Weak:'watery',Strong:'too intense',Flat:'little flavour',Sweet:'',Juicy:'',Floral:''};
const K='Kenya Kiambu Gititu Peaberry',E='Ethiopia Guji Shakiso Natural Anaerobic',o=(r,w=[],n='')=>({r,w,n});
/* by: 0 is the owner of this phone, 1 the other one. of: what each of them thinks */
const data=()=>[
 {c:K,by:0,b:0,g:0,gr:'5.0',day:'Today',of:[o('OK',['Sweet','Juicy'],'Let it cool a little first, it opens up a lot.'),o('Great',['Floral'],'Best one this week.')]},
 {c:K,by:0,b:0,g:0,gr:'5.1',day:'Today',of:[o('OK',['Sour']),null]},
 {c:E,by:1,b:1,g:1,gr:'1.4.0',day:'Today',of:[null,o('Great',['Floral'])]},
 {c:E,by:1,b:1,g:1,gr:'1.5.0',day:'Yesterday',of:[o('OK',['Dry']),o('Bad',['Dry','Bitter'])]},
 {c:K,by:0,b:0,g:0,gr:'5.2',day:'Yesterday',of:[null,o('Great',['Sweet'])]},
 {c:K,by:0,b:0,g:0,gr:'5.2',day:'Yesterday',of:[o('Great',['Sweet','Juicy']),null]}];
const go='<svg class="go" viewBox="0 0 24 24" width="20" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m9 5 7 7-7 7"/></svg>',HER='Maja';let way=1,page='list',at=0,L=data(),who=new Set,edit=false,me='';
const btn=(a,h,x='')=>`<button data-a="${a}" ${x}>${h}</button>`,on=b=>`aria-pressed="${!!b}"`;
const cir=(r,s=27,x='')=>`<span class="c ${r||'none'} ${x}" style="--s:${s}px" aria-hidden="true"></span>`,low=w=>w.join(', ').toLowerCase();
const says=(p,x='')=>p?`<b>${x}${p.r}</b><span class="quiet">${p.w.length?', '+low(p.w):''}</span>`:'';
/* the first circle is yours. On a brew by the other person that you haven't rated it's theirs */
const main=b=>b.of[0]?0:b.by===1?1:0, second=b=>b.of[0]&&b.of[1]||!b.of[0]&&b.by===0&&b.of[1]?b.of[1]:null;
const rows={
 1:b=>{const m=main(b),s=second(b);return[`<span class="two1">${cir(b.of[m]?.r)}${s?cir(s.r,15):''}</span>`,(b.of[m]?says(b.of[m]):'<span class="due">Rate</span>')+`<i>${b.day}${b.by?', '+HER:''}</i>`]},
 2:b=>{const m=main(b),s=second(b);return[cir(b.of[m]?.r),(b.of[m]?says(b.of[m],m?HER+': ':''):'<span class="due">Rate</span>')+(s?`<span class="l2">${cir(s.r,14)}<span>${HER}: ${s.r}<span class="quiet">${s.w.length?', '+low(s.w):''}</span></span></span>`:'')+`<i>${b.day}${b.by&&m===0?', by '+HER:''}</i>`]},
 3:b=>{const m=main(b),s=second(b);return[cir(b.of[m]?.r)+(s?cir(s.r):''),(s?`<b>${b.of[0]?b.of[0].r:'<span class="due">Rate</span>'}</b><span class="quiet"> and </span><b>${s.r}</b>`:b.of[m]?says(b.of[m]):'<span class="due">Rate</span>')+`<i>${b.day}${b.by?', '+HER:''}</i>`]},
 4:b=>{const m=main(b),s=second(b);return[`<span class="two4">${s?cir(s.r,27,'her'):''}${cir(b.of[m]?.r,27,m?'her':'')}</span>`,(b.of[m]?says(b.of[m]):'<span class="due">Rate</span>')+`<i>${b.day}${b.by?', '+HER:''}</i>`]}};
const row=(b,i,last)=>{const[c,t]=rows[way](b);return btn('open '+i,`<span class="cc">${c}</span><span class="tx">${t}</span>${grinders[b.g][1]}<span class="r"><span class="n">${b.gr}</span><i>15.0 g</i></span>`,`class="row ${way===2&&second(b)?'tall':''} ${last?'last':''}"`)};
const words=(p,x='')=>p.w.length?`<div class="words ${x}">${p.w.map(w=>`<span>${esc(w)}</span>`).join('')}</div>`:'',note=(p,x='')=>p.n?`<p class="note ${x}">${esc(p.n)}</p>`:'';
const tiles=b=>`<div class="rate">${['Bad','OK','Great'].map(r=>btn('rate '+r,cir(r,34)+r,on(b.of[0]?.r===r))).join('')}</div>`;
const ask=`<div class="ask"><span>How was it for you?</span>${['Bad','OK','Great'].map(r=>btn('rate '+r,cir(r,29),`aria-label="${r}"`)).join('')}</div>`;
const head=(p,d='',x='')=>`<div class="head">${cir(p.r,34,x)}${p.r}<i>${d}</i></div>`;
const said={
 1:b=>{const[y,h]=b.of,d=b.day.toLowerCase();if(!y&&b.by)return head(h,`${HER}, ${d}`)+words(h)+note(h)+ask;
  return(y?head(y,b.by?`${d}, by ${HER}`:d)+words(y)+note(y):`<p class="d">${b.day}</p>`+tiles(b))+(h?`<div class="also">${cir(h.r,22)}<span><b>${HER}</b> ${h.r}<span class="quiet">${h.w.length?', '+low(h.w):''}</span>${h.n?`<i>${esc(h.n)}</i>`:''}</span></div>`:'')},
 2:b=>{const[y,h]=b.of,d=b.day.toLowerCase(),one=(n,p)=>`<h3>${n}</h3>${head(p)}${words(p)}${note(p)}`;
  return`<p class="d">${b.day}${b.by?', brewed by '+HER:''}</p>`+(y?(h?one('You',y):head(y)+words(y)+note(y)):b.by?'':tiles(b))+(h?`<div class="${y||!b.by?'next':''}">${one(HER,h)}</div>`:'')+(!y&&b.by?ask:'')},
 3:b=>{const[y,h]=b.of,box=(n,p)=>`<div class="half"><i>${n}</i>${cir(p.r,44)}<b>${p.r}</b><span>${esc(p.w.join(', '))}</span></div>`,notes=[y,h].map((p,i)=>p?.n?`<p class="note">${h&&y?`<span class="quiet">${i?HER:'You'}: </span>`:''}${esc(p.n)}</p>`:'').join('');
  return`<p class="d">${b.day}${b.by?', brewed by '+HER:''}</p>`+(y&&h?`<div class="halves">${box('You',y)}${box(HER,h)}</div>`+notes:y?head(y)+words(y)+note(y):b.by?`<div class="halves">${box(HER,h)}${btn('mine',`<i>You</i>${cir('',44)}<b class="due">Rate</b>`,'class="half"')}</div>`+notes:h?`<div class="halves">${btn('mine',`<i>You</i>${cir('',44)}<b class="due">Rate</b>`,'class="half"')}${box(HER,h)}</div>`+notes:tiles(b))},
 4:b=>{const[y,h]=b.of,d=b.day.toLowerCase();return(y?head(y,b.by?`${d}, by ${HER}`:d):b.by?'':`<p class="d">${b.day}</p>`+tiles(b))+(h?`<div style="margin-top:${y||!b.by?'12px':0}">${head(h,y||!b.by?'':`${HER}, ${d}`,'her')}</div>`:'')+`<div class="words">${[...(y?.w||[]).map(w=>`<span>${w}</span>`),...(h?.w||[]).map(w=>`<span class="her">${w}</span>`)].join('')}</div>`+(y?note(y):'')+(h?note(h,'her'):'')+(!y&&b.by?ask:'')}};
const facts=b=>`<div class="gear"><div>${brewers[b.b][1]}${brewers[b.b][0]}</div><div>${grinders[b.g][1]}${grinders[b.g][0]}</div><div>${profile}3x 6x 15x</div><div>${bean}12 days old</div></div><div class="cells"><div><b>15.0<small>g</small></b>beans</div><div><b>${b.gr}</b>grind</div><div><b>2:08</b>time</div><div><b>62<small>%</small></b>TWW</div><div><b>92<small>°C</small></b>temp</div><div><b>224<small>g</small></b>water</div></div>
<table><tr><th>Time<th>Poured<th>Flow</tr>${[[35,45,'5.0'],[31,90,'4.1'],[62,224,'4.2']].map(r=>`<tr><td>${r[0]}<small>s</small><td>${r[1]}<small>g</small><td>${r[2]}<small>g/s</small></tr>`).join('')}</table>`;
const pages={
 list(){let h='',c='';const l=L.map((b,i)=>[b,i]).filter(([b])=>!who.size||who.has(b.by));l.forEach(([b,i],n)=>{if(b.c!==c){h+=`<div class="grp"><span class="g">${brewers[b.b][1]}</span><span>${b.c}</span>${go}</div>`;c=b.c}h+=row(b,i,l[n+1]?.[0].c!==b.c)});
  return`<div class="top"><span>Brews</span><span class="chip">${cir('Great',20)}${cir('OK',20)}${cir('Bad',20)}</span>${btn('filter','<svg viewBox="0 0 24 24" width="24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><path d="M4 7h16M7 12h10M10 17h4"/></svg>','class="chip" aria-label="Filter"')}</div>${[...who].map(w=>btn('who '+w,(w?HER:'Your brews')+'<span aria-hidden="true">×</span>','class="on"')).join('')}<div class="mon"><span class="mono">December</span><span class="mono">72<small>zł</small></span></div>${h}`},
 brew(){const b=L[at];return`<div class="bar">${btn('list','← Back')}${btn(b.of[0]||!b.by?'edit':'mine',b.by&&!b.of[0]?'Rate':'Edit')}</div><h1 class="to"><span>${b.c}</span>${go}</h1>${said[way](b)}${facts(b)}`},
 edit(){const b=L[at],p=b.of[0];return`<div class="bar one">${btn('done','Done')}</div><h1>${b.c}</h1>${tiles(b)}${p?`<div class="taste">${Object.keys(tastes).map(w=>btn('word '+w,w+(tastes[w]?`<i>${tastes[w]}</i>`:''),on(p.w.includes(w)))).join('')}</div><label>Note<input id="note" value="${esc(p.n)}" placeholder="Add"></label>`:''}`},
 filter(){return`<div class="bar">${btn('list','← Back')}</div><h2>Brewed by</h2><div class="opts">${['You',HER].map((n,i)=>btn('who '+i,n,on(who.has(i)))).join('')}</div><h2>Brewer</h2><div class="opts off">${brewers.map(x=>`<span>${x[1]}${x[0]}</span>`).join('')}</div><h2>Grinder</h2><div class="opts off">${grinders.map(x=>`<span>${x[1]}${x[0]}</span>`).join('')}</div><h2>Country</h2><div class="opts off c3">${['Ethiopia','Kenya'].map(x=>`<span>${x}</span>`).join('')}</div><div class="foot">${btn('list',`Show ${L.filter(b=>!who.size||who.has(b.by)).length} brews`)}</div>`},
 first(){return`<div style="height:58px"></div><h1 style="font-size:27px;margin-bottom:20px">Whose phone is this?</h1><div class="names">${['Tom',HER].map(n=>btn('me '+n,n,on(me===n))).join('')}</div><label>Someone new<input id="new" placeholder="Name"></label><div class="foot">${btn('go','Next',me?'':'disabled')}</div>`}};
let was='';
function draw(keep){const y=keep?$('.pg')?.scrollTop:0,fresh=was!==page,f=document.activeElement?.dataset?.a;was=page;
 $('#nav').innerHTML=['1 Badge','2 Lines','3 Pair','4 Colour'].map((t,i)=>`<button data-v="${i+1}" ${on(way===i+1&&page!=='first')}>${t}</button>`).join('')+`<button data-v="0" ${on(page==='first')}>First start</button>`;
 $('#ph').innerHTML=`<div class="pg ${fresh?'in':''}">${pages[page]()}</div>`;if(y)$('.pg').scrollTop=y;if(keep&&f)document.querySelector(`#ph [data-a="${CSS.escape(f)}"]`)?.focus({preventScroll:true})}
const keepNote=()=>{const n=$('#note');if(n&&L[at].of[0])L[at].of[0].n=n.value.trim()};
document.addEventListener('click',e=>{const s=e.target.closest('[data-v]'),t=e.target.closest('[data-a]');keepNote();
 if(s){const v=+s.dataset.v;if(!v)page='first';else{way=v;if(page!=='brew')page='list'}return draw(0)}
 if(!t)return;const[a,...r]=t.dataset.a.split(' '),v=r.join(' '),b=L[at];let keep=1;
 if(a==='open'){at=+v;page='brew';keep=0}else if(a==='list'||a==='filter'){page=a;keep=0}else if(a==='edit'||a==='mine'){page='edit';keep=0}else if(a==='done'){page='brew';keep=0}
 else if(a==='rate'){b.of[0]?b.of[0].r=v:b.of[0]=o(v);if(page==='brew'){page='edit';keep=0}}
 else if(a==='word'){const p=b.of[0];p.w=p.w.includes(v)?p.w.filter(w=>w!==v):[...p.w,v]}
 else if(a==='who'){who.has(+v)?who.delete(+v):who.add(+v)}
 else if(a==='me')me=v;else if(a==='go'){me='';page='list';keep=0}
 draw(keep)});
document.addEventListener('input',e=>{if(e.target.id==='new'){me=e.target.value.trim();$('[data-a=go]').disabled=!me;document.querySelectorAll('.names button').forEach(b=>b.setAttribute('aria-pressed',false))}});
window.mock={set:(w,p,i=0)=>{way=w;page=p;at=i;L=data();draw(0)}};draw(0);
