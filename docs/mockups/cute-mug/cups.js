/* Every cup has a body, how high the coffee may stand in it, a face and legs. */
const W='#fff',IN='#4A1730';
const CUPS={
 mug:{b:'M38 62h114v66a42 42 0 0 1-42 42H80a42 42 0 0 1-42-42z',h:'M150 84h14a20 20 0 0 1 0 44h-16',y:62,d:104,f:[95,112,1.15],l:[78,112],a:[42,128]},
 latte:{b:'M54 34h86l-9 124a12 12 0 0 1-12 12H75a12 12 0 0 1-12-12z',h:'M136 70h14a19 19 0 0 1 0 44h-16',y:36,d:130,f:[97,108,1.08],l:[86,110],a:[62,128],foam:1},
 espresso:{b:'M46 100h98v32a36 36 0 0 1-36 38H82a36 36 0 0 1-36-38z',h:'M142 112h11a14 14 0 0 1 0 31h-14',y:100,d:66,f:[95,133,1],l:[82,108],a:[50,146]},
 iced:{b:'M48 48h96l-11 112a11 11 0 0 1-11 10H70a11 11 0 0 1-11-10z',y:52,d:114,f:[96,116,1.08],l:[84,108],a:[58,130],ice:1}};
/* things to put on top or on, drawn for the mug's rim at 62: behind it, in front of it */
const cream=[E(95,60,52,16,'#FFF6E6')+E(94,45,39,14,'#FFFDF7')+E(97,32,25,11,'#FFF6E6')+P('M80 28q6-20 24-24-2 12 8 24z','#FFFDF7')+[[66,52,20,'#FF6F9F'],[88,40,-30,'#5BB8F5'],[112,50,50,'#FFC400'],[104,33,10,'#7DCB6B'],[128,56,-20,'#A47BE8'],[80,56,70,'#FFC400']].map(([x,y,a,c])=>`<rect x="${x-5}" y="${y-2}" width="10" height="4" rx="2" fill="${c}" transform="rotate(${a} ${x} ${y})"/>`).join(''),''];
const at=(n,x,y,k,r=0,m='happy')=>`<g transform="translate(${x} ${y}) rotate(${r}) scale(${k}) translate(-50 -50)">${F[n](m)}</g>`;
const top2=(a,b)=>[(b?at(b,128,36,.5,16):'')+cream[0]+at(a,96,8,.46,-6,'joy'),''];
const bear=[O(66,24,12,'#F7D9E4')+O(116,24,12,'#F7D9E4')+O(66,24,6,'#FF9DB8')+O(116,24,6,'#FF9DB8')+E(91,46,37,32,'#FFF3F7')+face(91,44,.95,'sleep',IN),E(62,64,11,9,'#FFF3F7')+E(120,64,11,9,'#FFF3F7')];
const WEAR={
 crown:['',P('M66 60 60 28l18 13 17-21 17 21 18-13-6 32z','#FFC82E')+O(60,27,5,'#FF6F9F')+O(95,18,5.5,'#5BB8F5')+O(130,27,5,'#FF6F9F')+P('M66 54h59l-1 8H66z','#F0A800')],
 bow:['',`<g transform="translate(126 58) rotate(14)">${P('M0 0-28-17q-8 17 0 34zM0 0l28-17q8 17 0 34z','#E8386F')+O(0,0,8.500,'#B81E50')}</g>`],
 cold:['',P('M40 64q-2-44 55-46 57 2 55 46z','#3F7FE0')+O(95,15,12,W)+P(rr(34,54,122,16,8),W)+S('M58 54q2-22 14-28M95 52V28M132 54q-2-22-14-28','#2F66BC',4)+P(rr(38,140,116,16,8),'#E8386F')+P('M118 150h20l3 34h-20z','#E8386F')+S('M121 170h19M122 178h19','#FFB3C7',3.500)],
 night:['',P('M40 64q8-40 62-38 40 0 58 34 6 14-4 18-10-24-34-28 14 14 28 14z','#7A5BE0')+O(157,82,10,'#FFE08A')+P(rr(34,55,122,15,7.5),'#FFE08A')+O(76,42,4,'#FFE08A')+O(108,38,4,'#FFE08A')]};
/* o.legs, o.st: steam, o.body, o.c: coffee, o.on: [behind, in front], o.leg: colour of the legs */
const cup=(kind,p,mood,o={})=>{const k=CUPS[kind],i='q'+uid++,g=o.leg||IN,B=o.body||W,[u,v]=o.on||['',''],[lx,ly]=k.a;return svg(200,212,
 `<clipPath id="${i}"><path d="${k.b}"/></clipPath>`+(o.st?steam(o.steam||W,95,k.y-10):'')+u+(k.h?S(k.h,B,13):'')+(k.ice?S('M108 60 120 8h18','#FF6F9F',8):'')+(o.legs===0?'':S(`M${k.l[0]} 168v26q-1 8-10 7M${k.l[1]} 168v26q1 8 10 7`,g,6))+P(k.b,B)+
 `<g clip-path="url(#${i})"><g class="lv" style="--h:${k.d}px;${p==null?'':`--p:${p}`}">${P(`M20 ${k.y}q19-9 38 0t38 0 38 0 38 0v170H20z`,o.c||'#8A4B2A')+(k.foam?P(`M20 ${k.y}q19-9 38 0t38 0 38 0 38 0v20q-19 9-38 0t-38 0-38 0-38 0z`,'#F6DDC0'):'')+(k.ice?[[72,18,-12],[112,24,14],[90,52,6]].map(([x,y,r])=>`<rect x="${x-13}" y="${k.y+y-16}" width="26" height="26" rx="6" fill="#fff" opacity=".55" transform="rotate(${r} ${x} ${k.y+y})"/>`).join(''):'')}</g></g>`+S(k.b,B,8)+(k.ice?P(rr(42,42,108,11,5.500),B):'')+face(...k.f,mood,'#32101E')+(o.legs===0?'':S(`M${lx} ${ly}q-20 2-24-14`,g,6,'class="wave"'))+v,'class="mug"')};
