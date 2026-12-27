/* Characters. A face without a mood carries them all, and data-mood on something around it picks one. */
const P=(d,f,x='')=>`<path d="${d}" fill="${f}" ${x}/>`,S=(d,c,w=4,x='')=>`<path d="${d}" fill="none" stroke="${c}" stroke-width="${w}" stroke-linecap="round" stroke-linejoin="round" ${x}/>`,O=(x,y,r,f,k='')=>`<circle cx="${x}" cy="${y}" r="${r}" fill="${f}" ${k}/>`,E=(x,y,a,b,f,k='')=>`<ellipse cx="${x}" cy="${y}" rx="${a}" ry="${b}" fill="${f}" ${k}/>`;
const svg=(w,h,s,x='')=>`<svg viewBox="0 0 ${w} ${h}" aria-hidden="true" ${x}>${s}</svg>`;
function face(x,y,k,mood,ink='#3A1626',cheek='#FF7D9C'){
 const e=(d)=>S(d,ink,3.4),eyes=`<g class="blink">${O(-13,0,4.2,ink)+O(13,0,4.2,ink)+O(-11.6,-1.5,1.4,'#fff')+O(14.4,-1.5,1.4,'#fff')}</g>`;
 const ch=E(-21,9,5.5,3.6,cheek)+E(21,9,5.5,3.6,cheek);
 const M={happy:eyes+ch+e('M-5 7q5 6 10 0'),
  joy:e('M-19 2q6-9 12 0M7 2q6-9 12 0')+ch+P('M-7 6h14q-1 10-7 10t-7-10z',ink)+P('M-4 13q4-3 8 0-2 3-4 3t-4-3z','#FF6B81'),
  wow:eyes+ch+E(0,10,3.6,4.6,ink),
  meh:`<g class="blink">${O(-13,0,4.2,ink)+O(13,0,4.2,ink)}</g>`+e('M-5 10h10'),
  sad:`<g class="blink">${O(-13,1,4.2,ink)+O(13,1,4.2,ink)}</g>`+e('M-5 13q5-6 10 0M-20-7l8-3M20-7l-8-3')+P('M-17 8q-5 7 0 9 5-2 0-9z','#5BB8F5','class="tear"'),
  sleep:e('M-18 1q5 5 10 0M8 1q5 5 10 0')+ch+e('M-3 8q3 3 6 0')};
 return `<g transform="translate(${x} ${y}) scale(${k})">${mood?M[mood]:Object.keys(M).map(m=>`<g class="m m-${m}">${M[m]}</g>`).join('')}</g>`}
let uid=0;
const steam=(c,x=95,y=52)=>`<g class="steam">${S(`M${x-22} ${y}q-8-9 0-17t0-17`,c,5)+S(`M${x} ${y}q-8-9 0-17t0-17`,c,5)+S(`M${x+22} ${y}q-8-9 0-17t0-17`,c,5)}</g>`;

/* 1 a glass mug, filled as far as there is coffee */
const mug=(p,mood,legs=1,st=1,c='#8A4B2A')=>{const i='g'+uid++,b='M38 62h114v66a42 42 0 0 1-42 42H80a42 42 0 0 1-42-42z';return svg(200,212,
 `<clipPath id="${i}"><path d="${b}"/></clipPath>`+(st?steam('#fff'):'')+S('M150 84h14a20 20 0 0 1 0 44h-16','#fff',13)+(legs?S('M78 168v26q-1 8-10 7M112 168v26q1 8 10 7','#4A1730',6):'')+P(b,'#fff')+`<g clip-path="url(#${i})"><g class="lv" ${p==null?'':`style="--p:${p}"`}>${P('M20 62q19-9 38 0t38 0 38 0 38 0v120H20z',c)}</g></g>`+S(b,'#fff',8)+face(95,112,1.15,mood,p>.45||p==null?'#2A0E18':'#3A1626')+(legs?S('M42 128q-20 2-24-14','#4A1730',6,'class="wave"'):''),'class="mug"')};

