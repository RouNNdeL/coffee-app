r=lambda f:open(f).read()
open('index.html','w').write('''<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><title>The pink mug app</title>
<meta name="claude:search" content="A tappable phone mock-up of a whole coffee brewing app in a cute pink look: a glass mug with a face, smiling pictures of what each coffee tastes like, and helpers for weighing beans, water, heating, pouring, rating a brew, making tea, purchases and settings.">
<meta name="viewport" content="width=device-width,initial-scale=1">
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Fredoka:wght@500;600;700&display=swap">
<style>'''+r('../cute-mug/style.css')+r('extra.css')+'''</style></head><body>
<main id="ph" class="t1 v1"></main>
<script>{
'''+r('../icons.js')+r('../cute/art.js')+r('../cute-mug/cups.js')+r('more.js')+r('app.js')+'''}</script></body></html>
''')
