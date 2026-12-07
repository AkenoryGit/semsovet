#!/usr/bin/env python3
"""Иконка «Семсовет», вариант Б «7Я»: всё собирается из одной геометрии.

Запуск:  pip install shapely && python3 docs/design/icon/make_icon.py
PNG рисует Chromium через Playwright (render.js рядом); без node будут только SVG и XML.

Сетка — 108 × 108, как у адаптивной иконки Android (1 единица = 1 dp).
Видимая часть на Android — круг 72 dp, безопасная зона — круг 66 dp (радиус 33).
Вся геометрия — заливки без обводок, чтобы одинаково работать в SVG,
VectorDrawable и монохромном слое (дом с вырезанными «7Я» и звездой).
"""
import json
import math
import os
import shutil
import subprocess
import base64

from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union
from shapely import affinity

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '7ya')

# ---------------------------------------------------------------- параметры
P = dict(
    # дом (до масштаба): конёк, свес крыши, стены, низ
    peak=21.0, eave_y=47.0, eave_hw=32.0, eave_th=2.6, wall_hw=26.0, base=75.0,
    r_peak=2.6, r_eave=0.7, r_base=2.2,
    # буквы «7Я»: верх и низ строки, левый край, ширина 7, просвет, ширина Я
    lt=44.0, lb=70.0, x0=33.0, w7=18.5, gap=4.5, wy=19.0,
    t=5.5,      # толщина горизонталей
    sv=6.0,     # толщина стойки Я
    s7=7.0,     # ширина наклонной ножки 7 и ноги Я по горизонтали
    hb=16.0,    # высота петли Я
    tm=5.0,     # толщина средней перекладины Я
    # звезда в щипце
    star_cy=33.0, star_r=6.5,
    # размещение: Android (безопасная зона) и iPhone (маска почти во весь квадрат)
    fg_scale=0.88, fg_dy=1.4,
    ios_scale=1.2, ios_dy=1.6,
)

# Цвета из docs/design.md
C = dict(
    kumach='#C8342B', paper='#F6F1E7', graphite='#22201C',
    dark_bg='#1A1816', dark_kumach='#EE6A5D',
)


# ---------------------------------------------------------------- геометрия
def fillet(pts, radii, seg=6):
    """Скругляет углы многоугольника: radii[i] — радиус в вершине i (0 — острый угол)."""
    out = []
    n = len(pts)
    for i in range(n):
        cx, cy = pts[i]
        r = radii[i]
        if r <= 0:
            out.append((cx, cy))
            continue
        px, py = pts[i - 1]
        nx, ny = pts[(i + 1) % n]
        v1 = (px - cx, py - cy)
        l1 = math.hypot(*v1)
        v1 = (v1[0] / l1, v1[1] / l1)
        v2 = (nx - cx, ny - cy)
        l2 = math.hypot(*v2)
        v2 = (v2[0] / l2, v2[1] / l2)
        th = math.acos(max(-1.0, min(1.0, v1[0] * v2[0] + v1[1] * v2[1])))
        d = r / math.tan(th / 2)
        bis = (v1[0] + v2[0], v1[1] + v2[1])
        lb = math.hypot(*bis)
        bis = (bis[0] / lb, bis[1] / lb)
        h = r / math.sin(th / 2)
        oc = (cx + bis[0] * h, cy + bis[1] * h)
        t1 = (cx + v1[0] * d, cy + v1[1] * d)
        t2 = (cx + v2[0] * d, cy + v2[1] * d)
        a1 = math.atan2(t1[1] - oc[1], t1[0] - oc[0])
        a2 = math.atan2(t2[1] - oc[1], t2[0] - oc[0])
        da = (a2 - a1 + math.pi) % (2 * math.pi) - math.pi
        for k in range(seg + 1):
            a = a1 + da * k / seg
            out.append((oc[0] + r * math.cos(a), oc[1] + r * math.sin(a)))
    return out


def house(p):
    c = 54.0
    ey, et = p['eave_y'], p['eave_th']
    pts = [
        (c, p['peak']),
        (c + p['eave_hw'], ey), (c + p['eave_hw'], ey + et), (c + p['wall_hw'], ey + et),
        (c + p['wall_hw'], p['base']), (c - p['wall_hw'], p['base']),
        (c - p['wall_hw'], ey + et), (c - p['eave_hw'], ey + et), (c - p['eave_hw'], ey),
    ]
    re, rb = p['r_eave'], p['r_base']
    radii = [p['r_peak'], re, re, 0.0, rb, rb, 0.0, re, re]
    return Polygon(fillet(pts, radii))


