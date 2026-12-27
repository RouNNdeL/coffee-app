r=lambda f:open(f).read()
open('index.html','w').write('''<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><title>The pink mug app</title>
<meta name="claude:search" content="A tappable phone mock-up of a whole coffee brewing app in a cute pink look: a glass mug with a face, smiling pictures of what each coffee tastes like, and helpers for weighing beans, water, heating, pouring, rating a brew, making tea, adding and editing coffees, splitting bags, purchases, filters and settings, with a list of all screens.">
<meta name="viewport" content="width=device-width,initial-scale=1">
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Fredoka:wght@500;600;700&display=swap">
<style>'''+r('../cute-mug/style.css')+r('extra.css')+'''</style></head><body>
<button id="all">All screens</button><div id="lst" hidden></div>
<main id="ph" class="t1 v1"></main>
<script>{
'''+r('../icons.js')+r('../cute/art.js')+r('../cute-mug/cups.js')+r('more.js')+r('phrases.js')+r('app.js')+r('screens.js')+'''draw();}</script></body></html>
''')
