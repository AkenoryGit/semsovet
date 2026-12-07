"""Компоненты для макетов на холсте: телефоны, кнопки, поля, карточки, вкладки, шторка.

Цвета берутся из docs/design/system/tokens.json — те же, что в Color.kt, в обеих темах.
Каждая функция получает палитру P (L — светлая, D — тёмная) и возвращает кусок HTML
с инлайн-стилями, как принято в досках холста. Экраны собираются в make_04.py и следующих.
Размеры — в dp, 1 dp = 1 px доски.
"""
import json
import os
import random

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..', '..'))

T = json.load(open(os.path.join(ROOT, 'docs', 'design', 'system', 'tokens.json'), encoding='utf-8'))
C = {c['id']: c for c in T['colors']}
L = {k: v['light'] for k, v in C.items()}
D = {k: v['dark'] for k, v in C.items()}
L['dark'], D['dark'] = False, True
PEOPLE = {p['ru']: p['hex'] for p in T['people']}
PASHA, ANYA, TEMA, NINA = PEOPLE['Синий'], PEOPLE['Малиновый'], PEOPLE['Зелёный'], PEOPLE['Охра']
# Иконка «7Я» (icon-1024.png), загружена на холст как картинка.
ICON_LIGHT = '/_blob/fccca96f46268dee87f746af3c904f87'

FW, FH = 444, 701      # Fold 8 сложенный, dp (измерено на телефоне автора, шаг 1.1)
UW, UH = 870, 657      # Fold 8 разложенный, dp (измерено на телефоне автора, шаг 1.1)
IW, IH = 390, 844      # iPhone
UNB = 'font-family: Unbounded, sans-serif'
BOARD_BG = '#E8DFCF'

HEAD = '''<!doctype html>
<html lang="ru">
<head>
<meta charset="utf-8">
<title>{title}</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<link rel="preconnect" href="https://fonts.googleapis.com">
<link href="https://fonts.googleapis.com/css2?family=Unbounded:wght@600;700;800&amp;family=Inter:wght@400;500;600;700&amp;display=swap" rel="stylesheet">
<style>
body{{margin:0}}
button{{cursor:pointer}}
</style>
</helmet>
'''
TAIL = '''</x-dc>
<script type="text/x-dc" data-dc-script data-props='{{"$preview":{{"width":{w},"height":{h}}}}}'>
class Component extends DCLogic {{
  renderVals() {{ return {{}}; }}
}}
</script>
</body>
</html>
'''