def star(cx, cy, R, ratio=0.382):
    pts = []
    for i in range(10):
        a = -math.pi / 2 + i * math.pi / 5
        rr = R if i % 2 == 0 else R * ratio
        pts.append((cx + rr * math.cos(a), cy + rr * math.sin(a)))
    return Polygon(pts)


def seven(p):
    x0, top, bot, w, t, s = p['x0'], p['lt'], p['lb'], p['w7'], p['t'], p['s7']
    bar = box(x0, top, x0 + w, top + t)
    xb = x0 + 3.5
    stem = Polygon([(x0 + w - s, top + t - 0.01), (x0 + w, top + t - 0.01), (xb + s, bot), (xb, bot)])
    return unary_union([bar, stem])


def ya(p):
    x1 = p['x0'] + p['w7'] + p['gap']
    x2 = x1 + p['wy']
    top, bot, t, sv, hb, tm, s = p['lt'], p['lb'], p['t'], p['sv'], p['hb'], p['tm'], p['s7']
    stem = box(x2 - sv, top, x2, bot)
    ro = hb / 2
    outer = unary_union([box(x1 + ro, top, x2 - sv + 0.01, top + hb),
                         Point(x1 + ro, top + ro).buffer(ro, quad_segs=8)])
    ih = hb - t - tm
    ri = ih / 2
    lw = t + 0.6  # левая дуга петли чуть толще горизонталей — так она не «тает» мелко
    inner = unary_union([box(x1 + lw + ri, top + t, x2 - sv, top + t + ih),
                         Point(x1 + lw + ri, top + t + ri).buffer(ri, quad_segs=6)])
    bowl = outer.difference(inner)
    lx = x2 - sv + 0.01
    leg = Polygon([(lx - s, top + hb - 0.5), (lx, top + hb - 0.5), (x1 + s, bot), (x1, bot)])
    return unary_union([stem, bowl, leg])


def shapes(p, scale, dy):
    def place(g):
        return affinity.translate(affinity.scale(g, scale, scale, origin=(54, 54)), 0, dy)
    h = place(house(p))
    s = place(star(54, p['star_cy'], p['star_r']))
    l = place(unary_union([seven(p), ya(p)]))
    mono = h.difference(unary_union([s, l]))
    return dict(house=h, star=s, letters=l, mono=mono)


# ---------------------------------------------------------------- вывод
def f(v):
    s = f'{v:.2f}'.rstrip('0').rstrip('.')
    return '0' if s == '-0' else s


def path_d(g):
    polys = [g] if g.geom_type == 'Polygon' else list(g.geoms)
    parts = []
    for poly in polys:
        for ring in [poly.exterior, *poly.interiors]:
            pts = list(ring.coords)[:-1]
            # после M пары координат — неявные L (так понимают и SVG, и VectorDrawable)
            parts.append('M' + ' '.join(f'{f(x)} {f(y)}' for x, y in pts) + 'Z')
    return ''.join(parts)


def svg(body, size=1024, label='Семсовет'):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="{size}" height="{size}" '
            f'role="img" aria-label="{label}">\n{body}\n</svg>\n')


def rect(color):
    return f'<rect width="108" height="108" fill="{color}"/>'


def p_(g, color):
    return f'<path fill="{color}" fill-rule="evenodd" d="{path_d(g)}"/>'


def color_layers(sh, bg=None):
    body = [rect(bg)] if bg else []
    body += [p_(sh['house'], C['paper']), p_(sh['star'], C['kumach']), p_(sh['letters'], C['graphite'])]
    return '\n'.join(body)


def vector_drawable(paths):
    items = '\n'.join(
        f'    <path\n        android:fillColor="{col}"\n        android:fillType="evenOdd"\n'
        f'        android:pathData="{path_d(g)}" />' for g, col in paths)
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<!-- Сгенерировано docs/design/icon/make_icon.py — правки вносить туда. -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="108dp"\n    android:height="108dp"\n'
            '    android:viewportWidth="108"\n    android:viewportHeight="108">\n'
            f'{items}\n</vector>\n')


