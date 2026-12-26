import re,json
s=open("/home/kris/dev/coffee-app/android/core/src/main/kotlin/coffee/core/Facts.kt").read()
def items(t):
    o=[]
    for x in re.split(r"[;\n]",t):
        x=x.strip()
        if x: n,_,a=x.partition(":"); o.append([n]+[y for y in a.split(",") if y])
    return o
m=re.search(r'COUNTRIES = list\((.*?)\)\n',s,re.S).group(1); C=items("".join(re.findall(r'"([^"]*)"',m)))
V=items(re.search(r'VARIETIES = list\("""(.*?)"""',s,re.S).group(1))
R={k:sorted([i[0] for i in items(v)]) for k,v in re.findall(r'"([^"]+)" to "([^"]+)"',re.search(r'REGIONS = mapOf\((.*?)\)\.mapValues',s,re.S).group(1))}
iso=dict(zip("Ethiopia Kenya Rwanda Burundi Uganda Tanzania Malawi Zambia Zimbabwe Congo Cameroon Madagascar Yemen Colombia Brazil Peru Ecuador Bolivia Venezuela Costa_Rica Panama Guatemala Honduras El_Salvador Nicaragua Mexico Jamaica Dominican_Republic Cuba Haiti Puerto_Rico Hawaii Indonesia Papua_New_Guinea India Vietnam China Thailand Myanmar Laos East_Timor Philippines Nepal Taiwan Australia".replace("_","~").split(),"ET KE RW BI UG TZ MW ZM ZW CD CM MG YE CO BR PE EC BO VE CR PA GT HN SV NI MX JM DO CU HT PR US ID PG IN VN CN TH MM LA TL PH NP TW AU".split()))
iso={k.replace("~"," "):v for k,v in iso.items()}; assert set(iso)=={c[0] for c in C},set(iso)^{c[0] for c in C}
flag={k:"".join(chr(0x1F1E6+ord(x)-65) for x in v) for k,v in iso.items()}
n=[c[0] for c in C]; G={"Africa and Yemen":n[:13],"South America":n[13:19],"Central America and Caribbean":n[19:32],"Asia and Pacific":n[32:]}
def w(t): return [x.strip() for x in t.split(",")]
F={"Ethiopia, Sudan, Yemen":w("Heirloom,74110,74112,74140,74148,74158,74165,Kurume,Dega,Wolisho,Setami,Serto,Mikicho,Bishari,Gibirinna,Yemenia,Jaadi,Dawairi,Tuffahi,Udaini,Rume Sudan,Wush Wush"),
"Kenya and East Africa":w("SL28,SL34,SL14,SL9,Ruiru 11,Batian,K7,KP423,N39,Kent,Bugishu,Nyasaland,Jackson,Mibirizi,BM139,BM71,RAB C15,Pop3303"),
"Gesha and Typica":w("Gesha,Green Tip Gesha,Typica,Typica Mejorado,Sidra,Java,Blue Mountain,Maragogype,Mokka,Pache"),
"Bourbon and Caturra":w("Bourbon,Red Bourbon,Yellow Bourbon,Orange Bourbon,Pink Bourbon,Striped Bourbon,Bourbon Aji,Laurina,Caturra,Red Caturra,Yellow Caturra,Purple Caturra,Caturron,Catuai,Red Catuai,Yellow Catuai,Catucai,Red Catucai,Yellow Catucai"),
"Colombia":w("Castillo,Colombia,Colombia F6,Tabi,Cenicafé 1,Chiroso,Papayo,Ombligon"),
"Brazil":w("Mundo Novo,Icatu,Yellow Icatu,Acaia,Topazio,Tupi,Arara,Obata,Paraiso,Catigua MG2,Aramosa"),
"Central America":w("Pacas,Pacamara,Maracaturra,Tekisic,Villa Sarchi,Venecia,Garnica,Oro Azteca,Anacafe 14,Lempira,IHCAFE 90,Parainema,Marsellesa,Costa Rica 95,T5175,T5296,T8667,Centroamericano,Milenio,Mundo Maya,Casiopea,Evaluna,Starmaya,Catimor,Sarchimor"),
"Asia and other species":w("S795,Sln 9,Ateng,Sigararutang,Tim Tim,Jember,Lini S,Eugenioides,Liberica,Excelsa,Robusta")}
a=[x for l in F.values() for x in l]; assert sorted(a)==sorted(v[0] for v in V),set(a)^{v[0] for v in V}
D=dict(flag=flag,groups=dict(Country={k:sorted(v) for k,v in G.items()},Variety=F),regions=R,also={c[0]:" ".join(c[1:]) for c in C+V if c[1:]})
open("index.html","w").write(open("page.html").read().replace("/*DATA*/null",json.dumps(D,ensure_ascii=False)))
print(len(C),len(V),sum(map(len,R.values())))