# ------------------------------------------------------------------ значки (линейные, 24)
IC = {
    'plus': '<path d="M12 5v14M5 12h14"></path>',
    'cart': '<path d="M3 4h2l2.4 11h10.2L20 8H6.2"></path><circle cx="9" cy="19" r="1.4"></circle><circle cx="17" cy="19" r="1.4"></circle>',
    'gift': '<rect x="3.5" y="8" width="17" height="4" rx="1"></rect><path d="M5 12v8h14v-8M12 8v12M12 8c-1.5-3-5-3.5-5-1.2C7 8 9.5 8 12 8zm0 0c1.5-3 5-3.5 5-1.2C17 8 14.5 8 12 8z"></path>',
    'home': '<path d="M4 11l8-6.5 8 6.5M6 9.5V20h12V9.5"></path>',
    'menu': '<path d="M7 3v8M5 3v5a2 2 0 0 0 4 0V3M7 11v10M16 3c-2 1.5-2.5 4-2.5 7H17V3zM17 10v11"></path>',
    'more': '<circle cx="5.5" cy="12" r="1.3"></circle><circle cx="12" cy="12" r="1.3"></circle><circle cx="18.5" cy="12" r="1.3"></circle>',
    'check': '<path d="M5 12.5l4.5 4.5L19 7.5"></path>',
    'phones': '<path d="M4 14v-2a8 8 0 0 1 16 0v2"></path><rect x="3" y="14" width="4" height="6" rx="1.5"></rect><rect x="17" y="14" width="4" height="6" rx="1.5"></rect>',
    'eyeoff': '<path d="M3 3l18 18M10.6 5.1A10 10 0 0 1 22 12a14 14 0 0 1-3 3.7M6.6 6.6A14 14 0 0 0 2 12s3.5 7 10 7a9 9 0 0 0 4-.9"></path>',
    'back': '<path d="M15 5l-7 7 7 7"></path>',
    'chev': '<path d="M9 5l7 7-7 7"></path>',
    'close': '<path d="M6 6l12 12M18 6L6 18"></path>',
    'mail': '<rect x="3" y="5" width="18" height="14" rx="2"></rect><path d="M3.5 6.5l8.5 6.5 8.5-6.5"></path>',
    'qr': '<rect x="4" y="4" width="6" height="6" rx="1"></rect><rect x="14" y="4" width="6" height="6" rx="1"></rect><rect x="4" y="14" width="6" height="6" rx="1"></rect><path d="M14 14h2v2h-2zM18 18h2v2h-2zM14 18v2M18 14h2"></path>',
    'userplus': '<circle cx="10" cy="8" r="3.5"></circle><path d="M3.5 20a6.5 6.5 0 0 1 13 0M19 8v6M16 11h6"></path>',
    'user': '<circle cx="12" cy="8" r="3.5"></circle><path d="M5 20a7 7 0 0 1 14 0"></path>',
    'phone': '<rect x="7" y="3" width="10" height="18" rx="2.5"></rect><path d="M11 18h2"></path>',
    'sliders': '<path d="M4 7h10M18 7h2M4 17h4M12 17h8"></path><circle cx="16" cy="7" r="2"></circle><circle cx="10" cy="17" r="2"></circle>',
    'pencil': '<path d="M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4"></path>',
    'heart': '<path d="M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z"></path>',
    'ban': '<circle cx="12" cy="12" r="8"></circle><path d="M6.5 6.5l11 11"></path>',
    'share': '<path d="M12 15V4M8 8l4-4 4 4M5 13v6a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-6"></path>',
    'copy': '<rect x="8" y="8" width="12" height="12" rx="2"></rect><path d="M16 8V5a1 1 0 0 0-1-1H5a1 1 0 0 0-1 1v10a1 1 0 0 0 1 1h3"></path>',
    'clock': '<circle cx="12" cy="12" r="8"></circle><path d="M12 8v4l3 2"></path>',
    'doc': '<path d="M7 3h7l4 4v14H7z"></path><path d="M14 3v4h4M10 12h5M10 16h5"></path>',
    'sparkle': '<path d="M11 4l1.8 4.6L17.5 10l-4.7 1.6L11 16l-1.8-4.4L4.5 10l4.7-1.4z"></path><path d="M18.5 15v5M16 17.5h5"></path>',
    'bell': '<path d="M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15zM10 20a2 2 0 0 0 4 0"></path>',
    'people': '<circle cx="9" cy="8" r="3"></circle><path d="M3.5 19a5.5 5.5 0 0 1 11 0"></path><circle cx="17" cy="9" r="2.5"></circle><path d="M15.5 14.2A4.5 4.5 0 0 1 21 18.5"></path>',
    'thumb': '<path d="M7 11v9H4v-9zM7 11l4-7a2 2 0 0 1 3 2l-1 4h5a2 2 0 0 1 2 2.3l-1.2 6A2 2 0 0 1 16.8 20H7"></path>',
    # шаг 0.5: подарки
    'star': '<path d="M12 4l2.4 5 5.4.6-4 3.7 1.1 5.3L12 16l-4.9 2.6 1.1-5.3-4-3.7 5.4-.6z"></path>',
    'grip': '<circle cx="9" cy="6" r="1.2"></circle><circle cx="15" cy="6" r="1.2"></circle><circle cx="9" cy="12" r="1.2"></circle><circle cx="15" cy="12" r="1.2"></circle><circle cx="9" cy="18" r="1.2"></circle><circle cx="15" cy="18" r="1.2"></circle>',
    'link': '<path d="M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5"></path>',
    'camera': '<path d="M4 8h3l2-3h6l2 3h3v11H4z"></path><circle cx="12" cy="13" r="3.5"></circle>',
    'bulb': '<path d="M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2.1h5c0-.9.4-1.6 1-2.1A6 6 0 0 0 12 3z"></path>',
    'send': '<path d="M4 12l16-8-6 16-2.5-6.5z"></path><path d="M11.5 13.5L20 4"></path>',
    'image': '<rect x="3.5" y="5" width="17" height="14" rx="2"></rect><circle cx="9" cy="10" r="1.6"></circle><path d="M4 17l5-4.5 4 3.5 3-2.5 4 3.5"></path>',
    'down': '<path d="M6 9l6 6 6-6"></path>',
    'coins': '<ellipse cx="9" cy="7" rx="5" ry="2.5"></ellipse><path d="M4 7v4c0 1.4 2.2 2.5 5 2.5s5-1.1 5-2.5V7"></path><path d="M10 15.5c.6 1.2 2.6 2 5 2 2.8 0 5-1.1 5-2.5v-4c0-1.2-1.7-2.2-4-2.4"></path>',
    'party': '<path d="M4 20l4-12 8 8z"></path><path d="M13 5c1 1 1 2.5 0 3.5M17 9c1-1 2.5-1 3.5 0M15 3v1.5M20 7h1.5"></path>',
    'plaid': '<rect x="4" y="5" width="16" height="14" rx="2"></rect><path d="M4 9.5h16M4 14h16M9 5v14M14.5 5v14"></path>',
    'ticket': '<path d="M3.5 7.5h17v3a2 2 0 0 0 0 3v3h-17v-3a2 2 0 0 0 0-3z"></path><path d="M14.5 7.5v9" stroke-dasharray="1.5 2"></path>',
    'book': '<path d="M5 4.5h9.5a3 3 0 0 1 3 3V20H8a3 3 0 0 1-3-3z"></path><path d="M5 17a3 3 0 0 1 3-3h9.5"></path>',
    'coffee': '<path d="M5 8h11v6a5 5 0 0 1-5 5h-1a5 5 0 0 1-5-5zM16 10h2a2 2 0 0 1 0 4h-2"></path>',
    'dice': '<rect x="4" y="4" width="16" height="16" rx="3"></rect><circle cx="9" cy="9" r="1.2"></circle><circle cx="15" cy="15" r="1.2"></circle><circle cx="15" cy="9" r="1.2"></circle><circle cx="9" cy="15" r="1.2"></circle>',
    'cup': '<path d="M7 4.5h10l-1.2 15.5H8.2z"></path><path d="M7.3 8.5h9.4"></path>',
    'brick': '<rect x="3" y="9" width="18" height="10" rx="1.5"></rect><rect x="5.5" y="5.5" width="4.5" height="3.5" rx="1"></rect><rect x="14" y="5.5" width="4.5" height="3.5" rx="1"></rect>',
    'scooter': '<circle cx="6" cy="18" r="2.2"></circle><circle cx="18" cy="18" r="2.2"></circle><path d="M8.2 18H15l2.5-13H20"></path>',
    'palette': '<path d="M12 4a8 8 0 1 0 0 16c1.5 0 2-1 2-2s-1-1.5-1-2.5S14 14 15 14h2a3 3 0 0 0 3-3c0-4-3.6-7-8-7z"></path><circle cx="8" cy="11" r="1.2"></circle><circle cx="11" cy="7.5" r="1.2"></circle><circle cx="15.5" cy="8.5" r="1.2"></circle>',
    'dino': '<path d="M3.5 19v-3.5A5.5 5.5 0 0 1 9 10h3V6.5A2.5 2.5 0 0 1 14.5 4h2A2.5 2.5 0 0 1 19 6.5V8h-4v3.5a6.5 6.5 0 0 1-3 5.5V19M8 19v-3M16.5 6h.5"></path>',
    'ball': '<circle cx="12" cy="12" r="8"></circle><path d="M4.6 9c4.9 1.3 9.9 1.3 14.8 0M4.6 15c4.9-1.3 9.9-1.3 14.8 0"></path>',
    'robot': '<rect x="5" y="8" width="14" height="11" rx="3"></rect><path d="M12 8V5M10 4.5h4"></path><circle cx="9.5" cy="13" r="1.2"></circle><circle cx="14.5" cy="13" r="1.2"></circle><path d="M3 12v3M21 12v3"></path>',
}


