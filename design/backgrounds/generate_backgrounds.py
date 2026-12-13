#!/usr/bin/env python3
"""
Genereert de ingebouwde achtergronden van het wekkerscherm.

Elke scene wordt één keer beschreven en vervolgens geschreven als
  - design/backgrounds/<naam>.svg                (bron / referentie)
  - app/src/main/res/drawable/bg_<naam>.xml      (Android vector drawable)

Viewport 360 x 780 (staand). Kleurverlopen worden in de vector drawables als
<aapt:attr> gradient geschreven (vanaf API 24 ondersteund). Alles is
deterministisch (vaste random seeds), dus opnieuw genereren geeft dezelfde art.

Gebruik:  python3 design/backgrounds/generate_backgrounds.py
"""
import math
import os
import random

W, H = 360, 780
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
SVG_DIR = os.path.join(ROOT, "design", "backgrounds")
XML_DIR = os.path.join(ROOT, "app", "src", "main", "res", "drawable")


# ---------------------------------------------------------------- helpers

def n(v):
    s = f"{v:.1f}"
    if s.endswith(".0"):
        s = s[:-2]
    if s == "-0":
        s = "0"
    return s


def hex_rgb(c):
    c = c.lstrip("#")
    return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4))


def rgb_hex(rgb):
    return "#" + "".join(f"{max(0, min(255, int(round(v)))):02X}" for v in rgb)


def mix(a, b, t):
    ra, rb = hex_rgb(a), hex_rgb(b)
    return rgb_hex(tuple(ra[i] + (rb[i] - ra[i]) * t for i in range(3)))


def shade(c, f):
    """f > 0 lichter, f < 0 donkerder."""
    return mix(c, "#FFFFFF", f) if f >= 0 else mix(c, "#000000", -f)


class Lin:
    def __init__(self, x1, y1, x2, y2, stops):
        self.x1, self.y1, self.x2, self.y2 = x1, y1, x2, y2
        self.stops = [(s[0], s[1], s[2] if len(s) > 2 else 1.0) for s in stops]


class Rad:
    def __init__(self, cx, cy, r, stops):
        self.cx, self.cy, self.r = cx, cy, r
        self.stops = [(s[0], s[1], s[2] if len(s) > 2 else 1.0) for s in stops]


class Path:
    def __init__(self, d, fill=None, alpha=1.0, stroke=None, sw=1.0, salpha=1.0):
        self.d, self.fill, self.alpha = d, fill, alpha
        self.stroke, self.sw, self.salpha = stroke, sw, salpha


class Group:
    def __init__(self, px=0, py=0, rot=0, sx=1, sy=1, tx=0, ty=0):
        self.px, self.py, self.rot, self.sx, self.sy, self.tx, self.ty = px, py, rot, sx, sy, tx, ty
        self.items = []


