r=lambda f:open(f).read()
open('index.html','w').write('''<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><title>More mugs</title>
<meta name="claude:search" content="Six variants of one cute look for a coffee brewing app on a phone, all with a glass mug that has a face and legs and is as full as the coffee bag: the pink one, cards that are mugs, a family of cups, toppings, outfits, and a shelf at night. Tap through the coffee list, the brew history, a running pour and rating.">
<meta name="viewport" content="width=device-width,initial-scale=1">
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Fredoka:wght@500;600;700&display=swap">
<style>'''+r('style.css')+'''</style></head><body>
<nav></nav><main id="ph"></main>
<script>{
'''+r('../icons.js')+r('../cute/art.js')+r('cups.js')+r('app.js')+'''}</script></body></html>
''')