def icon(name, size=24, sw=1.9):
    return (f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="{sw}" '
            f'stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" style="flex: none">{IC[name]}</svg>')


def qr(size, seed):
    """Картинка «как QR-код» (ничего не кодирует)."""
    n = 25
    r = random.Random(seed)
    cells = {(x, y) for y in range(n) for x in range(n) if r.random() < 0.47}

    def finder(ox, oy):
        for y in range(-1, 8):
            for x in range(-1, 8):
                cells.discard((ox + x, oy + y))
        for y in range(7):
            for x in range(7):
                if x in (0, 6) or y in (0, 6) or (2 <= x <= 4 and 2 <= y <= 4):
                    cells.add((ox + x, oy + y))
    finder(0, 0)
    finder(n - 7, 0)
    finder(0, n - 7)
    for i in range(8, n - 8):
        cells.discard((i, 6))
        cells.discard((6, i))
        if i % 2 == 0:
            cells.add((i, 6))
            cells.add((6, i))
    d = ''.join(f'M{x} {y}h1v1h-1z' for x, y in sorted(cells) if 0 <= x < n and 0 <= y < n)
    return (f'<svg width="{size}" height="{size}" viewBox="-2 -2 {n + 4} {n + 4}" shape-rendering="crispEdges" role="img" aria-label="QR-код">'
            f'<rect x="-2" y="-2" width="{n + 4}" height="{n + 4}" rx="1.5" fill="#FFFFFF"></rect><path d="{d}" fill="#1A1816"></path></svg>')


