# page.html with the app's own letters in it
import base64,os
H=os.path.dirname(os.path.abspath(__file__)); F=H+'/../../../android/app/src/main/res/font/geist_%s.ttf'
css=''.join("@font-face{font-family:Geist;font-weight:%d;src:url(data:font/ttf;base64,%s)}"%(w,base64.b64encode(open(F%n,'rb').read()).decode()) for w,n in((400,'regular'),(500,'medium'),(600,'semibold')))
open(H+'/index.html','w').write(open(H+'/page.html').read().replace('/*FONTS*/',css))
