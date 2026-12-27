import re
r=lambda f:open(f).read()
fonts='&'.join('family='+f for f in['Fredoka:wght@500;600;700','Baloo+2:wght@500;600;700','Grandstander:wght@500;600;700','Quicksand:wght@500;600;700','Dosis:wght@500;600;700','Jersey+10'])
css=r('style.css')+'.fr .st:nth-child(1){left:6%;top:4%}.fr .st:nth-child(2){left:30%;top:-7%}.fr .st:nth-child(3){left:54%;top:5%}'
open('index.html','w').write('''<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><title>Cute looks</title>
<meta name="claude:search" content="Six cute, colourful looks for a coffee brewing app on a phone, to tap through: a glass mug with a face, a sleeping cat, fruit stickers, a flower garden, a heap of smiling beans and a pixel pet. Each shows the coffee list, the brew history, a running pour and rating a brew.">
<meta name="viewport" content="width=device-width,initial-scale=1">
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?'''+fonts+'''&display=swap">
<style>'''+css+'''</style></head><body>
<nav></nav><main id="ph"></main>
<script>{
'''+r('../icons.js')+r('art.js')+r('app.js')+'''}</script></body></html>
''')