# ------------------------------------------------------------------ системные полосы
def status_bar(P, ios=False):
    col = P['ink']
    bat = (f'<svg width="26" height="14" viewBox="0 0 26 14" aria-hidden="true"><rect x="1" y="1" width="21" height="12" rx="3.5" fill="none" stroke="{col}" stroke-width="1.6" opacity=".5"></rect>'
           f'<rect x="3" y="3" width="15" height="8" rx="2" fill="{col}"></rect><rect x="23.5" y="5" width="2" height="4" rx="1" fill="{col}" opacity=".5"></rect></svg>')
    wifi = (f'<svg width="18" height="14" viewBox="0 0 18 14" aria-hidden="true"><path d="M9 13.5l2.6-3.2a4.2 4.2 0 0 0-5.2 0zM3.6 7.4a8.4 8.4 0 0 1 10.8 0l1.6-2A11 11 0 0 0 2 5.4z" fill="{col}"></path></svg>')
    if ios:
        return (f'<div style="height: 54px; flex: none; display: flex; align-items: center; justify-content: space-between; padding: 0 30px 0 36px; position: relative">'
                f'<span style="font: 600 16px Inter, sans-serif; color: {col}">18:40</span>'
                f'<span style="position: absolute; left: 50%; top: 11px; width: 122px; height: 35px; margin-left: -61px; border-radius: 20px; background: #000"></span>'
                f'<span style="display: flex; gap: 6px; align-items: center">{wifi}{bat}</span></div>')
    return (f'<div style="height: 32px; flex: none; display: flex; align-items: center; justify-content: space-between; padding: 0 20px">'
            f'<span style="font: 600 14px Inter, sans-serif; color: {col}">18:40</span>'
            f'<span style="display: flex; gap: 6px; align-items: center">{wifi}{bat}</span></div>')


def gesture(P, ios=False, bg='transparent'):
    if ios:
        return (f'<div style="height: 34px; flex: none; display: flex; align-items: flex-end; justify-content: center; padding-bottom: 8px; box-sizing: border-box; background: {bg}">'
                f'<span style="width: 134px; height: 5px; border-radius: 3px; background: {P["ink"]}"></span></div>')
    return (f'<div style="height: 20px; flex: none; display: flex; align-items: center; justify-content: center; background: {bg}">'
            f'<span style="width: 108px; height: 4px; border-radius: 2px; background: {P["ink"]}; opacity: .45"></span></div>')


# ------------------------------------------------------------------ компоненты дизайн-системы
def main_button(P, label, ic=None, full=False):
    i = icon(ic, 20, 2.2) if ic else ''
    w = 'width: 100%; justify-content: center; ' if full else ''
    pad = '0 24px 0 20px' if ic and not full else '0 24px'
    return (f'<button style="height: 56px; {w}padding: {pad}; border-radius: 999px; border: none; background: {P["kumach"]}; color: {P["onKumach"]}; '
            f'font: 600 16px Inter, sans-serif; display: inline-flex; align-items: center; gap: 8px; flex: none; box-shadow: 0 4px 14px rgba(120, 30, 20, .22)">{i}{label}</button>')


def fab(P, label, ic, bottom):
    return f'<div style="position: absolute; right: 16px; bottom: {bottom}px">{main_button(P, label, ic)}</div>'


def sec_button(P, label, ic=None, full=False):
    i = icon(ic, 20, 2) if ic else ''
    w = 'width: 100%; justify-content: center; ' if full else ''
    return (f'<button style="height: 48px; {w}padding: 0 20px; border-radius: 999px; border: 1.5px solid {P["outline"]}; background: {P["tile"]}; color: {P["ink"]}; '
            f'font: 600 16px Inter, sans-serif; display: inline-flex; align-items: center; gap: 8px; flex: none">{i}{label}</button>')


def text_button(P, label, ic=None):
    i = icon(ic, 20, 2) if ic else ''
    return (f'<button style="height: 48px; padding: 0 12px; border-radius: 999px; border: none; background: transparent; color: {P["kumachText"]}; '
            f'font: 600 16px Inter, sans-serif; display: inline-flex; align-items: center; gap: 8px; flex: none">{i}{label}</button>')


def icon_button(P, ic, label, color=None):
    return (f'<button aria-label="{label}" style="width: 48px; height: 48px; border-radius: 999px; border: none; background: transparent; '
            f'color: {color or P["ink"]}; display: flex; align-items: center; justify-content: center; flex: none; padding: 0">{icon(ic, 24, 2)}</button>')