/* 2 the cat: lying on a card, and sitting */
const CF='#FBE3BF',CB='#D98E4A',CI='#3B1F2E';
const head=(x,y,k,mood)=>`<g transform="translate(${x} ${y}) scale(${k})">${P('M-36-8 -34-46q1-5 5-2L-8-30zM36-8 34-46q-1-5-5-2L8-30z',CF)+P('M-30-18-29-37-16-28zM30-18 29-37 16-28z','#FF9DB0')+E(0,0,40,33,CF)+P('M-6-33h12l-2 17h-8zM-22-29l8-3 2 13zM22-29l-8-3-2 13z',CB)}${face(0,2,1,mood,CI,'#FF9DB0')}${P('M-3.500 6h7L0 9.500z','#E8617C')+S('M-34 6l-16-3M-34 12l-15 3M34 6l16-3M34 12l15 3',CF,2)}</g>`;
const catLie=mood=>svg(270,190,`<g class="tail">${S('M226 92q26 14 18 46t-22 34',CB,17)}</g>`+P('M52 112q-6-66 62-74 88-10 118 34 14 24 4 40z',CF)+P('M130 37q20-2 38 3l-9 26q-14 4-24-3zM186 46q18 7 30 20l-20 18q-14-8-16-20z',CB)+E(196,108,30,10,CF)+head(74,66,1.05,mood)+`${E(52,112,15,10,CF)+E(96,112,15,10,CF)}`+S('M48 114v5M56 114v5M92 114v5M100 114v5',CB,2.6),'class="catlie"');
const catSit=mood=>svg(200,220,`<g class="tail2">${S('M140 192q42 0 34-40t10-44',CB,16)}</g>`+P('M52 204q-10-92 48-104 58 12 48 104z',CF)+P('M78 106q22-10 44 0l-8 20q-14 6-28 0z','#fff')+P('M145 150q-14-2-18 8 6 10 22 8zM144 176q-12 0-14 8 6 6 18 5z',CB)+head(100,72,1.2,mood)+E(78,202,19,11,CF)+E(122,202,19,11,CF)+S('M73 204v5M83 204v5M117 204v5M127 204v5',CB,2.6));
const paw=(r,s)=>{const c={Great:'#FFC857',OK:'#FFC857',Bad:'#A99BD0'}[r]||'#FF9DB0',i='p'+uid++,d=E(16,21,8.5,7,c)+E(5,14,3.4,4.4,c)+E(12,7.5,3.500,4.800,c)+E(20,7.5,3.500,4.800,c)+E(27,14,3.4,4.4,c),ln=d.replace(/fill="[^"]+"/g,`fill="none" stroke="${c}" stroke-width="1.900" ${r?'':'stroke-dasharray="3 2.500"'}`);
 return svg(32,32,r==='Great'?d:r==='OK'?`<clipPath id="${i}"><path d="M0 16h32v16H0z"/></clipPath>${ln}<g clip-path="url(#${i})">${d}</g>`:ln,`width="${s}" height="${s}"`)};

