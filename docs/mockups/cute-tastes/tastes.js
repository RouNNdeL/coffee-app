/* the pink look, and three places for the pictures of what a coffee tastes like */
let look=0;const HOW=['on cream','in the mug','by the words'];
const creamed=a=>a.length?[(a[2]?at(a[2],58,40,.44,-14):'')+(a[1]?at(a[1],134,34,.58,14):'')+cream[0]+at(a[0],96,4,.62,-6,'joy'),'']:bear;
const peek=a=>a.length?[(a[2]?at(a[2],96,18,.6,4):'')+(a[1]?at(a[1],124,42,.66,14):'')+at(a[0],a[1]?68:95,40,.68,-10,'joy'),'']:['',''];
const put=c=>[creamed,peek,()=>['','']][look](c.t);
const mini=c=>pal(cup('mug',lvl(c),null,{legs:0,on:put(c)}),md(c));
const hero=c=>`<div class="sit">${pal(cup('mug',lvl(c),null,{on:put(c),st:look===2}))}</div>`;
const scene=()=>{const[a]=put(CO[0]);return`<span class="jump">${cup('mug',null,null,{st:look===2,on:[look===2?CO[0].t.map((x,i)=>`<g class="only" style="transition-delay:${i*.12}s">${at(x,[34,96,158][i],[36,16,36][i],.5,[-12,0,12][i],'joy')}</g>`).join(''):`<g class="only">${a}</g>`,'']})}</span>`};
const pic=(x,s)=>svg(100,100,F[x]('happy'),`width="${s}" height="${s}"`);
const words=(c,big)=>!c.t.length?'':look<2?`<p>${cap(c.t.join(', '))}</p>`:big?`<div class="pics">${c.t.map(x=>`<span>${pic(x,46)}${cap(x)}</span>`).join('')}</div>`:`<div class="pics sm2">${c.t.map(x=>pic(x,36)).join('')}</div><p>${cap(c.t.join(', '))}</p>`;
