R="/home/kris/dev/coffee-app/docs/mockups/"
s=open(R+"brew/page.html").read(); style=s[s.index("<style>"):s.index("</style>")+8]
open(R+"taste/index.html","w").write(open(R+"taste/page.html").read().replace("/*STYLE*/",style).replace("/*ICONS*/",open(R+"icons.js").read()))
