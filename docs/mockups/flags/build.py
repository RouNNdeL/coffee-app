import os
d=os.path.dirname(os.path.abspath(__file__)); p=open(d+"/page.html").read(); assert p.count("/*ICONS*/")==1
open(d+"/index.html","w").write(p.replace("/*ICONS*/",open(d+"/../icons.js").read()))
