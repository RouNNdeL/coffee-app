"""Throwaway prototype: serves the brew screens to the phone and records what the scale sends.
The page is ../brew-screens.html with live.js added, so a design change is live after a reload."""
import asyncio, json, os, sys, time
from aiohttp import web, WSMsgType
D=os.path.dirname(os.path.abspath(__file__)); HOST,PORT,HOURS=sys.argv[1],int(sys.argv[2]),float(sys.argv[3])
TOK=open(D+'/token').read().strip(); LOG=open(os.environ.get('REC',D+'/recording.jsonl'),'a',buffering=1); H={'Cache-Control':'no-store'}
def log(m): LOG.write(json.dumps({'at':round(time.time(),3),**m})+'\n')
async def page(r):
    s=open(D+'/../brew-screens.html').read(); assert s.count('</main><script>{')==1
    return web.Response(text=s.replace('</main><script>{','</main><script src="live.js"></script><script>{'),content_type='text/html',headers=H)
async def js(r): return web.FileResponse(D+'/live.js',headers=H)
async def ws(r):
    s=web.WebSocketResponse(heartbeat=20); await s.prepare(r); log({'ev':'phone-open'})
    async for m in s:
        if m.type==WSMsgType.TEXT and len(m.data)<20000:
            try: j=json.loads(m.data)
            except ValueError: continue
            if isinstance(j,dict): log(j)
    log({'ev':'phone-close'}); return s
async def main():
    a=web.Application(); a.add_routes([web.get(f'/{TOK}/',page),web.get(f'/{TOK}/live.js',js),web.get(f'/{TOK}/ws',ws)])
    r=web.AppRunner(a,access_log=None); await r.setup(); await web.TCPSite(r,HOST,PORT).start(); print('ready',flush=True); await asyncio.sleep(HOURS*3600)
asyncio.run(main())