/* 3 stickers of what a coffee tastes like */
const F={blackcurrant:m=>S('M50 30q4-18 20-20','#3E8E41',6)+P('M50 26q-22-16-34 2 20 12 34-2z','#58B95C')+O(32,46,22,'#4B2A8C')+O(70,46,22,'#5A35A5')+O(51,72,25,'#6B43BF')+face(51,70,.72,m,'#160A33','#FF8FC0')+O(24,38,4,'#8F6BE0')+O(64,37,4,'#8F6BE0'),
 grapefruit:m=>P('M6 34a44 44 0 0 0 88 0z','#FF9A3C')+P('M13 34a37 37 0 0 0 74 0z','#FFF0DC')+P('M18 36h28L30 60q-10-9-12-24zM54 36h28q-2 15-12 24zM35 63l15-22 15 22q-14 8-30 0z','#FF5C6E')+face(50,45,.72,m,'#4A0B1D','#FFC2C9'),
 'brown sugar':m=>P('M12 34 50 16l38 18-38 18z','#E2A868')+P('M12 34v36l38 20V52z','#C9833F')+P('M88 34v36L50 90V52z','#B06C2D')+face(50,60,.78,m,'#3A1B06','#FFB38A'),
 strawberry:m=>P('M50 94Q8 66 14 36q6-16 36-12 30-4 36 12 6 30-36 58z','#FF3B56')+P('M50 28q-22 10-28-6 14-4 20 0-2-10 8-14 10 4 8 14 6-4 20 0-6 16-28 6z','#3FAE4E')+[[28,42],[72,42],[38,76],[62,76],[50,86]].map(([x,y])=>E(x,y,2,3.2,'#FFE08A')).join('')+face(50,54,.85,m,'#4A0512','#FFB0BC'),
 jasmine:m=>[0,72,144,216,288].map(a=>E(50,24,15,21,'#FFF6FB',`transform="rotate(${a} 50 50)" stroke="#F3C6DD" stroke-width="2"`)).join('')+O(50,50,19,'#FFD23E')+face(50,48,.62,m,'#5A3500','#FF9A6B'),
 hazelnut:m=>P('M50 94Q12 80 16 44h68q4 36-34 50z','#C67B3B')+P('M12 46q4-28 38-28t38 28q-12 8-19 0-9 8-19 0-10 8-19 0-9 8-19 0z','#7FB04A')+face(50,64,.8,m,'#3A1B06','#FFB38A'),
 'milk chocolate':m=>`<g transform="rotate(-8 50 50)">${P('M18 10h64v80H18z','#7A4526')+P('M23 15h25v21H23zM52 15h25v21H52z','#95593A')+P('M14 44h72v48H14z','#FF6FA0')+P('M14 44l9 7 9-7 9 7 9-7 9 7 9-7 9 7 9-7v14H14z','#FFD6E4')}${face(50,70,.8,m,'#4A0B2A','#FFC2D8')}</g>`,
 bag:m=>P('M20 24h60l8 66H12z','#39B9A5')+P('M20 12h60v14H20z','#1E8F7F')+face(50,56,.95,m,'#07352F','#FFB0A0')};
const sticker=(n,s,mood='happy',rot=0)=>{const a=F[n](mood);return `<span class="st" style="width:${s}px;height:${s}px;--r:${rot}deg">${svg(116,116,`<g transform="translate(8 8)"><g class="out">${a}</g>${a}</g>`)}</span>`};
const smile=(r,s)=>{const c={Great:'#FFC400',OK:'#7ED0FF',Bad:'#D5D2E6'}[r];return svg(32,32,c?O(16,16,15,c)+face(16,14.5,.62,{Great:'joy',OK:'meh',Bad:'sad'}[r],'#1D1B3A',r==='Great'?'#FF8A5C':c):`<circle cx="16" cy="16" r="13.500" fill="none" stroke="#A8A4C4" stroke-width="2.500" stroke-dasharray="5 4"/>`,`width="${s}" height="${s}"`)};
const cupTop=svg(220,150,E(100,132,88,13,'#D9D2FF')+S('M168 62h18a19 19 0 0 1 0 42h-28','#6A35D9',13)+P('M22 40h150v40a54 54 0 0 1-54 54H76a54 54 0 0 1-54-54z','#6A35D9')+E(97,40,75,15,'#fff')+E(97,42,66,11,'#6B3A20')+face(97,84,1.3,null,'#fff','#FF8FC0'));