def field(P, label, value='', placeholder='', state='idle', helper='', suffix='', lead=None):
    border = {'idle': f'1.5px solid {P["outline"]}', 'focus': f'2px solid {P["kumach"]}'}[state]
    v = (f'<span style="color: {P["ink"]}">{value}</span>' if value
         else f'<span style="color: {P["inkMuted"]}">{placeholder}</span>')
    caret = f'<span style="width: 2px; height: 22px; background: {P["kumach"]}; margin-left: 1px"></span>' if state == 'focus' else ''
    s = f'<span style="margin-left: auto; color: {P["inkMuted"]}">{suffix}</span>' if suffix else ''
    li = f'<span style="color: {P["inkMuted"]}; display: flex; margin-right: 10px">{icon(lead, 20, 2)}</span>' if lead else ''
    h = f'<div style="font-size: 14px; line-height: 20px; color: {P["inkMuted"]}">{helper}</div>' if helper else ''
    return (f'<div style="display: flex; flex-direction: column; gap: 6px; min-width: 0">'
            f'<div style="font-size: 14px; font-weight: 500; color: {P["inkMuted"]}">{label}</div>'
            f'<div style="height: 56px; border-radius: 14px; background: {P["tile"]}; border: {border}; box-sizing: border-box; display: flex; align-items: center; padding: 0 16px; font: 400 17px Inter, sans-serif">{li}{v}{caret}{s}</div>{h}</div>')


def avatar(color, letter, size=40):
    fs = max(14, round(size * 0.42))
    return (f'<div aria-hidden="true" style="width: {size}px; height: {size}px; border-radius: 50%; background: {color}; color: #FFFFFF; font: 700 {fs}px Inter, sans-serif; '
            f'display: flex; align-items: center; justify-content: center; flex: none">{letter}</div>')


def icon_tile(P, ic, tone='blush', size=56):
    bg, fg = {'blush': (P['blush'], P['kumachText']), 'gold': (P['goldSoft'], P['ink']),
              'pine': (P['pineSoft'], P['pineText']), 'sunken': (P['sunken'], P['ink'])}[tone]
    return (f'<div style="width: {size}px; height: {size}px; border-radius: 16px; background: {bg}; color: {fg}; display: flex; align-items: center; justify-content: center; flex: none">'
            f'{icon(ic, 26 if size >= 56 else 24, 1.8)}</div>')


def plashka(P, ic, text):
    return (f'<div style="display: flex; gap: 10px; align-items: flex-start; background: {P["goldSoft"]}; border-radius: 14px; padding: 12px 14px; font: 400 15px/22px Inter, sans-serif; color: {P["ink"]}">'
            f'<span style="display: flex; padding-top: 1px">{icon(ic, 20, 2)}</span><span>{text}</span></div>')


def chev(P):
    return f'<span style="color: {P["inkMuted"]}; display: flex">{icon("chev", 20, 2)}</span>'


def row(P, lead, title, sub='', trailing=None, h=72, sel=False):
    t = trailing if trailing is not None else chev(P)
    s = f'<div style="font: 400 14px/20px Inter, sans-serif; color: {P["inkMuted"]}">{sub}</div>' if sub else ''
    bg = P['blush'] if sel else P['tile']
    return (f'<div style="min-height: {h}px; display: flex; align-items: center; gap: 14px; padding: 8px 12px 8px 16px; box-sizing: border-box; background: {bg}">'
            f'{lead}<div style="flex-grow: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px">'
            f'<div style="font: 600 17px/22px Inter, sans-serif; color: {P["ink"]}">{title}</div>{s}</div>{t}</div>')


def group(P, rows):
    return (f'<div style="border-radius: 22px; overflow: hidden; display: flex; flex-direction: column; gap: 1px; background: {P["line"]}; flex: none">'
            + ''.join(rows) + '</div>')


def section_title(P, text):
    return f'<div style="font: 600 14px/20px Inter, sans-serif; color: {P["inkMuted"]}; padding: 4px 4px 0">{text}</div>'


def top_bar(P, title, lead='back', actions=''):
    lb = icon_button(P, lead, 'Назад' if lead == 'back' else 'Закрыть') if lead else ''
    pad = '0 8px 0 4px' if lead else '0 8px 0 16px'
    return (f'<div style="height: 56px; flex: none; display: flex; align-items: center; gap: 4px; padding: {pad}">{lb}'
            f'<h1 style="margin: 0; flex-grow: 1; min-width: 0; {UNB}; font-weight: 700; font-size: 22px; line-height: 28px; letter-spacing: -0.2px; color: {P["ink"]}; white-space: nowrap; overflow: hidden; text-overflow: ellipsis">{title}</h1>{actions}</div>')


TABS = [('Главная', 'home'), ('Покупки', 'cart'), ('Подарки', 'gift'), ('Меню', 'menu'), ('Ещё', 'more')]