class Scene:
    def __init__(self, name, comment):
        self.name, self.comment = name, comment
        self.root = Group()
        self.stack = [self.root]

    def add(self, d, fill=None, alpha=1.0, stroke=None, sw=1.0, salpha=1.0):
        self.stack[-1].items.append(Path(d, fill, alpha, stroke, sw, salpha))

    def group(self, **kw):
        g = Group(**kw)
        self.stack[-1].items.append(g)
        scene = self

        class Ctx:
            def __enter__(self_inner):
                scene.stack.append(g)
                return g

            def __exit__(self_inner, *a):
                scene.stack.pop()
        return Ctx()

    # ---------------- output: SVG
    def svg(self):
        defs, body = [], []
        counter = [0]

        def paint(p):
            if isinstance(p, (Lin, Rad)):
                counter[0] += 1
                gid = f"g{counter[0]}"
                stops = "".join(
                    f'<stop offset="{s[0]:.3g}" stop-color="{s[1]}"' + (f' stop-opacity="{s[2]:.3g}"' if s[2] < 1 else "") + "/>"
                    for s in p.stops)
                if isinstance(p, Lin):
                    defs.append(f'<linearGradient id="{gid}" gradientUnits="userSpaceOnUse" x1="{n(p.x1)}" y1="{n(p.y1)}" x2="{n(p.x2)}" y2="{n(p.y2)}">{stops}</linearGradient>')
                else:
                    defs.append(f'<radialGradient id="{gid}" gradientUnits="userSpaceOnUse" cx="{n(p.cx)}" cy="{n(p.cy)}" r="{n(p.r)}">{stops}</radialGradient>')
                return f"url(#{gid})"
            return p

        def emit(g, indent):
            for it in g.items:
                if isinstance(it, Group):
                    t = (f'translate({n(it.px + it.tx)},{n(it.py + it.ty)}) rotate({n(it.rot)}) '
                         f'scale({it.sx:.4g},{it.sy:.4g}) translate({n(-it.px)},{n(-it.py)})')
                    body.append(f'{indent}<g transform="{t}">')
                    emit(it, indent + "  ")
                    body.append(f"{indent}</g>")
                else:
                    attrs = [f'd="{it.d}"']
                    attrs.append(f'fill="{paint(it.fill)}"' if it.fill else 'fill="none"')
                    if it.fill and it.alpha < 1:
                        attrs.append(f'fill-opacity="{it.alpha:.3g}"')
                    if it.stroke:
                        attrs.append(f'stroke="{paint(it.stroke)}" stroke-width="{n(it.sw)}" stroke-linecap="round" stroke-linejoin="round"')
                        if it.salpha < 1:
                            attrs.append(f'stroke-opacity="{it.salpha:.3g}"')
                    body.append(f"{indent}<path {' '.join(attrs)}/>")

        emit(self.root, "  ")
        return (f'<?xml version="1.0" encoding="UTF-8"?>\n'
                f'<!-- TringTring achtergrond "{self.name}": {self.comment}. Gegenereerd door generate_backgrounds.py -->\n'
                f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}">\n'
                f'  <defs>\n    ' + "\n    ".join(defs) + "\n  </defs>\n" + "\n".join(body) + "\n</svg>\n")

    # ---------------- output: VectorDrawable
    def xml(self):
        out = []

        def color(c, a=1.0):
            r = hex_rgb(c)
            return f"#{int(round(a * 255)):02X}{r[0]:02X}{r[1]:02X}{r[2]:02X}"

        def grad_xml(p, attr, ind):
            items = "".join(f'\n{ind}            <item android:offset="{s[0]:.3g}" android:color="{color(s[1], s[2])}"/>' for s in p.stops)
            if isinstance(p, Lin):
                head = (f'<gradient android:type="linear" android:startX="{n(p.x1)}" android:startY="{n(p.y1)}" '
                        f'android:endX="{n(p.x2)}" android:endY="{n(p.y2)}">')
            else:
                head = (f'<gradient android:type="radial" android:centerX="{n(p.cx)}" android:centerY="{n(p.cy)}" '
                        f'android:gradientRadius="{n(p.r)}">')
            return (f'\n{ind}    <aapt:attr name="android:{attr}">\n{ind}        {head}{items}\n'
                    f'{ind}        </gradient>\n{ind}    </aapt:attr>')

        def emit(g, ind):
            for it in g.items:
                if isinstance(it, Group):
                    attrs = [f'android:pivotX="{n(it.px)}"', f'android:pivotY="{n(it.py)}"']
                    if it.rot:
                        attrs.append(f'android:rotation="{n(it.rot)}"')
                    if it.sx != 1:
                        attrs.append(f'android:scaleX="{it.sx:.4g}"')
                    if it.sy != 1:
                        attrs.append(f'android:scaleY="{it.sy:.4g}"')
                    if it.tx:
                        attrs.append(f'android:translateX="{n(it.tx)}"')
                    if it.ty:
                        attrs.append(f'android:translateY="{n(it.ty)}"')
                    out.append(f"{ind}<group {' '.join(attrs)}>")
                    emit(it, ind + "    ")
                    out.append(f"{ind}</group>")
                    continue
                attrs = [f'android:pathData="{it.d}"']
                children = ""
                if it.fill:
                    if isinstance(it.fill, (Lin, Rad)):
                        children += grad_xml(it.fill, "fillColor", ind)
                    else:
                        attrs.append(f'android:fillColor="{color(it.fill)}"')
                    if it.alpha < 1:
                        attrs.append(f'android:fillAlpha="{it.alpha:.3g}"')
                if it.stroke:
                    if isinstance(it.stroke, (Lin, Rad)):
                        children += grad_xml(it.stroke, "strokeColor", ind)
                    else:
                        attrs.append(f'android:strokeColor="{color(it.stroke)}"')
                    attrs.append(f'android:strokeWidth="{n(it.sw)}"')
                    attrs.append('android:strokeLineCap="round" android:strokeLineJoin="round"')
                    if it.salpha < 1:
                        attrs.append(f'android:strokeAlpha="{it.salpha:.3g}"')
                if children:
                    out.append(f"{ind}<path {' '.join(attrs)}>{children}\n{ind}</path>")
                else:
                    out.append(f"{ind}<path {' '.join(attrs)}/>")

        emit(self.root, "    ")
        return ('<?xml version="1.0" encoding="utf-8"?>\n'
                f'<!-- TringTring achtergrond "{self.name}": {self.comment}.\n'
                '     Gegenereerd door design/backgrounds/generate_backgrounds.py; bron: design/backgrounds/'
                f'{self.name}.svg -->\n'
                '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
                '    xmlns:aapt="http://schemas.android.com/aapt"\n'
                f'    android:width="{W}dp" android:height="{H}dp"\n'
                f'    android:viewportWidth="{W}" android:viewportHeight="{H}">\n'
                + "\n".join(out) + "\n</vector>\n")


# ---------------------------------------------------------------- shapes

def rect(x, y, w, h):
    return f"M{n(x)},{n(y)}h{n(w)}v{n(h)}h{n(-w)}z"


def circle(cx, cy, r):
    return f"M{n(cx - r)},{n(cy)}a{n(r)},{n(r)} 0 1,0 {n(2 * r)},0a{n(r)},{n(r)} 0 1,0 {n(-2 * r)},0z"


def ellipse(cx, cy, rx, ry):
    return f"M{n(cx - rx)},{n(cy)}a{n(rx)},{n(ry)} 0 1,0 {n(2 * rx)},0a{n(rx)},{n(ry)} 0 1,0 {n(-2 * rx)},0z"


def capsule(x, y, w, h):
    r = h / 2
    return f"M{n(x + r)},{n(y)}h{n(w - h)}a{n(r)},{n(r)} 0 0,1 0,{n(h)}h{n(h - w)}a{n(r)},{n(r)} 0 0,1 0,{n(-h)}z"


def poly(pts, close=True):
    s = "M" + " ".join(f"{n(x)},{n(y)}" for x, y in pts[:1]) + "L" + " ".join(f"{n(x)},{n(y)}" for x, y in pts[1:])
    return s + ("z" if close else "")


def catmull(pts, step=3.0):
    """Gladde curve door punten, als dichte polyline."""
    out = []
    p = [pts[0]] + list(pts) + [pts[-1]]
    for i in range(1, len(p) - 2):
        p0, p1, p2, p3 = p[i - 1], p[i], p[i + 1], p[i + 2]
        seg = max(2, int(math.hypot(p2[0] - p1[0], p2[1] - p1[1]) / step))
        for k in range(seg):
            t = k / seg
            t2, t3 = t * t, t * t * t
            x = 0.5 * ((2 * p1[0]) + (-p0[0] + p2[0]) * t + (2 * p0[0] - 5 * p1[0] + 4 * p2[0] - p3[0]) * t2 + (-p0[0] + 3 * p1[0] - 3 * p2[0] + p3[0]) * t3)
            y = 0.5 * ((2 * p1[1]) + (-p0[1] + p2[1]) * t + (2 * p0[1] - 5 * p1[1] + 4 * p2[1] - p3[1]) * t2 + (-p0[1] + 3 * p1[1] - 3 * p2[1] + p3[1]) * t3)
            out.append((x, y))
    out.append(pts[-1])
    return out


def area_below(curve, bottom=H + 2):
    return poly(list(curve) + [(curve[-1][0], bottom), (curve[0][0], bottom)])


