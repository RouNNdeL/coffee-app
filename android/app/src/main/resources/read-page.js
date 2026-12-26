(function () {
  // What the page shows, line by line, with its place on the screen. Menus, headers and footers are left out.
  const lines = [], v = window.visualViewport || { offsetLeft: 0, offsetTop: 0, scale: 1 }, k = v.scale * devicePixelRatio
  const skip = new Set(['SCRIPT', 'STYLE', 'NOSCRIPT', 'TEMPLATE', 'SVG', 'NAV', 'FOOTER', 'SELECT', 'TEXTAREA', 'IFRAME', 'DIALOG', 'VIDEO', 'OBJECT'])
  const put = (text, r) => { const all = text.split('\n').map(t => t.replace(/\s+/g, ' ').trim()).filter(Boolean), h = r.height / (all.length || 1)
    all.forEach((t, i) => { if (t.length < 1500 && (r.right > 0 && r.left < innerWidth || strip)) lines.push([t, (r.left - v.offsetLeft) * k, (r.top + i * h - v.offsetTop) * k, (r.right - v.offsetLeft) * k, (r.top + (i + 1) * h - v.offsetTop) * k]) }) }
  // Facts often stand in a strip to swipe through: what's outside the screen there counts too, a hidden menu doesn't.
  let strip = false
  const slides = (e, s) => { if (s.overflowX === 'visible' || e === document.body) return false; const r = e.getBoundingClientRect(); return r.right > 0 && r.left < innerWidth && r.height > 0 && r.height < innerHeight * 1.5 }
  // Other products and what people wrote about them
  const other = e => /(^|[\s_-])(related|up-?sells?|cross-?sells?|recommend\w*|similar|also-like|recently-viewed|reviews?|popup|modal)([\s_-]|$)/i.test(e.id + ' ' + e.getAttribute('class')) && !/description/i.test(e.getAttribute('class')) && !e.querySelector('h1')
  const inline = e => /^(inline|contents|none)/.test(getComputedStyle(e).display)
  const walk = e => {
    if (lines.length > 700 || skip.has(e.tagName.toUpperCase()) || e.tagName === 'HEADER' && !e.closest('main,article') || /^(dialog|navigation|banner|contentinfo)$/.test(e.getAttribute('role') || '')) return
    const s = getComputedStyle(e); if (s.display === 'none' || s.visibility === 'hidden' || !e.textContent.trim() || other(e)) return
    const before = strip; strip = strip || slides(e, s); inside(e); strip = before
  }
  const inside = e => {
    if (![...e.querySelectorAll('*')].some(c => !inline(c))) { const r = document.createRange(); r.selectNodeContents(e); return put(e.innerText || '', r.getBoundingClientRect()) }
    for (const n of e.childNodes) if (n.nodeType === 1) walk(n); else if (n.nodeType === 3 && n.data.trim()) { const r = document.createRange(); r.selectNode(n); put(n.data, r.getBoundingClientRect()) }
  }
  if (!document.body) return '{}'
  walk(document.body)
  const meta = p => (document.querySelector(`meta[property="${p}"],meta[name="${p}"]`) || {}).content || ''
  let product = {}; const find = x => { if (Array.isArray(x)) x.forEach(find); else if (x && typeof x === 'object') { if ([].concat(x['@type']).some(t => /^Product/.test(t)) && !product.name) product = x; Object.values(x).forEach(y => typeof y === 'object' && find(y)) } }
  document.querySelectorAll('script[type="application/ld+json"]').forEach(s => { try { find(JSON.parse(s.textContent)) } catch (e) {} })
  const plain = h => { const d = new DOMParser().parseFromString(String(h || ''), 'text/html'); return (d.body.textContent || '').trim() }, brand = product.brand && (product.brand.name || product.brand)
  return JSON.stringify({ title: plain(product.name || meta('og:title') || (document.querySelector('h1') || {}).innerText || document.title), name: plain(meta('og:site_name')), brand: typeof brand === 'string' ? plain(brand) : '', about: plain(product.description || meta('og:description')).slice(0, 3000), host: location.hostname, category: plain(product.category), lines })
})()