ADAPTIVE = '''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
'''

IOS_CONTENTS = {
    "images": [
        {"filename": "icon-1024.png", "idiom": "universal", "platform": "ios", "size": "1024x1024"},
        {"appearances": [{"appearance": "luminosity", "value": "dark"}],
         "filename": "icon-1024-dark.png", "idiom": "universal", "platform": "ios", "size": "1024x1024"},
        {"appearances": [{"appearance": "luminosity", "value": "tinted"}],
         "filename": "icon-1024-tinted.png", "idiom": "universal", "platform": "ios", "size": "1024x1024"},
    ],
    "info": {"author": "xcode", "version": 1},
}


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as fh:
        fh.write(text)


def main():
    p = P
    fg = shapes(p, p['fg_scale'], p['fg_dy'])
    ios = shapes(p, p['ios_scale'], p['ios_dy'])

    if os.path.isdir(OUT):
        shutil.rmtree(OUT)

    # --- SVG: мастер (квадрат с фоном, раскладка iPhone) и слои Android
    svgs = {
        'icon.svg': svg(color_layers(ios, C['kumach'])),
        'android/background.svg': svg(rect(C['kumach']), label='Семсовет: фон'),
        'android/foreground.svg': svg(color_layers(fg), label='Семсовет: передний слой'),
        'android/monochrome.svg': svg(p_(fg['mono'], '#000000'), label='Семсовет: монохромный слой'),
        'android/full.svg': svg(color_layers(fg, C['kumach']), label='Семсовет: Android, оба слоя'),
        'ios/dark.svg': svg(rect(C['dark_bg']) + '\n' + p_(ios['mono'], C['dark_kumach']), label='Семсовет: тёмная'),
        'ios/tinted.svg': svg(rect('#000000') + '\n' + p_(ios['mono'], '#FFFFFF'), label='Семсовет: тонированная'),
    }
    for name, text in svgs.items():
        write(os.path.join(OUT, name), text)

    # --- Android: ресурсы, готовые к копированию в androidApp/src/main/res
    res = os.path.join(OUT, 'android', 'res')
    write(os.path.join(res, 'drawable', 'ic_launcher_foreground.xml'), vector_drawable(
        [(fg['house'], C['paper']), (fg['star'], C['kumach']), (fg['letters'], C['graphite'])]))
    write(os.path.join(res, 'drawable', 'ic_launcher_monochrome.xml'), vector_drawable([(fg['mono'], '#FF000000')]))
    write(os.path.join(res, 'mipmap-anydpi-v26', 'ic_launcher.xml'), ADAPTIVE)
    write(os.path.join(res, 'mipmap-anydpi-v26', 'ic_launcher_round.xml'), ADAPTIVE)
    write(os.path.join(res, 'values', 'ic_launcher_background.xml'),
          '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
          f'    <color name="ic_launcher_background">{C["kumach"]}</color>\n</resources>\n')

    # --- Знак в приложении (экран входа, «Обновите»): раскладка iPhone без фона, фон — кумачовый квадрат
    # со скруглением в самом приложении. Копия — в shared/ui/src/commonMain/composeResources/drawable,
    # сборка проверяет совпадение.
    write(os.path.join(OUT, 'app', 'app_mark.xml'), vector_drawable(
        [(ios['house'], C['paper']), (ios['star'], C['kumach']), (ios['letters'], C['graphite'])]))

    # --- iPhone: каталог AppIcon.appiconset (PNG рисует render.js)
    appicon = os.path.join(OUT, 'ios', 'AppIcon.appiconset')
    write(os.path.join(appicon, 'Contents.json'), json.dumps(IOS_CONTENTS, indent=2) + '\n')

    # --- PNG и лист проверки
    renders = [
        (os.path.join(OUT, 'icon.svg'), os.path.join(appicon, 'icon-1024.png'), 1024),
        (os.path.join(OUT, 'ios/dark.svg'), os.path.join(appicon, 'icon-1024-dark.png'), 1024),
        (os.path.join(OUT, 'ios/tinted.svg'), os.path.join(appicon, 'icon-1024-tinted.png'), 1024),
    ]
    old_b = os.path.join(HERE, 'b-7ya.svg')
    sheet = check_sheet({k: os.path.join(OUT, k) for k in svgs}, old_b)
    write(os.path.join(OUT, '.check.html'), sheet)
    job = {'svg': renders, 'html': [(os.path.join(OUT, '.check.html'), os.path.join(OUT, 'check.png'), 1440)]}
    try:
        subprocess.run(['node', os.path.join(HERE, 'render.js'), json.dumps(job)], check=True)
    except (OSError, subprocess.CalledProcessError) as e:
        print('PNG не нарисованы:', e)
    finally:
        os.remove(os.path.join(OUT, '.check.html'))
    shrink(os.path.join(OUT, 'check.png'))

    # отчёт о безопасной зоне
    for name, g in [('дом', fg['house']), ('монохромный', fg['mono'])]:
        r = max(math.hypot(x - 54, y - 54) for x, y in g.convex_hull.exterior.coords)
        minx, miny, maxx, maxy = g.bounds
        print(f'{name}: до центра не дальше {r:.1f} dp (зона 33), размер {maxx - minx:.1f} × {maxy - miny:.1f} dp')