def ridge(rng, ctrl, levels=6, disp=30.0, rough=0.55):
    """Midpoint displacement tussen controlepunten -> gekartelde bergkam."""
    pts = list(ctrl)
    d = disp
    for _ in range(levels):
        new = [pts[0]]
        for a, b in zip(pts, pts[1:]):
            mx, my = (a[0] + b[0]) / 2, (a[1] + b[1]) / 2 + rng.uniform(-d, d)
            new += [(mx, my), b]
        pts = new
        d *= rough
    return pts


def interp_y(pts, x):
    for a, b in zip(pts, pts[1:]):
        if a[0] <= x <= b[0]:
            t = 0 if b[0] == a[0] else (x - a[0]) / (b[0] - a[0])
            return a[1] + (b[1] - a[1]) * t
    return pts[-1][1]


def sine_curve(y0, amps, x0=-10, x1=W + 10, step=4):
    """Som van sinussen: amps = [(amplitude, golflengte, fase)]."""
    pts = []
    x = x0
    while x <= x1:
        y = y0 + sum(a * math.sin(2 * math.pi * x / wl + ph) for a, wl, ph in amps)
        pts.append((x, y))
        x += step
    return pts


def sparkle(x, y, s):
    return f"M{n(x)},{n(y - s)}Q{n(x)},{n(y)} {n(x + s)},{n(y)}Q{n(x)},{n(y)} {n(x)},{n(y + s)}Q{n(x)},{n(y)} {n(x - s)},{n(y)}Q{n(x)},{n(y)} {n(x)},{n(y - s)}z"


def bird(x, y, s):
    return f"M{n(x - s)},{n(y - s * 0.3)}q{n(s * 0.5)},{n(-s * 0.45)} {n(s)},{n(s * 0.3)}q{n(s * 0.5)},{n(-s * 0.75)} {n(s)},{n(-s * 0.3)}"


def stars(sc, rng, count, y0, y1, color="#FFFFFF", rmin=0.4, rmax=1.3, calm=None, buckets=(0.3, 0.5, 0.7, 0.95)):
    """Sterren gegroepeerd per helderheid in een paar paden. calm(x,y) -> kans om te behouden."""
    groups = {b: [] for b in buckets}
    for _ in range(count):
        x, y = rng.uniform(2, W - 2), y0 + (y1 - y0) * (rng.random() ** 1.35)
        if calm and rng.random() > calm(x, y):
            continue
        b = rng.choice(buckets)
        groups[b].append(circle(x, y, rng.uniform(rmin, rmax) * (0.7 + b * 0.5)))
    for b, cs in groups.items():
        if cs:
            sc.add("".join(cs), color, alpha=b)


def clock_calm(x, y):
    """Minder detail in het midden-boven, waar de grote klok staat."""
    if 30 < x < 330 and 70 < y < 320:
        return 0.3
    return 1.0


def pine(rng, x, base, h, w):
    """Silhouet van een den (naar beneden hangende takken)."""
    tiers = max(4, int(h / (w * 0.42)))
    top = base - h
    trunk_h = h * 0.08
    crown = h - trunk_h
    left, right = [(x, top)], []
    for i in range(1, tiers + 1):
        t = i / tiers
        y = top + crown * t
        hw = w / 2 * (0.18 + 0.82 * t) * rng.uniform(0.85, 1.12)
        left.append((x - hw, y + rng.uniform(-1, 2)))
        right.append((x + hw * rng.uniform(0.9, 1.1), y + rng.uniform(-1, 2)))
        if i < tiers:
            inner = hw * 0.45
            yi = y - crown / tiers * 0.25
            left.append((x - inner, yi))
            right.append((x + inner, yi))
    tw = max(0.8, w * 0.05)
    pts = left + [(x - tw, base - trunk_h), (x - tw, base), (x + tw, base), (x + tw, base - trunk_h)] + list(reversed(right))
    return poly(pts)


def treeline(rng, y, h, w, spacing, x0=-20, x1=W + 20, hvar=0.3):
    out = []
    x = x0 + rng.uniform(0, spacing)
    while x < x1:
        hh = h * rng.uniform(1 - hvar, 1 + hvar)
        out.append(pine(rng, x, y + rng.uniform(-3, 3), hh, w * rng.uniform(0.85, 1.15)))
        x += spacing * rng.uniform(0.55, 1.3)
    return "".join(out)


def sky(sc, stops, y2=H):
    sc.add(rect(0, 0, W, H), Lin(0, 0, 0, y2, stops))


def glow(sc, cx, cy, r, c, a, mid=0.35):
    sc.add(circle(cx, cy, r), Rad(cx, cy, r, [(0, c, a), (mid, c, a * 0.4), (1, c, 0)]))


def mist(sc, y, h, c, a):
    sc.add(rect(0, y - h / 2, W, h), Lin(0, y - h / 2, 0, y + h / 2, [(0, c, 0), (0.5, c, a), (1, c, 0)]))


def streak_cloud(sc, x, y, w, h, c, a):
    sc.add(capsule(x, y, w, h), Lin(x, 0, x + w, 0, [(0, c, 0), (0.25, c, a), (0.75, c, a), (1, c, 0)]))


# ---------------------------------------------------------------- scenes

