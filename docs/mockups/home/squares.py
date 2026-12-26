import subprocess,glob,os,json,collections
D="/home/kris/dev/coffee-app/docs/mockups/home/"; os.makedirs(D+"sq",exist_ok=True); used={c["img"] for v in json.load(open(D+"data.json")).values() for c in v["l"] if c["img"]}; col={}
for n in sorted(used):
    f=D+"img/"+n+".webp"; W,H=map(int,subprocess.run(["magick",f,"-format","%w %h","info:"],capture_output=True,text=True).stdout.split()); k=120/max(W,H); w,h=round(W*k),round(H*k)
    p=subprocess.run(["magick",f,"-resize",f"{w}x{h}!","-depth","8","rgba:-"],capture_output=True).stdout; px=lambda x,y:p[(y*w+x)*4:(y*w+x)*4+4]
    s=[[0]*w for _ in range(h)]; best=0
    for y in range(h):
        for x in range(w):
            if px(x,y)[3]>200: s[y][x]=1+min(s[y-1][x],s[y][x-1],s[y-1][x-1]) if x and y else 1; best=max(best,s[y][x])
    a=int(best*.84); g=lambda x,y:sum(px(x,y)[:3])/3
    # of all places it fits, the one with the most going on
    def busy(X,Y): return sum(abs(g(x,y)-g(x+1,y))+1.6*(max(px(x,y)[:3])-min(px(x,y)[:3])) for y in range(Y,Y+a,2) for x in range(X,X+a-1,2))
    X,Y=max(((x-a+1,y-a+1) for y in range(h) for x in range(w) if s[y][x]>=a and x-a+1>=0 and y-a+1>=0),key=lambda q:busy(*q))
    subprocess.run(["magick",f,"-crop",f"{int(a/k)}x{int(a/k)}+{int(X/k)}+{int(Y/k)}","+repage","-alpha","off","-resize","380x380","-strip","-quality","82",D+"sq/"+n+".webp"])
    c=collections.Counter(tuple(v//24 for v in px(x,y)[:3]) for y in range(Y,Y+a) for x in range(X,X+a)).most_common(1)[0][0]; col[n]="#%02x%02x%02x"%tuple(min(255,v*24+12) for v in c)
json.dump(col,open(D+"colours.json","w")); print(len(used),col)
