r=lambda f:open(f).read()
s=r('../cute-mug/app.js')
def rep(a,b,n=1):
    global s
    assert s.count(a)>=1,a
    s=s.replace(a,b)
def line(start,new=''):
    global s
    l=s.split('\n'); i=[k for k,x in enumerate(l) if x.startswith(start)]; assert len(i)==1,(start,len(i)); l[i[0]]=new; s='\n'.join(l)
line('const mini='); line('const scene=')
i=s.index('const hero='); j=s.index('/* while pouring'); s=s[:i]+s[j:]
rep("${c.t.length?`<p>${cap(c.t.join(', '))}</p>`:''}","${words(c)}"); rep("<p>${cap(c.t.join(', '))}</p>","${words(c,1)}")
rep("'t1 v'+(t+1)","'t1 v1 k'+(look+1)")
rep('TH.map((_,i)=>`<button data-t="${i}" aria-pressed="${i===t}" aria-label="Look ${i+1}">${i+1}</button>`)','HOW.map((n,i)=>`<button data-t="${i}" aria-pressed="${i===look}">${i+1} ${n}</button>`)')
rep("t=+n.dataset.t;","look=+n.dataset.t;")
s=s.replace("const pages=",r('tastes.js')+"const pages=",1)
css=r('../cute-mug/style.css')+'''
.k1 .sit,.k2 .sit{height:112px;margin-top:-16px;padding-right:14px}.k1 .sit svg,.k2 .sit svg{height:138px;width:130px}.k1 .tile .low svg,.k2 .tile .low svg{height:92px;width:87px;margin:-22px -6px -14px 0}
.pics{display:grid;grid-template-columns:repeat(3,1fr);gap:4px;margin:10px 0 6px;font-size:15px;font-weight:600}.pics span{display:grid;justify-items:center;gap:4px;text-align:center}.pics.sm2{display:flex;gap:6px;margin:7px 0 2px}
.k1 .sit{margin-top:-6px}.k1 .tile .low svg{margin-top:-4px}
@media(max-width:400px){.k1 .sit svg{height:126px;width:119px;margin-top:10px}.k1 .tile .low svg,.k2 .tile .low svg{height:78px;width:74px;margin-top:4px}.k2 .tile .low svg{margin-top:-2px}}
'''
open('index.html','w').write('''<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><title>Pink mug with tastes</title>
<meta name="claude:search" content="A pink, cute look for a coffee brewing app on a phone: a glass mug with a face that is as full as the bag, with smiling pictures of what the coffee tastes like. Three places for the pictures to compare: on whipped cream, peeking out of the mug, or beside the words. Tap through the coffee list, brew history, a pour and rating.">
<meta name="viewport" content="width=device-width,initial-scale=1">
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Fredoka:wght@500;600;700&display=swap">
<style>'''+css+'''</style></head><body>
<nav></nav><main id="ph"></main>
<script>{
'''+r('../icons.js')+r('../cute/art.js')+r('../cute-mug/cups.js')+s+'''}</script></body></html>
''')
