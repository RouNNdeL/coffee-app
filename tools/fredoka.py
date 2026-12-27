"""Makes the app's round fonts from Fredoka (OFL, see licenses/Fredoka-OFL.txt): three fixed weights, and the same with digits that are all equally wide.
nix shell --impure --expr 'with import (builtins.getFlake "nixpkgs") {}; python3.withPackages (p: [ p.fonttools ])' -c python3 tools/fredoka.py FREDOKA.ttf android/app/src/main/res/font
The file: https://github.com/google/fonts, commit 5174b3333331c966c38f4355d50b03ca1c1df2f9, ofl/fredoka, sha256-K6AuaLFShorvm6KOJLNkjH1Ff+byXHYfLCxT+2GnP8g="""
import sys
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools.subset import Subsetter, Options
from fontTools.pens.ttGlyphPen import TTGlyphPen
src, out = sys.argv[1:]
KEEP = [*range(0x20, 0x250), *range(0x2000, 0x2070), 0x20AC, 0x2122, 0x2190, 0x2192, 0x2212]
def polish(f):
    """The font has the accents, but not the letters with them."""
    cmap = f.getBestCmap(); glyf = f['glyf']; order = f.getGlyphOrder()[:]
    up = {c.glyphName: c.y for c in glyf['Eacute'].components} | {c.glyphName: c.y for c in glyf['Odieresis'].components}
    high = next(v for k, v in up.items() if 'acute' in k); dots = next(v for k, v in up.items() if '0308' in k)
    box = lambda g: (glyf[g].xMin, glyf[g].xMax)
    for letters, mark, end in (('cnszCNSZ', 0x301, 'ćńśźĆŃŚŹ'), ('zZ', 0x307, 'żŻ'), ('aeAE', 0x328, 'ąęĄĘ')):
        for base, new in zip(letters, end):
            b, m = cmap[ord(base)], cmap[mark]; (l, r), (ml, mr) = box(b), box(m)
            x = r - mr - (r - l) * .04 if mark == 0x328 else (l + r - ml - mr) / 2
            y = 0 if mark == 0x328 or base.islower() else high if mark == 0x301 else dots
            pen = TTGlyphPen(glyf); pen.addComponent(b, (1, 0, 0, 1, 0, 0)); pen.addComponent(m, (1, 0, 0, 1, round(x), y))
            n = 'uni%04X' % ord(new); order.append(n); f.setGlyphOrder(order); glyf.glyphs[n] = pen.glyph(); glyf.glyphs[n].recalcBounds(glyf); f['hmtx'][n] = (f['hmtx'][b][0], glyf.glyphs[n].xMin)
            for t in f['cmap'].tables:
                if t.isUnicode(): t.cmap[ord(new)] = n
    f['maxp'].numGlyphs = len(order)
for name, weight in dict(regular=500, medium=600, semibold=700).items():
    for kind in 'round', 'digits':
        f = instantiateVariableFont(TTFont(src), dict(wght=weight, wdth=100)); polish(f)
        o = Options(); o.layout_features = ['kern', 'mark', 'mkmk', 'ccmp', 'locl'] if kind == 'round' else ['mark', 'mkmk', 'ccmp', 'locl']; o.name_IDs = ['*']; o.hinting = False
        s = Subsetter(o); s.populate(unicodes=KEEP); s.subset(f)
        if kind == 'digits':
            cmap = f.getBestCmap(); glyf = f['glyf']; hmtx = f['hmtx']; wide = round(f['head'].unitsPerEm * .64)
            for c in '0123456789 ':
                g = cmap[ord(c)]; adv, lsb = hmtx[g]; by = (wide - adv) // 2; gl = glyf[g]
                if gl.numberOfContours > 0: gl.coordinates.translate((by, 0)); gl.recalcBounds(glyf)
                elif gl.isComposite(): [setattr(x, 'x', x.x + by) for x in gl.components[:]]; gl.recalcBounds(glyf)
                hmtx[g] = (wide, lsb + by)
        f.save(f'{out}/{kind}_{name}.ttf')
    print(name, 'ok')
