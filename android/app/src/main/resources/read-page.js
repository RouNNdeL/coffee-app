(function () {
  // Everything the page says, line by line. What it means is for the model to find out.
  if (!document.body) return '{}'
  const lines = new Set(), tidy = t => String(t || '').replace(/\s+/g, ' ').trim(), add = t => { t = tidy(t); if (t) lines.add(t.slice(0, 1500)) }
  const shown = document.body.innerText || '', all = tidy(shown).toLowerCase(); shown.split('\n').forEach(add)
  // What's folded away, behind "Details" for example, comes after what's shown
  const hidden = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, n => /^(SCRIPT|STYLE|NOSCRIPT|TEMPLATE|TEXTAREA)$/i.test(n.parentNode.tagName) ? NodeFilter.FILTER_REJECT : NodeFilter.FILTER_ACCEPT)
  while (hidden.nextNode()) if (!all.includes(tidy(hidden.currentNode.data).toLowerCase())) add(hidden.currentNode.data)
  // What the page tells search engines
  const about = [...document.querySelectorAll('meta[property="og:title"],meta[property="og:site_name"],meta[property="og:description"],meta[name="description"]')].map(m => tidy(m.content))
  document.querySelectorAll('script[type="application/ld+json"]').forEach(s => { if (/"Product/.test(s.textContent)) about.push(tidy(s.textContent)) })
  return JSON.stringify({ url: location.origin + location.pathname + location.search, host: location.hostname, title: document.title, about: about.join('\n').slice(0, 6000), lines: [...lines] })
})()