def dageraad():
    sc = Scene("dageraad", "dageraad met opkomende zon en glooiende heuvels")
    rng = random.Random(11)
    sky(sc, [(0, "#1B1F5C"), (0.3, "#3E3584"), (0.55, "#9A5592"), (0.72, "#E7778A"), (0.86, "#FBA478"), (1, "#FFD592")], 640)
    stars(sc, rng, 70, 10, 260, rmin=0.3, rmax=1.0, calm=clock_calm, buckets=(0.15, 0.3, 0.5))
    glow(sc, 180, 585, 330, "#FFD9A0", 0.75, 0.3)
    glow(sc, 180, 585, 120, "#FFF1C8", 0.7, 0.4)
    sc.add(circle(180, 585, 56), Rad(180, 565, 72, [(0, "#FFFBEA"), (0.6, "#FFE7A8"), (1, "#FFC36E")]))
    # lichtstralen
    rays = []
    for i in range(9):
        a = math.radians(-170 + i * 20 + rng.uniform(-4, 4))
        a2 = a + math.radians(5)
        rays.append(poly([(180, 585), (180 + 520 * math.cos(a), 585 + 520 * math.sin(a)), (180 + 520 * math.cos(a2), 585 + 520 * math.sin(a2))]))
    sc.add("".join(rays), Rad(180, 585, 400, [(0, "#FFF0C8", 0.22), (0.6, "#FFF0C8", 0.06), (1, "#FFF0C8", 0)]))
    # wolkenslierten
    for x, y, w, h, a in [(-30, 392, 190, 7, 0.45), (40, 404, 120, 4, 0.35), (210, 428, 190, 8, 0.4), (250, 442, 110, 4, 0.3),
                          (-20, 470, 150, 6, 0.35), (150, 486, 140, 5, 0.3), (260, 372, 120, 4, 0.25)]:
        streak_cloud(sc, x, y, w, h, "#FFC2B0", a)
    for x, y, s in [(92, 452, 5), (106, 446, 4), (118, 458, 3.5), (250, 404, 4)]:
        sc.add(bird(x, y, s), stroke="#3B2552", sw=1.3, salpha=0.75)
    # heuvels van ver naar dichtbij
    layers = [(548, "#C77594", 0.95, 18), (585, "#995489", 1, 24), (628, "#6C3C7C", 1, 30), (680, "#432963", 1, 34), (738, "#24173F", 1, 30)]
    for i, (y0, c, a, amp) in enumerate(layers):
        curve = sine_curve(y0, [(amp, 420 + i * 60, rng.uniform(0, 6)), (amp * 0.35, 150 + i * 20, rng.uniform(0, 6))])
        top = min(p[1] for p in curve)
        sc.add(area_below(curve), Lin(0, top, 0, top + 120, [(0, shade(c, 0.18)), (1, shade(c, -0.12))]), alpha=a)
        if i < 3:
            mist(sc, y0 + 30, 50, "#FFC4A8", 0.28 - i * 0.06)
        if i == 3:
            pines = []
            for x in [24, 36, 48, 300, 314, 331]:
                pines.append(pine(rng, x, interp_y(curve, x) + 6, rng.uniform(26, 40), rng.uniform(11, 15)))
            sc.add("".join(pines), shade(c, -0.15))
        if i == 4:
            pines = []
            for x in [-4, 14, 30, 346, 362]:
                pines.append(pine(rng, x, interp_y(curve, x) + 10, rng.uniform(60, 90), rng.uniform(20, 28)))
            sc.add("".join(pines), "#1A1030")
    return sc


def bergen():
    sc = Scene("bergen", "besneeuwde bergketen in het ochtendlicht")
    rng = random.Random(23)
    sky(sc, [(0, "#11254B"), (0.4, "#33598F"), (0.68, "#7FA2C8"), (0.86, "#D9C6B8"), (1, "#F6CF9C")], 560)
    glow(sc, 276, 452, 190, "#FFE2B0", 0.6)
    sc.add(circle(276, 452, 20), "#FFF4DA", alpha=0.95)
    for x, y, w, h, a in [(-20, 338, 160, 6, 0.22), (200, 356, 200, 7, 0.25), (60, 372, 140, 4, 0.18)]:
        streak_cloud(sc, x, y, w, h, "#E8EEF8", a)
    # verre keten
    far = ridge(rng, [(-10, 488), (60, 452), (120, 478), (190, 440), (250, 470), (320, 446), (370, 470)], 6, 16)
    sc.add(area_below(far), Lin(0, 440, 0, 560, [(0, "#A9BCD6"), (1, "#8DA3C2")]), alpha=0.9)
    # hoofdketen met sneeuw
    ctrl = [(-10, 520), (34, 430), (82, 470), (132, 372), (196, 468), (246, 398), (292, 452), (338, 384), (370, 430)]
    main = ridge(rng, ctrl, 7, 18, 0.5)
    base = 700
    sc.add(area_below(main), Lin(0, 370, 0, 640, [(0, "#6E8DB8"), (0.5, "#45618F"), (1, "#2A3E68")]))
    # schaduwkanten (rechts van elke top)
    shadows = []
    for i in range(1, len(ctrl) - 1):
        px, py = ctrl[i]
        if py < ctrl[i - 1][1] and py < ctrl[i + 1][1]:
            vx = ctrl[i + 1][0]
            seg = [p for p in main if px <= p[0] <= vx]
            if not seg:
                continue
            seg = [(px, interp_y(main, px))] + seg
            foot = px + (vx - px) * 0.28
            edge = []
            steps = 8
            for k in range(1, steps):
                t = k / steps
                edge.append((foot + (px - foot) * t + rng.uniform(-4, 4), base + (seg[0][1] - base) * t))
            shadows.append(poly(seg + [(vx, base), (foot, base)] + edge))
    sc.add("".join(shadows), "#1B2B52", alpha=0.42)
    # sneeuwkappen
    T = 448
    caps = []
    run = []
    for p in main + [(999, 9999)]:
        if p[1] < T:
            run.append(p)
        elif run:
            x0, x1 = run[0][0], run[-1][0]
            lower = []
            m = max(3, int((x1 - x0) / 7))
            for k in range(m, -1, -1):
                x = x0 + (x1 - x0) * k / m
                ry = interp_y(main, x)
                lower.append((x, max(ry + 1, min(T + rng.uniform(-2, 14), ry + 34))))
            caps.append(poly(run + lower))
            run = []
    sc.add("".join(caps), Lin(0, 370, 0, 470, [(0, "#FFFFFF"), (1, "#C9D8EE")]), alpha=0.95)
    sc.add("".join(shadows), "#7D93BF", alpha=0.25)
    mist(sc, 560, 90, "#DCE6F2", 0.45)
    mid = ridge(rng, [(-10, 600), (60, 560), (140, 590), (220, 548), (300, 584), (370, 556)], 6, 12)
    sc.add(area_below(mid), Lin(0, 548, 0, 700, [(0, "#2F4A73"), (1, "#1B2C4E")]))
    mist(sc, 618, 60, "#C8D6E8", 0.3)
    front = sine_curve(660, [(16, 380, 1.2), (6, 120, 0.3)])
    sc.add(area_below(front), Lin(0, 640, 0, 780, [(0, "#16263F"), (1, "#0A1222")]))
    sc.add(treeline(rng, 668, 46, 18, 13, hvar=0.35), "#0E1A2E")
    sc.add(treeline(rng, 735, 80, 28, 22, hvar=0.3), "#070D19")
    for x, y, s in [(70, 330, 4), (84, 324, 3), (96, 334, 3.4)]:
        sc.add(bird(x, y, s), stroke="#1D2C4C", sw=1.2, salpha=0.7)
    return sc


