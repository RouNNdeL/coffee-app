import os
p=os.path.dirname(os.path.abspath(__file__))+"/"
open(p+"index.html","w").write(open(p+"page.html").read().replace("/*DATA*/",open(p+"data.json").read().replace("<","\\u003c")).replace("/*ICONS*/",open(p+"../icons.js").read()))