/* 4 a plant: every Great brew adds a flower */
const bloom=(x,y,k,c,mood)=>`<g transform="translate(${x} ${y}) scale(${k})">${[0,60,120,180,240,300].map(a=>E(0,-20,12,16,c,`transform="rotate(${a})"`)).join('')+O(0,0,16,'#FFD23E')}${mood===undefined?'':face(0,-1,.56,mood,'#5A3500','#FF9A6B')}</g>`;
const leaf=(x,y,r,k=1)=>P('M0 0q8-24 34-18-6 26-34 18z','#46A84E',`transform="translate(${x} ${y}) rotate(${r}) scale(${k})"`);
const plant=(n,c,mood,pot='#E9724C')=>{const h=n?1:.45,at=[[80,30],[44,58],[118,54],[62,14],[104,16]].slice(0,n),y0=138;return svg(160,220,`<g class="sway">${S(`M80 ${y0}V${n?44:104}`,'#3A9144',6)}${at.slice(1).map(([x,y])=>S(`M80 ${Math.min(130,y+62)}Q80 ${y+26} ${x} ${y+8}`,'#3A9144',4)).join('')}${leaf(80,126,0)+leaf(80,122,-92)}${n?leaf(80,96,8,.8)+leaf(80,92,-98,.8):leaf(80,106,-46,.8)}${at.map(([x,y],i)=>bloom(x,y,i?.62:.95,c,i?undefined:'happy')).reverse().join('')}</g>`+P('M34 136h92l-11 66a10 10 0 0 1-10 8H55a10 10 0 0 1-10-8z',pot)+P('M28 130h104v18H28z',pot)+P('M34 148h92l-1 6H35z','#00000022')+face(80,176,.95,mood))};
const flower=(r,s)=>svg(32,32,r==='Great'?bloom(16,16,.42,'#FF6F9F'):r==='OK'?S('M16 31V17','#3A9144',2.600)+P('M16 26q2-7 9-6-2 7-9 6z','#46A84E')+P('M9 14q0-7 3-11l4 4 4-4q3 4 3 11-2 5-7 5t-7-5z','#FF6F9F'):r==='Bad'?S('M14 31q3-12 3-18t7-5','#8A7A5C',2.600)+P('M20 8q8-3 9 7-6 2-9-7zM15 23q-7-3-9 3 5 2 9-3z','#A8946B'):`<circle cx="16" cy="16" r="12.500" fill="none" stroke="#3E7FA6" stroke-width="2.400" stroke-dasharray="5 4"/>`,`width="${s}" height="${s}"`);
const grow=c=>svg(200,220,`<g class="can">${P('M112 8h44v34h-44z','#2D8CCB')+S('M156 14q18-2 18 12t-18 12','#2D8CCB',6)+S('M112 34 88 18','#2D8CCB',8)+P('M78 20l14-14 6 6-14 14z','#2D8CCB')}<g class="drops">${[0,1,2].map(i=>P('M0 0q-6 9 0 12 6-3 0-12z','#4FB3F0',`transform="translate(${78-i*6} ${32+i*16})"`)).join('')}</g></g><g class="stem">${S('M80 144V64','#3A9144',7)+leaf(80,130,0,1.1)+leaf(80,124,-92,1.1)+leaf(80,100,8,.8)+leaf(80,96,-98,.8)}<g class="bl" >${bloom(80,58,1.15,c,'joy')}</g></g>`+P('M30 140h100l-12 66a10 10 0 0 1-10 8H52a10 10 0 0 1-10-8z','#E9724C')+P('M24 134h112v18H24z','#E9724C')+P('M30 152h100l-1 6H31z','#00000022')+face(80,182,1.05,null));

/* 5 beans, one for every 25 g */
const bean=(x,y,k,a,c,mood,cls='')=>`<g transform="translate(${x} ${y})"><g class="${cls}" style="--d:${(x*7+y*3)%23/10}s"><g transform="rotate(${a}) scale(${k})">${E(0,0,30,23,c)+S('M-27-7q13 9 27 0t27 1','#00000038',4)}</g>${face(0,k*3,k*.74,mood,'#2A0F05','#FF8F6B')}</g></g>`;
const pile=(n,w,c,k=.5)=>{const bw=54*k,bh=36*k,per=Math.floor((w-6)/bw),rows=Math.ceil(n/per),h=rows*bh+14*k+4,m=['happy','joy','sleep','happy','wow'];let s='';for(let i=0;i<n;i++){const r=Math.floor(i/per),inRow=Math.min(per,n-r*per),x=(w-inRow*bw)/2+bw*(i%per+.5)+(inRow===per&&r%2?bw*.18:0),y=h-23*k-r*bh;s=bean(x,y,k,(i*37)%50-25,c[i%c.length],m[(i*3+r)%5],i%4?'':'hop')+s}return svg(w,h,s,`width="${w}" height="${h}"`)};
const beanR=(r,s)=>{const c={Great:'#E0562B',OK:'#A86A3C',Bad:'#8E8478'}[r];return svg(32,32,c?`<g transform="translate(16 16)">${E(0,0,15.5,12.5,c,'transform="rotate(-18)"')}${face(0,-.5,.56,{Great:'joy',OK:'meh',Bad:'sad'}[r],'#2A0F05',r==='Great'?'#FFC09A':c)}</g>`:`<ellipse cx="16" cy="16" rx="14" ry="11" transform="rotate(-18 16 16)" fill="none" stroke="#8A5A12" stroke-width="2.400" stroke-dasharray="5 4"/>`,`width="${s}" height="${s}"`)};
const pool=()=>{const i='b'+uid++,b='M14 40h152v84a52 52 0 0 1-52 52H66a52 52 0 0 1-52-52z';return svg(212,190,`<clipPath id="${i}"><path d="M14 0h152v124a52 52 0 0 1-52 52H66a52 52 0 0 1-52-52z"/></clipPath>`+S('M166 66h14a21 21 0 0 1 0 48h-18','#fff',13)+P(b,'#fff')+`<g clip-path="url(#${i})"><g class="lv">${[[46,34,-12,'#7A3E1D'],[92,30,14,'#A8562A'],[136,35,-6,'#5B2E9E']].map(([x,y,a,c],n)=>bean(x,y,.72,a,c,null,'bob b'+n)).join('')+P('M0 46q19-9 38 0t38 0 38 0 38 0 38 0v160H0z','#8A4B2A')}</g></g>`+S(b,'#fff',8))};