def nachthemel():
    sc = Scene("nachthemel", "sterrenhemel met melkweg, opkomende maan en een huisje")
    rng = random.Random(5)
    sky(sc, [(0, "#03050F"), (0.45, "#0B1230"), (0.78, "#1E2152"), (1, "#3A3170")], 620)
    with sc.group(px=180, py=300, rot=-32, sy=0.2):
        sc.add(circle(180, 300, 330), Rad(180, 300, 330, [(0, "#B7B2FF", 0.28), (0.45, "#8B7FD8", 0.12), (1, "#5A4FB0", 0)]))
    with sc.group(px=180, py=300, rot=-32, sy=0.07):
        sc.add(circle(180, 300, 300), Rad(180, 300, 300, [(0, "#F3E9FF", 0.22), (1, "#F3E9FF", 0)]))
    # sterren langs de melkweg
    band = {0.25: [], 0.45: [], 0.7: []}
    a = math.radians(-32)
    for _ in range(260):
        u = rng.uniform(-330, 330)
        v = rng.gauss(0, 22)
        x = 180 + u * math.cos(a) - v * math.sin(a)
        y = 300 + u * math.sin(a) + v * math.cos(a)
        if 0 < x < W and 0 < y < 560 and rng.random() < clock_calm(x, y) + 0.2:
            band[rng.choice(list(band))].append(circle(x, y, rng.uniform(0.3, 0.8)))
    for al, cs in band.items():
        sc.add("".join(cs), "#E8E4FF", alpha=al)
    stars(sc, rng, 230, 4, 560, rmin=0.35, rmax=1.25, calm=clock_calm)
    sp = []
    for x, y, s in [(36, 52, 6), (318, 36, 5), (60, 372, 5.5), (330, 268, 7), (210, 412, 4), (140, 488, 3.5), (22, 236, 4.5)]:
        sp.append(sparkle(x, y, s))
    sc.add("".join(sp), "#FFFFFF", alpha=0.9)
    sc.add("".join(circle(x, y, s * 0.9) for x, y, s in [(36, 52, 6), (318, 36, 5), (60, 372, 5.5), (330, 268, 7)]), "#C9C2FF", alpha=0.25)
    # vallende ster
    sc.add(poly([(28, 404), (112, 446), (113, 448.5), (27, 405.5)]), Lin(28, 404, 113, 448, [(0, "#FFFFFF", 0), (1, "#FFFFFF", 0.9)]))
    sc.add(circle(113, 447.3, 1.6), "#FFFFFF")
    # maan
    glow(sc, 262, 470, 160, "#BFC4FF", 0.35, 0.3)
    sc.add(circle(262, 470, 36), Rad(252, 460, 46, [(0, "#FFFDF2"), (0.7, "#F1EBD3"), (1, "#D9D0B4")]))
    craters = [(250, 458, 7), (272, 486, 5), (276, 458, 4), (246, 484, 3.5), (262, 470, 2.5), (283, 474, 3)]
    sc.add("".join(circle(x, y, r) for x, y, r in craters), "#C8BE9E", alpha=0.45)
    # heuvels
    h1 = sine_curve(560, [(20, 400, 2.0), (8, 130, 0.5)])
    sc.add(area_below(h1), Lin(0, 530, 0, 680, [(0, "#24245A"), (1, "#15163D")]))
    mist(sc, 585, 40, "#6F68B8", 0.18)
    h2 = sine_curve(625, [(26, 460, 4.2), (7, 150, 1.0)])
    sc.add(area_below(h2), Lin(0, 595, 0, 760, [(0, "#16173F"), (1, "#0C0D28")]))
    # huisje met warm licht
    hx = 92
    hy = interp_y(h2, hx) + 3
    glow(sc, hx + 2, hy - 12, 46, "#FFC877", 0.35, 0.25)
    sc.add(poly([(hx - 16, hy), (hx - 16, hy - 16), (hx, hy - 29), (hx + 16, hy - 16), (hx + 16, hy)])
           + rect(hx + 7, hy - 30, 5, 10), "#0A0B22")
    sc.add(rect(hx - 9, hy - 13, 6, 6) + rect(hx + 3, hy - 13, 6, 6), "#FFD27A")
    sc.add(treeline(rng, interp_y(h2, 300) + 4, 40, 16, 16, x0=250, x1=380), "#0A0B22")
    h3 = sine_curve(712, [(22, 520, 0.7), (6, 110, 2.0)])
    sc.add(area_below(h3), Lin(0, 690, 0, 780, [(0, "#0B0B24"), (1, "#050514")]))
    sc.add(pine(rng, 30, interp_y(h3, 30) + 6, 120, 40) + pine(rng, 4, interp_y(h3, 4) + 6, 90, 32), "#040411")
    return sc


