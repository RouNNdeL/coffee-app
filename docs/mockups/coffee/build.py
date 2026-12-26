import json,re
R="/home/kris/dev/coffee-app/docs/mockups/"; h=open(R+"home/page.html").read().split("\n")
def ln(start): return next(l for l in h if l.startswith(start))
d=json.load(open(R+"home/data.json")); T={c["n"]:c for c in d["Today"]["l"]}; M={c["n"]:c for c in d["May"]["l"]}; R3=next(c for c in d['March']['l'] if c['n']=='Kenia Rianjagi'); one=d["1 coffee"]["l"][0]
def c(x,**k): y={a:b for a,b in x.items() if a not in("img","m","r","w")}; y["t"]=(x["t"] or "").lower().capitalize(); y.update(k); return y
data=[["Several bags",c(R3,ot=[19],fr=[63,63,63],d="2026-03-20")],["Long taste",c(T["Colombia Pink Bourbon P02"])],["Many brews",c(T["Rwanda Mahembe"])],["No brews",c(one)],["No details",c(T["Pink Bourbon P02"])],["Only frozen",c(T["Rugamba Rwanda"],g=0,fr=[63,63,63],bw=[])],["Finished",c(M["Honduras Finca La Montanita"],g=0,fr=[],end="27 May")]]
for _,x in data: x["of"]=max(x["of"],x["g"]); x.setdefault("d",d["Today"]["d"])
s=open(R+"coffee/page.html").read()
s=s.replace("/*CSS*/","\n".join(ln(p) for p in (".o{",".bh{",".gw,"))).replace("/*JS*/","\n".join(ln(p) for p in ("const flake","const TC","const near"))).replace("/*ICONS*/",open(R+"icons.js").read()).replace("/*DATA*/",json.dumps(data,ensure_ascii=False).replace("<","\\u003c"))
open(R+"coffee/index.html","w").write(s)