def tabs(P, selected, badge=True):
    items = []
    for label, ic in TABS:
        sel = label == selected
        col = P['kumachText'] if sel else P['inkMuted']
        ind = f'background: {P["blush"]}; ' if sel else ''
        b = (f'<span style="position: absolute; top: -4px; right: 4px; min-width: 22px; height: 22px; padding: 0 5px; box-sizing: border-box; border-radius: 999px; '
             f'background: {P["kumach"]}; color: {P["onKumach"]}; font: 700 14px/22px Inter, sans-serif; text-align: center">7</span>' if badge and label == 'Покупки' else '')
        items.append(f'<a href="#" style="flex: 1; display: flex; flex-direction: column; align-items: center; gap: 4px; padding-top: 10px; text-decoration: none; color: {col}; font: {"600" if sel else "500"} 14px Inter, sans-serif">'
                     f'<span style="position: relative; width: 56px; height: 32px; border-radius: 999px; {ind}display: flex; align-items: center; justify-content: center">{icon(ic, 24, 1.9)}{b}</span>{label}</a>')
    return (f'<div style="flex: none; background: {P["tile"]}; border-top: 1px solid {P["line"]}">'
            f'<nav style="height: 72px; display: flex">{"".join(items)}</nav>{gesture(P, bg=P["tile"])}</div>')


def rail(P, selected):
    items = []
    for label, ic in TABS:
        sel = label == selected
        col = P['kumachText'] if sel else P['inkMuted']
        ind = f'background: {P["blush"]}; ' if sel else ''
        b = (f'<span style="position: absolute; top: -4px; right: 2px; min-width: 22px; height: 22px; padding: 0 5px; box-sizing: border-box; border-radius: 999px; '
             f'background: {P["kumach"]}; color: {P["onKumach"]}; font: 700 14px/22px Inter, sans-serif; text-align: center">7</span>' if label == 'Покупки' else '')
        items.append(f'<a href="#" style="display: flex; flex-direction: column; align-items: center; gap: 4px; text-decoration: none; color: {col}; font: {"600" if sel else "500"} 14px Inter, sans-serif">'
                     f'<span style="position: relative; width: 56px; height: 32px; border-radius: 999px; {ind}display: flex; align-items: center; justify-content: center">{icon(ic, 24, 1.9)}{b}</span>{label}</a>')
    return (f'<nav style="width: 88px; flex: none; background: {P["tile"]}; border-right: 1px solid {P["line"]}; display: flex; flex-direction: column; align-items: center; gap: 20px; padding-top: 24px; box-sizing: border-box">'
            + ''.join(items) + '</nav>')


def card(P, inner, gap=12, pad=16):
    return (f'<div style="background: {P["tile"]}; border-radius: 22px; padding: {pad}px; display: flex; flex-direction: column; gap: {gap}px; flex: none">{inner}</div>')


def card_head(P, tile, title, sub='', trailing=''):
    s = f'<div style="font: 400 14px/20px Inter, sans-serif; color: {P["inkMuted"]}">{sub}</div>' if sub else ''
    return (f'<div style="display: flex; gap: 14px; align-items: center">{tile}'
            f'<div style="flex-grow: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px">'
            f'<div style="font: 600 17px/22px Inter, sans-serif; color: {P["ink"]}">{title}</div>{s}</div>{trailing}</div>')


def mini_chip(P, text):
    return (f'<span style="height: 32px; padding: 0 12px; border-radius: 999px; background: {P["sunken"]}; color: {P["ink"]}; font: 500 14px Inter, sans-serif; '
            f'display: inline-flex; align-items: center; flex: none">{text}</span>')


def plus_one(P, n='+1'):
    return (f'<button aria-label="Тоже хочу" style="height: 40px; min-width: 56px; padding: 0 14px; border-radius: 999px; border: none; background: {P["blush"]}; color: {P["kumachText"]}; '
            f'font: 700 15px Inter, sans-serif; flex: none">{n}</button>')


def wordmark(P, size=30):
    red = P['kumachText'] if P['dark'] else P['kumach']
    return (f'<div style="{UNB}; font-weight: 800; font-size: {size}px; line-height: 1.1; letter-spacing: -0.3px; color: {P["ink"]}">'
            f'<span style="color: {red}">СЕМ</span>СОВЕТ</div>')


def app_icon(P, size):
    # В приложении знак всегда кумачовый: тёмная иконка — только для рабочего стола iOS.
    return (f'<img src="{ICON_LIGHT}" alt="Иконка Семсовета" style="width: {size}px; height: {size}px; border-radius: {size * 0.2237:.1f}px; flex: none; '
            f'box-shadow: 0 6px 18px rgba(80, 30, 20, .18)">')