def zee():
    sc = Scene("zee", "zonsondergang boven zee met glinsterende reflectie")
    rng = random.Random(8)
    hz = 528
    sky(sc, [(0, "#121C46"), (0.38, "#34468A"), (0.66, "#B06A92"), (0.86, "#F39A74"), (1, "#FFD690")], hz)
    stars(sc, rng, 40, 6, 220, rmin=0.3, rmax=0.9, calm=clock_calm, buckets=(0.15, 0.3, 0.45))
    glow(sc, 180, hz, 300, "#FFCF94", 0.7, 0.28)
    sc.add(circle(180, hz - 8, 46), Rad(180, hz - 22, 60, [(0, "#FFFBE8"), (0.6, "#FFE3A0"), (1, "#FFB36A")]))
    for x, y, w, h, a in [(-30, 360, 210, 7, 0.32), (200, 382, 190, 6, 0.3), (40, 412, 160, 9, 0.4), (220, 440, 150, 5, 0.35),
                          (-20, 462, 140, 4, 0.3), (120, 474, 120, 6, 0.42), (250, 488, 130, 4, 0.35)]:
        streak_cloud(sc, x, y, w, h, "#FFB49C", a)
    for x, y, w, h, a in [(10, 312, 140, 5, 0.25), (230, 330, 140, 6, 0.25)]:
        streak_cloud(sc, x, y, w, h, "#6C6FB8", a)
    # zee
    sc.add(rect(0, hz, W, H - hz), Lin(0, hz, 0, H, [(0, "#D68C8A"), (0.08, "#7C5E92"), (0.35, "#34407F"), (1, "#0B1233")]))
    mist(sc, hz + 2, 14, "#FFD8A8", 0.55)
    # golflijnen over het water
    lines = {0.08: [], 0.13: [], 0.2: []}
    y = hz + 6
    while y < H:
        k = (y - hz) / (H - hz)
        x = rng.uniform(-40, 10)
        while x < W:
            w = rng.uniform(10, 40) * (0.5 + k * 2)
            lines[rng.choice(list(lines))].append(capsule(x, y, w, 0.8 + k * 2.4))
            x += w + rng.uniform(10, 50) * (0.5 + k * 1.5)
        y += 3 + k * 16
    for al, cs in lines.items():
        sc.add("".join(cs), "#C9D2FF", alpha=al)
    # zonreflectie
    refl = {0.95: [], 0.6: [], 0.35: []}
    y = hz + 3
    while y < H - 10:
        k = (y - hz) / (H - hz)
        half = 34 + k * 120
        for _ in range(int(3 + k * 6)):
            w = rng.uniform(6, 30) * (0.6 + k * 1.4)
            cx = 180 + rng.gauss(0, half * 0.45)
            bucket = 0.95 if abs(cx - 180) < half * 0.3 and rng.random() < 0.7 - k * 0.5 else (0.6 if rng.random() < 0.55 else 0.35)
            refl[bucket].append(capsule(cx - w / 2, y, w, 1 + k * 3))
        y += 3.2 + k * 11
    for al, cs in refl.items():
        sc.add("".join(cs), Lin(0, hz, 0, H, [(0, "#FFF1C4"), (1, "#FFB98A")]), alpha=al * 0.85)
    # zeilbootje en meeuwen
    bx, by = 70, hz - 1
    sc.add(poly([(bx - 13, by - 4), (bx + 13, by - 4), (bx + 9, by + 1), (bx - 9, by + 1)])
           + poly([(bx - 1, by - 6), (bx - 1, by - 32), (bx - 13, by - 6)])
           + poly([(bx + 1, by - 6), (bx + 1, by - 27), (bx + 11, by - 6)]), "#3A2D5E")
    for x, y, s in [(232, 402, 5), (250, 392, 4), (266, 408, 3.5), (120, 360, 3)]:
        sc.add(bird(x, y, s), stroke="#2B2450", sw=1.3, salpha=0.8)
    # voorgrond-golven
    for i, (y0, c) in enumerate([(718, "#18224F"), (752, "#0E1638")]):
        curve = sine_curve(y0, [(6 + i * 2, 140 + i * 30, i * 1.7), (3, 60, 0.4 + i)])
        sc.add(area_below(curve), Lin(0, y0 - 8, 0, H, [(0, c), (1, "#060A20")]), alpha=0.85)
        sc.add(poly(curve, close=False), stroke="#9EA9E8", sw=1.2, salpha=0.25)
    return sc


def bos():
    sc = Scene("bos", "dennenbos in de ochtendnevel met zonnestralen")
    rng = random.Random(31)
    sky(sc, [(0, "#1A3238"), (0.4, "#3F6464"), (0.75, "#8EA99E"), (1, "#C7D6C8")], 560)
    glow(sc, 248, 330, 220, "#F7F0CF", 0.5, 0.3)
    sc.add(circle(248, 330, 24), "#FBF6DE", alpha=0.75)
    rays = []
    for i in range(6):
        a = math.radians(72 + i * 13 + rng.uniform(-3, 3))
        a2 = a + math.radians(rng.uniform(4, 7))
        rays.append(poly([(248, 330), (248 + 800 * math.cos(a), 330 + 800 * math.sin(a)), (248 + 800 * math.cos(a2), 330 + 800 * math.sin(a2))]))
    sc.add("".join(rays), Rad(248, 330, 480, [(0, "#FFFBE6", 0), (0.12, "#FFFBE6", 0.2), (0.5, "#FFFBE6", 0.1), (1, "#FFFBE6", 0)]))
    for x, y, s in [(60, 300, 4), (74, 292, 3.4), (86, 304, 3.8), (100, 296, 3)]:
        sc.add(bird(x, y, s), stroke="#1E3436", sw=1.2, salpha=0.65)
    rows = [(468, 46, 18, 11, "#8BA59C"), (520, 66, 24, 15, "#6A8882"), (580, 96, 32, 20, "#4B6965"), (650, 140, 44, 28, "#2E4A49"),
            (740, 210, 64, 40, "#18302F")]
    for i, (y, h, w, sp, c) in enumerate(rows):
        sc.add(treeline(rng, y, h, w, sp), c)
        sc.add(rect(0, y - h * 0.1, W, H - y + h * 0.1), c)
        mist(sc, y - h * 0.25, h * 0.9, "#D2DDD2", 0.5 - i * 0.07)
    # grote randbomen als lijst
    edge = pine(rng, -8, 800, 520, 120) + pine(rng, 30, 800, 400, 96) + pine(rng, 372, 800, 560, 130) + pine(rng, 336, 800, 380, 90)
    sc.add(edge, "#0A1A1A")
    mist(sc, 770, 80, "#9FB5AC", 0.25)
    return sc


