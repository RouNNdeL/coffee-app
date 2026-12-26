import json,re,datetime as d,os
R="/home/kris/.cache/coffee-app-work/beanconqueror/"; M="/home/kris/dev/coffee-app/docs/mockups/home/"
o=json.load(open(R+"data/Beanconqueror.json")); day=lambda t:d.datetime.fromtimestamp(t).date(); iso=lambda s:d.date.fromisoformat(s[:10]) if s else None
slug=lambda n:re.sub(r"\W+","-",n.lower()).strip("-"); circle=lambda r:"g" if r>=3.5 else "k" if r>=2 else "x"
PR={x["config"]["uuid"]:x["name"] for x in o["PREPARATION"]}; MI={x["config"]["uuid"]:x["name"] for x in o["MILL"]}
def facts(x):
    i=(x["bean_information"] or [{}])[0]; ro=iso(x["roastingDate"]); el=i.get("elevation") or ""
    f=[("Process",i.get("processing")),("Country",i.get("country")),("Region",i.get("region")),("Farm or station",i.get("farm")),("Variety",i.get("variety")),("Altitude",el),("Harvest",i.get("harvest_time")),("Roaster",x["roaster"]),("Roasted for",{"FILTER":"Filter","ESPRESSO":"Espresso","OMNI":"Omni"}.get(x["bean_roasting_type"])),("Q score",x["cupping_points"]),("Roasted",f"{ro.day} {ro:%b}" if ro else None)]
    return [[a,str(b)] for a,b in f if b]
def at(T):
    out={}
    for x in o["BEANS"]:
        if day(x["config"]["unix_timestamp"])>T: continue
        br=sorted([(day(b["config"]["unix_timestamp"]),float(b["grind_weight"] or 0),float(b["rating"] or 0)) for b in o["BREWS"] if b["bean"]==x["config"]["uuid"]]); done=[b for b in br if b[0]<=T]
        c=out.setdefault(x["name"],dict(n=x["name"],t="",p="",open=[],fr=[],br=[],add=None,img=""))
        c["bw"]=c.get("bw",[])+[[b["config"]["unix_timestamp"],circle(float(b["rating"])) if float(b["rating"] or 0) else "",str(b["grind_size"] or ""),float(b["grind_weight"] or 0),PR.get(b["method_of_preparation"],""),MI.get(b["mill"],"")] for b in o["BREWS"] if b["bean"]==x["config"]["uuid"] and day(b["config"]["unix_timestamp"])<=T]; c["f"]=facts(x) or c.get("f",[]); c["br"]+=done; c["add"]=max(c["add"] or T.replace(year=2000),day(x["config"]["unix_timestamp"]))
        i=(x["bean_information"] or [{}])[0]; c["t"]=x["aromatics"].replace(" / ",", ") or c["t"]; p=i.get("processing") or c["p"]; c["p"]=p[:1].upper()+p[1:]
        if x["finished"] and br and br[-1][0]<=T: continue
        left=int(x["weight"]-sum(b[1] for b in done)+.5); fz,th,ro=iso(x["frozenDate"]),iso(x["unfrozenDate"]),iso(x["roastingDate"])
        if fz and not th and br: th=br[0][0]
        if fz and fz<=T and not(th and th<=T): c["fr"].append(left); c["fa"]=(fz-ro).days if ro else None; continue
        age=None if not ro else (T-ro).days-((th-fz).days if fz and th and th<=T else 0)
        if left>0: c["open"].append((done[-1][0].isoformat() if done else "",left,round(x["weight"]),age,bool(fz)))
    r=[]
    for c in out.values():
        if not c["open"] and not c["fr"]: continue
        c["open"].sort(reverse=True); b=sorted(c["br"],reverse=True); m=c["open"][0] if c["open"] else ("",0,0,c.get("fa"),True)
        r.append((max(c["add"],b[0][0] if b else c["add"]),dict(n=c["n"],t=c["t"],p=c["p"],a=m[3],w=int(m[4]),g=m[1],of=m[2],ot=[k[1] for k in c["open"][1:]],fr=c["fr"],r="".join(circle(k[2]) for k in b if k[2])[:5],m=len(b),f=c["f"],bw=[[day(k[0]).isoformat()]+k[1:] for k in sorted(c["bw"],reverse=True)],img=slug(c["n"]) if os.path.exists(M+"img/"+slug(c["n"])+".webp") else "")))
    r.sort(key=lambda k:k[0],reverse=True); return dict(d=T.isoformat(),l=[k[1] for k in r],arch=sum(1 for c in out.values() if not c["open"] and not c["fr"]))
D={"March":at(d.date(2026,3,20)),"May":at(d.date(2026,5,27)),"Today":at(d.date(2026,12,26))}
D["1 coffee"]=dict(d="2026-12-26",l=[dict(n="Colombia RED PLUM - Special Edition",t="Raspberries, cinnamon bun, chocolate fudge, red plums",p="Washed",a=18,g=200,of=200,ot=[],fr=[],r="",m=0,f=[['Process','Washed'],['Country','Colombia'],['Roasted','8 Dec']],bw=[],img="colombia-red-plum-01")],arch=0)
for k,v in D.items():
    print("\n",k,"archive",v["arch"])
    for c in v["l"]: print("  ",c["n"],"|",c["p"],"|",c["a"],"d |",c["g"],"/",c["of"],c["ot"],"| frozen",c["fr"],"|",c["r"],c["m"],"|",c["img"])
json.dump(D,open(M+"data.json","w"),ensure_ascii=False,separators=(",",":"))