def sheet(P, background, inner, ios=False):
    scrim = 'rgba(0, 0, 0, 0.6)' if P['dark'] else 'rgba(0, 0, 0, 0.4)'
    return (f'{background}<div style="position: absolute; inset: 0; background: {scrim}"></div>'
            f'<div style="position: absolute; left: 0; right: 0; bottom: 0; background: {P["tile"]}; border-radius: 28px 28px 0 0; display: flex; flex-direction: column">'
            f'<div style="width: 32px; height: 4px; border-radius: 2px; background: {P["outline"]}; align-self: center; margin: 12px 0 8px"></div>'
            f'<div style="padding: 8px 24px 16px; display: flex; flex-direction: column; gap: 16px">{inner}</div>{gesture(P, ios, P["tile"])}</div>')


def screen(P, inner, w=FW, h=FH, ios=False, radius=None):
    rad = radius if radius is not None else (48 if ios else 30)
    return (f'<div style="position: relative; width: {w}px; height: {h}px; border-radius: {rad}px; overflow: hidden; background: {P["paper"]}; color: {P["ink"]}; '
            f'font-family: Inter, sans-serif; display: flex; flex-direction: column; flex: none; box-shadow: 0 1px 2px rgba(60, 40, 20, .08), 0 10px 30px rgba(60, 40, 20, .14)">{inner}</div>')


def labeled(title, note, w, scr):
    n = f'<div style="font-size: 15px; line-height: 1.45; color: {L["inkMuted"]}">{note}</div>' if note else ''
    return (f'<div style="display: flex; flex-direction: column; gap: 14px; width: {w}px; flex: none">'
            f'<div style="display: flex; flex-direction: column; gap: 4px{"; min-height: 66px" if note else ""}"><div style="font: 700 17px/22px Inter, sans-serif; color: {L["ink"]}">{title}</div>{n}</div>{scr}</div>')


def board(title, w, h, h1, text, rows, meta):
    head = (f'  <div style="display: flex; justify-content: space-between; align-items: flex-end; gap: 40px">'
            f'<div style="display: flex; flex-direction: column; gap: 10px"><h1 style="margin: 0; {UNB}; font-weight: 800; font-size: 42px; letter-spacing: -0.5px">{h1}</h1>'
            f'<p style="margin: 0; font-size: 17px; line-height: 1.5; color: {L["inkMuted"]}; max-width: 1100px">{text}</p></div>'
            f'<div style="font-size: 14px; color: {L["inkMuted"]}; text-align: right; line-height: 1.5; flex: none">{meta}<br>Демо-семья: Паша, Аня, Тёма, бабушка Нина</div></div>')
    body = ''
    for rt, items in rows:
        rtitle = f'<h2 style="margin: 0; {UNB}; font-weight: 700; font-size: 22px; color: {L["ink"]}">{rt}</h2>' if rt else ''
        body += (f'\n  <div style="display: flex; flex-direction: column; gap: 20px">{rtitle}'
                 f'<div style="display: flex; gap: 48px; align-items: flex-start">{"".join(items)}</div></div>')
    return (HEAD.format(title=title)
            + f'<div style="width: {w}px; height: {h}px; box-sizing: border-box; padding: 52px 64px; background: {BOARD_BG}; color: {L["ink"]}; font-family: Inter, sans-serif; display: flex; flex-direction: column; gap: 40px">\n'
            + head + body + '\n</div>\n' + TAIL.format(w=w, h=h))


def keypad(P):
    keys = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '', '0', '⌫']
    k = ''.join((f'<span style="height: 48px; border-radius: 10px; background: {P["tile"]}; color: {P["ink"]}; font: 500 22px Inter, sans-serif; display: flex; align-items: center; justify-content: center">{x}</span>'
                 if x else '<span></span>') for x in keys)
    return (f'<div aria-hidden="true" style="flex: none; background: {P["sunken"]}; padding: 8px; display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px">{k}</div>')


def u_screen(P, inner, with_rail=None):
    r = rail(P, with_rail) if with_rail else ''
    return screen(P, status_bar(P) + f'<div style="flex-grow: 1; min-height: 0; display: flex">{r}{inner}</div>' + gesture(P), UW, UH, radius=26)