def aurora():
    sc = Scene("aurora", "noorderlicht boven een stil meer")
    rng = random.Random(17)
    hz = 522
    sky(sc, [(0, "#020711"), (0.5, "#061A2A"), (1, "#0D3240")], hz)
    stars(sc, rng, 200, 4, 500, rmin=0.3, rmax=1.1, calm=clock_calm)
    sc.add("".join(sparkle(x, y, s) for x, y, s in [(40, 60, 5), (300, 44, 4), (334, 210, 5), (18, 330, 4)]), "#FFFFFF", alpha=0.85)

    def aurora_layer(alpha_scale):
        specs = [
            ("#3DF5A6", 455, 70, 150, 0.0, 1.0),
            ("#25D6D6", 470, 55, 110, 1.3, 0.75),
            ("#B07CFF", 395, 60, 80, 2.4, 0.45),
        ]
        for c, base, swing, height, ph, a in specs:
            def yb(x):
                return base - swing * (1 - math.cos(2 * math.pi * (x - 180) / 360)) * 0.5 * 2 + 10 * math.sin(x / 31 + ph) + 6 * math.sin(x / 13 + ph * 2)
            top, bottom = [], []
            x = -10
            while x <= W + 10:
                b = yb(x)
                hh = height * (0.75 + 0.25 * math.sin(x / 45 + ph))
                top.append((x, b - hh))
                bottom.append((x, b))
                x += 5
            ymin = min(p[1] for p in top)
            ymax = max(p[1] for p in bottom)
            sc.add(poly(top + list(reversed(bottom))),
                   Lin(0, ymin, 0, ymax, [(0, c, 0), (0.55, c, 0.22 * a * alpha_scale), (0.88, c, 0.55 * a * alpha_scale), (1, c, 0)]))
            # verticale stralen (gordijn)
            rays = []
            x = rng.uniform(-8, 0)
            while x < W + 8:
                b = yb(x)
                hh = height * rng.uniform(0.5, 1.25)
                w = rng.uniform(1.5, 4.5)
                rays.append(rect(x, b - hh, w, hh))
                x += rng.uniform(3, 11)
            sc.add("".join(rays), Lin(0, ymin - 20, 0, ymax, [(0, c, 0), (0.7, c, 0.18 * a * alpha_scale), (0.95, shade(c, 0.4), 0.38 * a * alpha_scale), (1, c, 0)]))
            mist(sc, sum(p[1] for p in bottom) / len(bottom), 50, c, 0.12 * a * alpha_scale)

    aurora_layer(1.0)
    # verre bergen
    far = ridge(rng, [(-10, hz - 4), (40, hz - 30), (90, hz - 14), (150, hz - 40), (210, hz - 12), (270, hz - 34), (330, hz - 18), (370, hz - 26)], 6, 8)
    sc.add(area_below(far, hz + 1), "#041019")
    # meer met reflectie
    sc.add(rect(0, hz, W, H - hz), Lin(0, hz, 0, H, [(0, "#0A2A36"), (1, "#02070D")]))
    with sc.group(px=0, py=hz, sy=-1):
        aurora_layer(0.5)
    sc.add(rect(0, hz, W, H - hz), Lin(0, hz, 0, H, [(0, "#02101A", 0.1), (0.5, "#02101A", 0.55), (1, "#02070D", 0.95)]))
    with sc.group(px=0, py=hz, sy=-1):
        sc.add(area_below(far, hz + 1), "#041019", alpha=0.7)
    shimmer = []
    y = hz + 4
    while y < 720:
        k = (y - hz) / (H - hz)
        x = rng.uniform(-30, 0)
        while x < W:
            w = rng.uniform(14, 60) * (0.6 + k)
            shimmer.append(capsule(x, y, w, 0.8 + k * 1.5))
            x += w + rng.uniform(20, 70)
        y += 4 + k * 14
    sc.add("".join(shimmer), "#8FFFD6", alpha=0.12)
    # oever op de voorgrond
    shore = sine_curve(728, [(10, 300, 0.4), (4, 70, 1.1)])
    sc.add(area_below(shore), "#01050A")
    sc.add(treeline(rng, 736, 70, 22, 15, x0=-20, x1=110) + treeline(rng, 736, 90, 26, 16, x0=260, x1=380), "#01050A")
    sc.add(ellipse(170, 742, 40, 9) + ellipse(204, 746, 22, 6), "#03080E")
    return sc


def duinen():
    sc = Scene("duinen", "woestijnduinen in de schemering met een karavaan")
    rng = random.Random(42)
    sky(sc, [(0, "#271B52"), (0.38, "#6A3878"), (0.66, "#D46B7C"), (0.85, "#F8A36F"), (1, "#FFD99E")], 520)
    stars(sc, rng, 60, 6, 240, rmin=0.3, rmax=1.0, calm=clock_calm, buckets=(0.2, 0.35, 0.5))
    glow(sc, 110, 488, 260, "#FFD39A", 0.65, 0.3)
    sc.add(circle(110, 488, 50), Rad(110, 474, 64, [(0, "#FFFBEA"), (0.6, "#FFE29E"), (1, "#FFB86E")]))
    for x, y, w, h, a in [(160, 402, 200, 6, 0.35), (-30, 424, 150, 5, 0.3), (220, 446, 130, 4, 0.3)]:
        streak_cloud(sc, x, y, w, h, "#FFC1A6", a)

    def dune(points, c, shadow_c, ybot=H + 2):
        top = catmull(points, 3)
        ymin = min(p[1] for p in top)
        sc.add(area_below(top, ybot), Lin(0, ymin, 0, ymin + 160, [(0, shade(c, 0.15)), (1, shade(c, -0.1))]))
        # schaduwkant: rechts van elke kam
        for i in range(1, len(points) - 1):
            px, py = points[i]
            if py < points[i - 1][1] and py < points[i + 1][1]:
                vx = points[i + 1][0]
                seg = [p for p in top if px <= p[0] <= vx]
                bottom_y = py + 140
                ctrl_pts = catmull([(vx, interp_y(top, vx)), (vx - 20, (py + bottom_y) / 2 + 30), (px + 30, bottom_y)], 4)
                edge = catmull([(px + 30, bottom_y), (px + 12, py + 60), (px, py)], 4)
                sc.add(poly(seg + ctrl_pts + edge), Lin(0, py, 0, bottom_y, [(0, shadow_c, 0.7), (1, shadow_c, 0.2)]))
        return top

    dune([(-10, 512), (50, 492), (120, 506), (210, 470), (290, 492), (370, 480)], "#DC8E68", "#B2615A")
    mist(sc, 510, 30, "#FFC9A0", 0.25)
    d2 = dune([(-10, 566), (78, 528), (170, 560), (262, 516), (370, 552)], "#C66C55", "#8E4048")
    # karavaan op de tweede duin
    camels = []
    for i, x in enumerate([226, 240, 254]):
        y = interp_y(d2, x) - 0.5
        s = 0.55 - i * 0.04
        camels.append(camel(x, y, s))
    camels.append(poly([(268, interp_y(d2, 268)), (268.6, interp_y(d2, 268) - 7.5), (270.4, interp_y(d2, 268) - 7.5), (271, interp_y(d2, 268))])
                  + circle(269.5, interp_y(d2, 268) - 8.8, 1.4))
    sc.add("".join(camels), "#3E1C33")
    dune([(-10, 630), (96, 582), (200, 626), (300, 594), (370, 606)], "#A04C49", "#6C2B3C")
    d4 = dune([(-10, 712), (70, 664), (176, 704), (290, 646), (370, 668)], "#6F2E3F", "#46182C")
    ripples = []
    for k in range(6):
        y0 = 716 + k * 11
        pts = [(x, y0 + 5 * math.sin(x / 26 + k) + (x - 180) * 0.05) for x in range(-10, 371, 10)]
        ripples.append(poly(pts, close=False))
    sc.add("".join(ripples), stroke="#9A4A55", sw=1.1, salpha=0.35)
    return sc


