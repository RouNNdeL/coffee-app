import re
s=open('../brew/index.html').read()
css=s[s.index('<style>')+7:s.index('</style>')]; ico=s[s.index('const ic='):s.index('const $=q')]
more='''
nav button{width:auto!important;padding:0 9px;color:var(--mut)}nav [aria-pressed=true]{color:#111}
.c.none{border:calc(var(--s)*.08) dashed #77757B}.c{--o:var(--brew);border-color:var(--o)}.c.Great{background:var(--o)}.c.OK{background:linear-gradient(transparent 50%,var(--o) 50%)}.c.Bad{border-color:#8F8D92}.c.her{--o:#45B5A6}.c.Bad.her{border-color:#45B5A6}.c.none{border-color:#77757B}
.row{height:auto;min-height:60px;overflow:visible}.row .c{--s:inherit}.row b{font-weight:500}.cc{display:flex;gap:4px;flex:none;align-items:center}.row span.tx{flex:1;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.row .quiet{color:var(--soft)}.row svg.ic{width:36px;height:36px}
.row>svg,.row .r{flex:none}.due{color:#E0B03A;font-weight:500}
.two1{position:relative;display:block;width:27px;height:27px}.two1 .c{display:block}.two1 .c+.c{position:absolute;right:-7px;bottom:-4px;box-shadow:0 0 0 3px #000;background-color:#000}.two1 .c.Great+.c.Great,.two1 .c+.c.Great{background:var(--brew)}
.two4{position:relative;display:block;width:27px;height:27px}.two4 .c{position:absolute;left:0;top:0;background-color:#000}.two4 .c.Great{background-color:var(--o)}.two4 .c.her:first-child:not(:last-child){left:11px;top:5px}.two4 .c:last-child:not(:first-child){box-shadow:0 0 0 3px #000}
.row.tall{min-height:80px}.l2{display:flex;align-items:center;gap:7px;font-size:15px;margin:3px 0 1px;color:var(--soft)}.row .l2 span:nth-child(2){flex:1;overflow:hidden;text-overflow:ellipsis}
.top{display:flex;gap:8px;align-items:center}.top>span:first-child{margin-right:auto}.chip{display:flex;gap:18px;align-items:center;height:44px;border-radius:14px;background:var(--tile);padding:0 14px}
.on{background:var(--ink);color:#111;border-radius:11px;padding:7px 12px;font-size:15px;font-weight:500;margin:-10px 7px 14px 0}.on span{margin-left:8px}
.grp{padding:8px 0 0;min-height:54px}.grp .g{width:27px;height:54px;display:grid;place-items:center;flex:none;position:relative}.grp .g svg{width:29px;height:29px;position:relative;background:#000}.grp span:nth-child(2){flex:1;line-height:1.18}.go{flex:none;color:var(--off);margin-left:auto}
.grp .g:after,.row:before,.row:not(.last):after{content:'';position:absolute;left:12.500px;width:2px;background:#38383B}.grp .g:after{top:50%;bottom:-8px;z-index:-1}.grp{position:relative;z-index:0}.row{position:relative;z-index:0;gap:14px}.row:before{top:0;bottom:50%;z-index:-1}.row:not(.last):after{top:50%;bottom:0;z-index:-1}
.row .cc{background:#000;padding:5px 0;border-radius:15px}.cc .c{background-color:#000}.cc .c.Great{background-color:var(--o)}.cc .c.none{background-color:#000}
.mon{display:flex;justify-content:space-between;padding-bottom:4px}.mon span+span{color:var(--ink);font-size:19px}.mon small{font:400 15px Geist;color:var(--mut);margin-left:4px}.to{display:flex;align-items:center;gap:12px}.c3{grid-template-columns:repeat(3,1fr)!important}.d{margin:0 0 14px;color:var(--mut)}
.also{display:flex;gap:12px;margin-top:18px;padding:0 6px;align-items:flex-start;line-height:1.3}.also b{font-weight:500}.also i{display:block;font-size:16px;margin-top:2px}.also .c{margin-top:0}
.ask{display:flex;align-items:center;gap:4px;margin-top:18px;background:var(--tile);border-radius:18px;padding:6px 8px 6px 15px}.ask span:first-child{flex:1;font-weight:500}.ask button{width:46px;height:50px;display:grid;place-items:center}
h3{font-size:15px;font-weight:400;color:var(--mut);margin:0 0 7px}.next{border-top:1px solid var(--line);margin-top:20px;padding-top:16px}
.halves{display:grid;grid-template-columns:1fr 1fr;gap:9px}.half{background:var(--tile);border-radius:18px;padding:13px 10px 14px;display:flex;flex-direction:column;align-items:center;text-align:center;gap:9px}.half b{font-size:22px;line-height:1.1}.half span:last-child:not(.c){color:var(--soft);font-size:16px;margin-top:-4px}
.words .her{background:#45B5A6}.note.her{color:#7fd3c7}
.opts{display:grid;grid-template-columns:1fr 1fr;gap:9px;margin-bottom:24px}.opts>*{min-height:58px;background:var(--tile);border-radius:16px;padding:9px 14px;font-weight:500;display:flex;align-items:center;gap:12px;font-size:16px}.opts [aria-pressed=true],.names [aria-pressed=true]{background:var(--ink);color:#111}h2{font-size:21px;margin-bottom:10px}
.foot{grid-template-columns:1fr!important;border:0}.foot button:disabled{background:var(--press);color:var(--off)}
nav button{white-space:nowrap}label input:focus-visible{outline:0}label:focus-within{border-color:var(--ink)}.grp svg.go{width:20px;height:20px}.two4+*,.cc:has(.her:not(:last-child))+.tx{margin-left:9px}.cc:has(.two1 .c+.c)+.tx{margin-left:3px}
.bar button:disabled{color:var(--off)}.bar .quiet{color:var(--mut);font-weight:400}.r3{display:flex;gap:8px}.bar .r3 button{min-width:0;height:44px}.bar:has(.r3){height:70px}.t2{font-size:26px;margin:4px 0 20px}.chip{padding:0 12px!important}
.alsos{display:grid;gap:9px;margin-top:18px}.alsos>div{display:flex;gap:12px;line-height:1.3;padding:0 7px}.alsos b{font-weight:500}.alsos .quiet{color:var(--soft)}.alsos i{display:block;font-size:16px}
nav button{width:34px!important;padding:0}nav button:disabled{opacity:.35}nav span{padding:0 3px 0 9px}.box i{font-size:16px;font-weight:400}.box .go{margin-left:0}
.in2{margin:0 0 24px}.in2 svg:first-child{flex:none}.pg:has(.foot){padding-bottom:100px}.in2 span+.go{margin-left:auto}.in2 .go{transform:none;border:0;width:20px;height:20px;margin-right:0}
.tabs{position:absolute;inset:auto 0 0;height:76px;background:#000;display:grid;grid-template-columns:repeat(4,1fr);font-size:14px;color:var(--mut)}.tabs span{display:grid;justify-items:center;align-content:center;gap:4px}.tabs .y{color:var(--ink)}
#pop.mid{top:50%;transform:translateY(-50%);animation:none}#pop .b{justify-content:center}
.names{display:grid;gap:9px;margin-bottom:26px}.names button{min-height:68px;border-radius:18px;background:var(--tile);padding:0 18px;font-size:20px;font-weight:600}
'''
open('index.html','w').write('''<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><title>Other people's brews</title>
<meta name="claude:search" content="A tappable phone mock-up of a coffee brewing diary shared by a household of two to five. Other people's brews have a page of their own, read only, and Join adds one to your own brews with your own rating.">
<meta name="viewport" content="width=device-width,initial-scale=1">
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Geist:wght@400;500;600&family=Geist+Mono:wght@400;500&display=swap">
<style>'''+css+more+'</style></head><body>\n<nav id="nav"></nav><main id="ph"></main>\n<script>{\n'+ico+open('app.js').read()+'}</script></body></html>\n')