# ------------------------------------------------------------------ подарки (шаг 0.5)
# «Фото» желания — рисунок на мягком фоне: настоящих фото в макетах нет.
PHOTO = {
    'phones': ('phones', '#E1D6C9', '#C7B8A6', '#3A332C'),
    'plaid': ('plaid', '#EED3C2', '#DDAE93', '#5A3626'),
    'spa': ('ticket', '#D3E4DB', '#A9C8BA', '#24483A'),
    'book': ('book', '#DADDEA', '#B5BBD6', '#2D3352'),
    'case': ('phone', '#EDE2C7', '#D8C597', '#4A3D1C'),
    'coffee': ('coffee', '#E4D6C8', '#C9AF96', '#43301F'),
    'dice': ('dice', '#D9E3EE', '#AFC2D8', '#24364D'),
    'cup': ('cup', '#DCE8E0', '#B3CDBE', '#22402F'),
    'ticket': ('ticket', '#F0D9D3', '#DDAFA4', '#5A2A22'),
    'brick': ('brick', '#F8DF9A', '#F0C35B', '#5A4210'),
    'scooter': ('scooter', '#CFE2F5', '#9FC3E8', '#1E3A5C'),
    'palette': ('palette', '#F8D2CC', '#EFA79C', '#5C2620'),
    'dino': ('dino', '#CDEBD8', '#94D0AB', '#1D4A30'),
    'robot': ('robot', '#E0DAF2', '#BDB1E4', '#33285A'),
}


def photo(kind, w, h, radius=16, label=''):
    ic, a, b, ink = PHOTO[kind]
    s = round((h if isinstance(w, str) else min(w, h)) * 0.5)
    sw = 1.6 if s >= 64 else 1.8
    return (f'<div role="img" aria-label="{label or "Фото"}" style="width: {w if isinstance(w, str) else str(w) + "px"}; height: {h}px; border-radius: {radius}px; flex: none; '
            f'background: radial-gradient(120% 100% at 30% 20%, {a} 0%, {b} 100%); color: {ink}; display: flex; align-items: center; justify-content: center">'
            f'{icon(ic, s, sw)}</div>')


def voters(P, people, size=28, ring=None):
    """Аватарки проголосовавших внахлёст. people — [(цвет, буква), ...]."""
    out = ''.join(f'<span style="margin-left: {0 if i == 0 else -8}px; border-radius: 50%; box-shadow: 0 0 0 2px {ring or P['tile']}">{avatar(c, l, size)}</span>'
                  for i, (c, l) in enumerate(people))
    return f'<span style="display: inline-flex; align-items: center">{out}</span>'


def vote_pill(P, n, mine=False, label=None):
    """Голос: не отдан — рамка, отдан — Румянец и Кумач-текст. Это переключатель, а не главная кнопка."""
    if mine:
        st = f'background: {P["blush"]}; color: {P["kumachText"]}; border: 1.5px solid {P["blush"]}'
    else:
        st = f'background: {P["tile"]}; color: {P["ink"]}; border: 1.5px solid {P["outline"]}'
    text = label if label is not None else str(n)
    aria = f'{"Снять голос" if mine else "Голосовать"}, голосов: {n}'
    return (f'<button aria-label="{aria}" aria-pressed="{"true" if mine else "false"}" style="height: 48px; min-width: 72px; padding: 0 16px; border-radius: 999px; {st}; '
            f'font: 700 16px Inter, sans-serif; display: inline-flex; align-items: center; justify-content: center; gap: 8px; flex: none; box-sizing: border-box">{icon("thumb", 20, 2)}{text}</button>')


def booking_chip(P, who):
    return (f'<span style="height: 32px; padding: 0 12px; border-radius: 999px; background: {P["gold"]}; color: {P["onGold"]}; font: 600 14px Inter, sans-serif; '
            f'display: inline-flex; align-items: center; gap: 6px; flex: none">{icon("star", 16, 2)}Берёт {who}</span>')


def tag(P, text, tone='sunken'):
    bg, fg = {'sunken': (P['sunken'], P['ink']), 'gold': (P['goldSoft'], P['ink']), 'pine': (P['pineSoft'], P['pineText']),
              'blush': (P['blush'], P['kumachText'])}[tone]
    return (f'<span style="height: 28px; padding: 0 10px; border-radius: 999px; background: {bg}; color: {fg}; font: 500 14px Inter, sans-serif; '
            f'display: inline-flex; align-items: center; flex: none; white-space: nowrap">{text}</span>')


def chip(P, label, sel=False, drop=False):
    bg, fg = (P['ink'], P['onInk']) if sel else (P['sunken'], P['ink'])
    d = icon('down', 18, 2) if drop else ''
    return (f'<button style="height: 40px; padding: 0 {12 if drop else 16}px 0 16px; border-radius: 999px; border: none; background: {bg}; color: {fg}; '
            f'font: 500 15px Inter, sans-serif; display: inline-flex; align-items: center; gap: 4px; flex: none; white-space: nowrap">{label}{d}</button>')


def chip_row(chips, pad=16):
    """Ряд чипов, который листается вбок (на макете — обрезан краем экрана)."""
    return (f'<div style="display: flex; gap: 8px; overflow: hidden; margin: 0 -{pad}px; padding: 0 {pad}px; flex: none">{"".join(chips)}</div>')