def camel(x, y, s):
    """Klein kameelsilhouet, voeten op (x, y), schaal s (ca. 40 breed bij s=1)."""
    pts = [(-14, 0), (-13, -14), (-16, -16), (-17, -21), (-12, -27), (-6, -22), (0, -31), (6, -24), (10, -23),
           (14, -30), (18, -32), (22, -30), (20, -27), (16, -26), (13, -17), (12, -14), (11, 0), (9, 0), (8, -12),
           (2, -13), (0, 0), (-2, 0), (-3, -13), (-8, -13), (-10, 0), (-12, 0), (-12, -12), (-13, -12), (-12.5, 0)]
    return poly([(x + px * s, y + py * s) for px, py in pts])


def geometrisch():
    sc = Scene("geometrisch", "abstracte vormen, retro-zon en een low-poly landschap")
    rng = random.Random(3)
    sc.add(rect(0, 0, W, H), Lin(0, 0, W, H, [(0, "#141236"), (0.6, "#24184C"), (1, "#30174D")]))
    # grote zachte cirkels in de hoeken
    sc.add(circle(20, 110, 130), Lin(-110, -20, 150, 240, [(0, "#FF6F91", 0.75), (1, "#845EC2", 0.15)]))
    sc.add(circle(352, 352, 96), Lin(260, 260, 448, 448, [(0, "#2EC4B6", 0.55), (1, "#2EC4B6", 0.05)]))
    sc.add(circle(300, 112, 54), stroke="#FFC75F", sw=3, salpha=0.7)
    sc.add(circle(300, 112, 40), stroke="#FFC75F", sw=1.4, salpha=0.45)
    dots = "".join(circle(22 + i * 13, 330 + j * 13, 1.6) for i in range(6) for j in range(5))
    sc.add(dots, "#F9F871", alpha=0.45)
    sc.add(poly([(296, 34), (318, 72), (274, 72)]), stroke="#F9A8D4", sw=2, salpha=0.6)
    sc.add(poly([(40, 262), (58, 292), (22, 292)]), "#2EC4B6", alpha=0.55)
    sc.add(rect(312, 236, 22, 22), stroke="#B39CD0", sw=2, salpha=0.55)
    sc.add(f"M200,{n(14)}l18,0" + f"M326,420l20,0" + "M14,410l14,0", stroke="#FFFFFF", sw=2, salpha=0.35)
    # retro-zon met strepen
    sun_y = 506
    sc.add(circle(180, sun_y, 82), Lin(0, sun_y - 82, 0, sun_y + 30, [(0, "#FFD36E"), (0.55, "#FF8C6B"), (1, "#F2577E")]))
    stripes = "".join(rect(80, sun_y - 12 + i * 13, 200, 3 + i * 1.2) for i in range(7))
    sc.add(stripes, Lin(0, 0, W, H, [(0, "#141236"), (0.6, "#24184C"), (1, "#30174D")]))
    # low-poly landschap
    cols, rows = 9, 8
    pts = []
    for r in range(rows):
        row = []
        for c in range(cols):
            x = -20 + c * 50 + (rng.uniform(-14, 14) if 0 < c < cols - 1 else 0)
            if r == 0:
                y = 560 + 40 * math.cos((x - 180) / 70) * 0 + rng.uniform(-48, 18) + abs(x - 180) * -0.12
            else:
                y = 560 + r * 34 + rng.uniform(-10, 10) if r < rows - 1 else H + 4
            row.append((x, y))
        pts.append(row)
    palette = ["#FF6F91", "#C65BA6", "#845EC2", "#4B6CC9", "#2EC4B6"]

    def col_at(x, y):
        t = max(0, min(1, (x + 20) / 400)) * (len(palette) - 1)
        i = min(int(t), len(palette) - 2)
        c = mix(palette[i], palette[i + 1], t - i)
        depth = (y - 540) / 240
        return shade(c, -0.25 - depth * 0.45 + rng.uniform(-0.08, 0.08))

    for r in range(rows - 1):
        for c in range(cols - 1):
            a, b, d, e = pts[r][c], pts[r][c + 1], pts[r + 1][c], pts[r + 1][c + 1]
            for tri in ([a, b, e], [a, e, d]) if (r + c) % 2 == 0 else ([a, b, d], [b, e, d]):
                cx = sum(p[0] for p in tri) / 3
                cy = sum(p[1] for p in tri) / 3
                sc.add(poly(tri), col_at(cx, cy))
    edges = []
    for r in range(rows - 1):
        edges.append(poly(pts[r], close=False))
    sc.add("".join(edges), stroke="#FFFFFF", sw=0.6, salpha=0.12)
    return sc


SCENES = [dageraad, bergen, nachthemel, zee, bos, aurora, duinen, geometrisch]

if __name__ == "__main__":
    os.makedirs(SVG_DIR, exist_ok=True)
    for make in SCENES:
        sc = make()
        with open(os.path.join(SVG_DIR, f"{sc.name}.svg"), "w") as fh:
            fh.write(sc.svg())
        with open(os.path.join(XML_DIR, f"bg_{sc.name}.xml"), "w") as fh:
            fh.write(sc.xml())
        print(f"{sc.name}: ok")