def shrink(png):
    """Лист проверки — в палитру 256 цветов, чтобы не раздувать репозиторий (если есть Pillow)."""
    try:
        from PIL import Image
    except ImportError:
        return
    if os.path.exists(png):
        Image.open(png).convert('RGB').quantize(256, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE).save(png, optimize=True)


# ---------------------------------------------------------------- лист проверки
def uri(path):
    with open(path, 'rb') as fh:
        return 'data:image/svg+xml;base64,' + base64.b64encode(fh.read()).decode()


def check_sheet(files, old_b):
    full, ios, mono = uri(files['android/full.svg']), uri(files['icon.svg']), uri(files['android/monochrome.svg'])
    fgu, dark, tint = uri(files['android/foreground.svg']), uri(files['ios/dark.svg']), uri(files['ios/tinted.svg'])
    old = uri(old_b)
    sizes = [160, 56, 32, 24]

    def andr(src, s, radius='50%'):
        return (f'<div class="m" style="width:{s}px;height:{s}px;border-radius:{radius}">'
                f'<img src="{src}" style="width:{s * 1.5}px;height:{s * 1.5}px;left:{-s / 4}px;top:{-s / 4}px"></div>')

    def iosi(src, s):
        return f'<img src="{src}" style="width:{s}px;height:{s}px;border-radius:{s * 0.2237:.1f}px;display:block">'

    def themed(s, dk):
        bg, fgc = ('#2E3036', '#C3D0F0') if dk else ('#DCE4FA', '#24386A')
        return (f'<div class="m" style="width:{s}px;height:{s}px;border-radius:50%;background:{bg}">'
                f'<div style="position:absolute;width:{s * 1.5}px;height:{s * 1.5}px;left:{-s / 4}px;top:{-s / 4}px;'
                f'background:{fgc};-webkit-mask:url({mono}) center/contain no-repeat"></div></div>')

    def row(name, fn):
        return f'<div class="row"><span>{name}</span>{"".join(fn(s) for s in sizes)}</div>'

    def tinted(s):
        return (f'<div class="m" style="width:{s}px;height:{s}px;border-radius:{s * 0.2237:.1f}px;background:#1C1C1E">'
                f'<div style="position:absolute;inset:0;background:#F2C46B;-webkit-mask:url({tint}) center/contain no-repeat;'
                f'-webkit-mask-mode:luminance;mask-mode:luminance"></div></div>')

    def label(s):
        return (f'<div class="lab" style="width:{max(s, 64)}px">{iosi(ios, s)}'
                f'<b style="font-size:{max(10, min(13, s / 4)):.0f}px">Семсовет</b></div>')

    def wall(title, bg, dk):
        ink = '#F3ECE0' if dk else '#22201C'
        rows = (row('Android, круг', lambda s: andr(full, s))
                + row('Samsung, скругл.', lambda s: andr(full, s, '30%'))
                + row('iPhone', lambda s: iosi(ios, s))
                + row('Тема Android 13+', lambda s: themed(s, dk))
                + row('Подпись', label))
        if dk:
            rows += row('iPhone, тёмная', lambda s: iosi(dark, s)) + row('iPhone, тонир.', tinted)
        return f'<div class="wall" style="background:{bg};color:{ink}"><h3>{title}</h3>{rows}</div>'

    checker = ('background:repeating-conic-gradient(#B9B2A6 0 25%,#CFC9BE 0 50%) 0 0/16px 16px')
    zones = ('<svg viewBox="0 0 108 108" style="position:absolute;inset:0;width:100%;height:100%">'
             '<circle cx="54" cy="54" r="36" fill="none" stroke="#3B6EA8" stroke-width=".5" stroke-dasharray="2 1.5"/>'
             '<circle cx="54" cy="54" r="33" fill="none" stroke="#2F7A55" stroke-width=".5"/></svg>')

    def layer(src, cap, extra=''):
        return (f'<figure><div style="position:relative;width:200px;height:200px;{checker};border-radius:12px;overflow:hidden">'
                f'{extra}<img src="{src}" style="position:absolute;inset:0;width:200px">{zones}</div><figcaption>{cap}</figcaption></figure>')

    return f'''<!doctype html><html lang="ru"><head><meta charset="utf-8"><style>
body{{margin:0;width:1440px;background:#F6F1E7;color:#22201C;font:15px/1.45 Inter,sans-serif}}
.pad{{padding:44px 56px}} h1{{margin:0 0 6px;font-size:34px;letter-spacing:-.3px}} h2{{margin:0 0 14px;font-size:20px}}
h3{{margin:0 0 4px;font-size:15px;font-weight:600}} p{{margin:0;color:#6B645A}}
.top{{display:flex;gap:28px;align-items:flex-start;margin-top:26px}}
figure{{margin:0;display:flex;flex-direction:column;gap:8px}} figcaption{{font-size:13px;color:#6B645A;max-width:200px}}
.walls{{display:grid;grid-template-columns:1fr 1fr;gap:0;margin-top:30px}}
.wall{{padding:24px 28px;display:flex;flex-direction:column;gap:14px}}
.row{{display:flex;align-items:center;gap:22px}} .row span{{width:128px;font-size:13px;opacity:.75}}
.m{{position:relative;overflow:hidden;flex:none}} .m img{{position:absolute}}
.lab{{display:flex;flex-direction:column;align-items:center;gap:4px}} .lab b{{font-weight:500;white-space:nowrap}}
.ba{{display:flex;gap:40px;align-items:flex-end;margin-top:30px}} .ba div{{display:flex;gap:14px;align-items:flex-end}}
</style></head><body><div class="pad">
<h1>Семсовет · иконка «7Я»</h1>
<p>Шаг 0.2 — доводка варианта Б. Буквы крупнее и толще, дом в безопасной зоне Android, звезда — окно в щипце.</p>
<div class="top">
<figure>{iosi(ios, 200)}<figcaption>iPhone, 1024 px — мастер <code>icon.svg</code></figcaption></figure>
{layer(fgu, 'Передний слой Android на фоне клетки. Зелёный круг — безопасная зона 66 dp, синий — видимая часть 72 dp')}
<figure><div style="width:200px;height:200px;border-radius:12px;background:#C8342B"></div><figcaption>Фон — кумач #C8342B</figcaption></figure>
{layer(mono, 'Монохромный слой: дом с вырезанными «7Я» и звездой')}
<figure>{iosi(dark, 200)}<figcaption>iPhone, тёмная (iOS 18+)</figcaption></figure>
</div>
<div class="ba"><div><h2 style="margin:0 12px 0 0">Было → стало</h2></div>
<div>{''.join(iosi(old, s) for s in (56, 32, 24))}</div><div style="font-size:28px;color:#6B645A">→</div>
<div>{''.join(iosi(ios, s) for s in (56, 32, 24))}</div></div>
</div>
<div class="walls">
{wall('Светлые обои', 'linear-gradient(160deg,#EEF2F5,#C6D3DC)', False)}
{wall('Тёмные обои', 'linear-gradient(160deg,#23272E,#0C0E12)', True)}
{wall('Тёплые светлые обои', 'linear-gradient(160deg,#F7D3B4,#E48A5E)', False)}
{wall('Тёмные цветные обои', 'linear-gradient(160deg,#3B2030,#6E2B2B)', True)}
</div></body></html>'''


if __name__ == '__main__':
    main()