/* 6 pixels */
const COL={k:'#2A1F4F',w:'#FFFFFF',b:'#8A4B2A',r:'#FF4F79',p:'#FFB3C7',g:'#C9C2E8',s:'#7FB8FF',y:'#FFD23E',o:'#F08A3C',n:'#4DB36B'};
const px=(rows,s,x='')=>{const h=rows.length,w=Math.max(...rows.map(r=>r.length));let d={};rows.forEach((r,y)=>[...r].forEach((c,i)=>{if(COL[c])d[c]=(d[c]||'')+`M${i} ${y}h1v1h-1z`}));return `<svg viewBox="0 0 ${w} ${h}" width="${w*s}" height="${h*s}" shape-rendering="crispEdges" aria-hidden="true" ${x}>${Object.entries(d).map(([c,q])=>`<path d="${q}" fill="${COL[c]}"/>`).join('')}</svg>`};
const HEART=['.kk...kk.','krrk.krrk','krwrkrrrk','krrrrrrrk','.krrrrrk.','..krrrk..','...krk...','....k....'];
const heart=(r,s)=>px(HEART.map(l=>r==='Great'?l:[...l].map((c,i)=>c==='r'||c==='w'?(r==='OK'?(i<5?c:'w'):r==='Bad'?'w':'.'):!r&&c==='k'&&(i%2)?'.':c).join('')),s/9);
const PET=m=>{const e={happy:['wkwwwkw','wwwwwww','pwkwkwp','wwwkwww'],joy:['wkwwwkw','kwkwkwk','pwkkkwp','wwkrkww'],wow:['wkwwwkw','wkwwwkw','pwwkwwp','wwwkwww'],sad:['wwwwwww','wkwwwkw','wswkwww','wwkwkww'],meh:['wwwwwww','wkwwwkw','wwwwwww','wwkkkww'],sleep:['wwwwwww','kkwwwkk','pwwwwwp','wwwkwww']}[m];
 return ['.............','.kkkkkkkkk...','kbbbbbbbbbk..','kwwwwwwwwwkkk',`kw${e[0]}wk..k`,`kw${e[1]}wk..k`,`kw${e[2]}wk..k`,`kw${e[3]}wkkk.`,'kwwwwwwwwwk..','.kwwwwwwwk...','..kkkkkkk....','..kk...kk....']};
const pet=(m,s,x='')=>px(PET(m),s,x),PST=['..w.....w....','.w...w...w...','..w...w.w....','.....w.......'];
const pets=s=>['happy','joy','wow','meh','sad'].map(m=>`<span class="m m-${m}">${pet(m,s)}</span>`).join('');
const PF={blackcurrant:['....nn...','..nnn.kk.','.kkk.kssk','ksskkkkkk','kkkkksskk','.kk.kkkkk','....kkkk.','.....kk..'],strawberry:['..nnnnn..','.nrnnnrn.','rrrrrrrrr','rrkrrrkrr','rrrrkrrrr','.ryrrryr.','..rrrrr..','....r....'],bag:['.kkkkkkk.','.kgggggk.','.kkkkkkk.','.koooook.','.kokokok.','.koooook.','.kookook.','.kkkkkkk.'],hazelnut:['...nnn...','.nnnnnnn.','nnnnnnnnn','.ooooooo.','.okoooko.','.oookooo.','..ooooo..','....o....']};
