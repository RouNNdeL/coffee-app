R="/home/kris/dev/coffee-app/docs/mockups/"
open(R+"brew/index.html","w").write(open(R+"brew/page.html").read().replace("/*ICONS*/",open(R+"icons.js").read()))
