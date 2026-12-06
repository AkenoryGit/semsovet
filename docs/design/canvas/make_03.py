"""Доски дизайн-системы для холста (шаг 0.3): DsColors, DsType, DsComponents.

Запуск:  python3 -B docs/design/canvas/make_03.py — пишет доски рядом с собой, цвета из docs/design/system/tokens.json.
"""
import json
import os
import sys
HERE = os.path.dirname(os.path.abspath(__file__))
SYSTEM = os.path.join(HERE, '..', 'system')
sys.path.insert(0, SYSTEM)
import make_tokens as mt

T = json.load(open(os.path.join(SYSTEM, 'tokens.json'), encoding='utf-8'))
C = {c['id']: c for c in T['colors']}
L = {k: v['light'] for k, v in C.items()}
D = {k: v['dark'] for k, v in C.items()}
OUT = HERE + '/'


def cr(a, b):
    return f'{mt.contrast(a, b):.1f}'.replace('.', ',')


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
UNB = 'font-family: Unbounded, sans-serif'


def board(title, w, h, inner, bg=L['paper']):
    return (HEAD.format(title=title)
            + f'<div style="width: {w}px; height: {h}px; box-sizing: border-box; padding: 52px 64px; background: {bg}; color: {L["ink"]}; font-family: Inter, sans-serif; display: flex; flex-direction: column; gap: 28px">\n'
            + inner + '\n</div>\n' + TAIL.format(w=w, h=h))


def header(h1, text, right):
    return f'''  <div style="display: flex; justify-content: space-between; align-items: flex-end; gap: 40px">
    <div style="display: flex; flex-direction: column; gap: 10px">
      <h1 style="margin: 0; {UNB}; font-weight: 800; font-size: 42px; letter-spacing: -0.5px">{h1}</h1>
      <p style="margin: 0; font-size: 17px; line-height: 1.5; color: {L['inkMuted']}; max-width: 900px">{text}</p>
    </div>
    <div style="font-size: 14px; color: {L['inkMuted']}; text-align: right; line-height: 1.5; flex: none">{right}</div>
  </div>'''


# ------------------------------------------------------------------ иконки (линейные, 24)
IC = {
    'plus': '<path d="M12 5v14M5 12h14"></path>',
    'cart': '<path d="M3 4h2l2.4 11h10.2L20 8H6.2"></path><circle cx="9" cy="19" r="1.4"></circle><circle cx="17" cy="19" r="1.4"></circle>',
    'gift': '<rect x="3.5" y="8" width="17" height="4" rx="1"></rect><path d="M5 12v8h14v-8M12 8v12M12 8c-1.5-3-5-3.5-5-1.2C7 8 9.5 8 12 8zm0 0c1.5-3 5-3.5 5-1.2C17 8 14.5 8 12 8z"></path>',
    'home': '<path d="M4 11l8-6.5 8 6.5M6 9.5V20h12V9.5"></path>',
    'menu': '<path d="M7 3v8M5 3v5a2 2 0 0 0 4 0V3M7 11v10M16 3c-2 1.5-2.5 4-2.5 7H17V3zM17 10v11"></path>',
    'more': '<circle cx="5.5" cy="12" r="1.3"></circle><circle cx="12" cy="12" r="1.3"></circle><circle cx="18.5" cy="12" r="1.3"></circle>',
    'check': '<path d="M5 12.5l4.5 4.5L19 7.5"></path>',
    'phones': '<path d="M4 14v-2a8 8 0 0 1 16 0v2"></path><rect x="3" y="14" width="4" height="6" rx="1.5"></rect><rect x="17" y="14" width="4" height="6" rx="1.5"></rect>',
    'thumb': '<path d="M7 11v9H4v-9zM7 11l4-7a2 2 0 0 1 3 2l-1 4h5a2 2 0 0 1 2 2.3l-1.2 6A2 2 0 0 1 16.8 20H7"></path>',
    'eyeoff': '<path d="M3 3l18 18M10.6 5.1A10 10 0 0 1 22 12a14 14 0 0 1-3 3.7M6.6 6.6A14 14 0 0 0 2 12s3.5 7 10 7a9 9 0 0 0 4-.9"></path>',
    'milk': '<path d="M8 3h8v3l2 3v12H6V9l2-3zM6 9h12"></path>',
    'bread': '<path d="M5 11a7 4 0 0 1 14 0v8H5zM9 11v3M12 11v3M15 11v3"></path>',
    'coffee': '<path d="M5 8h11v6a5 5 0 0 1-5 5h-1a5 5 0 0 1-5-5zM16 10h2a2 2 0 0 1 0 4h-2"></path>',
    'star': '<path d="M12 4l2.4 5 5.4.6-4 3.7 1.1 5.3L12 16l-4.9 2.6 1.1-5.3-4-3.7 5.4-.6z"></path>',
}


def icon(name, size=24, sw=1.9):
    return (f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="{sw}" '
            f'stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">{IC[name]}</svg>')


# ------------------------------------------------------------------ доска 1: цвета
def swatch(c, theme, dark):
    t = C[c]
    border = f'border: 1px solid {D["outline"] if dark else L["line"]}; '
    muted = D['inkMuted'] if dark else L['inkMuted']
    return (f'<div style="display: flex; flex-direction: column; gap: 6px; min-width: 0">'
            f'<div style="height: 44px; border-radius: 12px; background: {t[theme]}; {border}box-sizing: border-box"></div>'
            f'<div style="font-size: 14px; font-weight: 600; line-height: 1.25">{t["ru"]}</div>'
            f'<div style="font-size: 14px; color: {muted}; line-height: 1.25">{t[theme]}</div></div>')


def text_on(bg_id, theme, P):
    bg = P[bg_id]
    lines = []
    for fg, label in (('ink', 'Графит'), ('inkMuted', 'Карандаш'), ('kumachText', 'Кумач-текст'), ('pineText', 'Хвоя-текст')):
        if fg == 'pineText' and bg_id in ('blush', 'goldSoft'):
            continue
        if fg == 'kumachText' and bg_id == 'pineSoft':
            continue
        if fg == 'inkMuted' and bg_id == 'pineSoft':
            continue
        lines.append(f'<div style="display: flex; justify-content: space-between; gap: 8px; font-size: 15px; line-height: 1.3">'
                     f'<span style="color: {P[fg]}; font-weight: 500">{label}</span><span style="color: {P[fg]}">{cr(P[fg], bg)}</span></div>')
    return (f'<div style="background: {bg}; border-radius: 16px; padding: 12px 14px; display: flex; flex-direction: column; gap: 4px">'
            f'<div style="font-size: 14px; font-weight: 700; color: {P["ink"]}; margin-bottom: 2px">{C[bg_id]["ru"]}</div>{"".join(lines)}</div>')


def fill_sample(bg, fg, label, P):
    return (f'<div style="background: {P[bg]}; color: {P[fg]}; border-radius: 999px; height: 44px; padding: 0 16px; display: flex; align-items: center; justify-content: space-between; gap: 10px; font-size: 15px; font-weight: 600">'
            f'<span>{label}</span><span>{cr(P[fg], P[bg])}</span></div>')


def color_panel(dark):
    P = D if dark else L
    theme = 'dark' if dark else 'light'
    ids = [c['id'] for c in T['colors'] if c['id'] != 'scrim']
    sw = ''.join(swatch(i, theme, dark) for i in ids)
    texts = ''.join(text_on(b, theme, P) for b in ('paper', 'tile', 'sunken', 'blush', 'goldSoft', 'pineSoft'))
    fills = ''.join(fill_sample(b, f, l, P) for b, f, l in (
        ('kumach', 'onKumach', 'На кумаче'), ('ink', 'onInk', 'На графите'), ('gold', 'onGold', 'На золоте'), ('pine', 'onPine', 'На хвое')))
    h2c = P['ink']
    return f'''<div style="background: {P['paper']}; color: {P['ink']}; border-radius: 28px; padding: 28px; display: flex; flex-direction: column; gap: 18px; {'' if dark else 'border: 1px solid ' + L['line'] + '; '}box-sizing: border-box">
      <h2 style="margin: 0; {UNB}; font-weight: 700; font-size: 22px; color: {h2c}">{'Тёмная тема' if dark else 'Светлая тема'}</h2>
      <div style="display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 14px 12px">{sw}</div>
      <div style="font-size: 14px; font-weight: 600; color: {P['inkMuted']}; margin-top: 6px">Текст на фонах — контраст, нужно от 4,5</div>
      <div style="display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px">{texts}</div>
      <div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px">{fills}</div>
    </div>'''


def people_row():
    names = ['П', 'А', 'Т', 'Н', 'Д', 'М', 'К', 'Л']
    items = ''.join(
        f'<div style="display: flex; flex-direction: column; align-items: center; gap: 6px; width: 104px">'
        f'<div style="width: 48px; height: 48px; border-radius: 50%; background: {p["hex"]}; color: {T["peopleText"]}; font-weight: 700; font-size: 18px; display: flex; align-items: center; justify-content: center">{n}</div>'
        f'<div style="font-size: 14px; font-weight: 600">{p["ru"]}</div><div style="font-size: 14px; color: {L["inkMuted"]}; text-align: center; line-height: 1.35">{p["hex"]}<br>{cr(T["peopleText"], p["hex"])} : 1</div></div>'
        for p, n in zip(T['people'], names))
    return f'''<div style="background: {L['tile']}; border-radius: 28px; padding: 24px 28px; display: flex; align-items: center; gap: 28px">
      <div style="display: flex; flex-direction: column; gap: 6px; width: 260px; flex: none">
        <h2 style="margin: 0; {UNB}; font-weight: 700; font-size: 20px">Цвета людей</h2>
        <p style="margin: 0; font-size: 15px; line-height: 1.45; color: {L['inkMuted']}">Одни и те же в обеих темах, буквы белые. Первые четыре — демо-семья: Паша, Аня, Тёма, Нина.</p>
      </div>
      <div style="display: flex; gap: 8px; flex-wrap: wrap">{items}</div>
    </div>'''


colors_inner = '\n'.join([
    header('Цвета и контраст',
           'Палитра «Кумач и бумага», проверенная по контрасту: текст — не ниже 4,5 : 1, кнопки, рамки полей и галочки — не ниже 3 : 1. Всего 72 пары, все проходят. Источник — tokens.json, из него собирается Color.kt.',
           'Шаг 0.3 · 06.12.2026<br>Дизайн-система'),
    f'  <div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 24px">\n    {color_panel(False)}\n    {color_panel(True)}\n  </div>',
    '  ' + people_row(),
    f'''  <div style="background: {L['goldSoft']}; border-radius: 20px; padding: 16px 20px; font-size: 15px; line-height: 1.5; color: {L['ink']}">
    <b>Что поменялось после шага 0.1.</b> Карандаш чуть темнее (#6B645A → #696259). Новые: Рамка — для полей и второстепенных кнопок; Хвоя-текст и Хвоя-фон. В тёмной теме кумач стал глубже (#EE6A5D → #CC3A30), чтобы на главной кнопке читалась белая надпись, а для красного текста появился отдельный светлый Кумач-текст #F28D83.
  </div>'''])

# ------------------------------------------------------------------ доска 2: шрифты, отступы, скругления
TYPE = [
    ('headlineLarge', 'Unbounded', 700, 28, 34, -0.3, 'Подарки', 'Заголовок экрана'),
    ('headlineMedium', 'Unbounded', 700, 22, 28, -0.2, '12 000 ₽', 'Раздел, крупная сумма'),
    ('headlineSmall', 'Unbounded', 600, 18, 24, 0, 'Новый год · через 25 дней', 'Большая карточка'),
    ('titleLarge', 'Inter', 600, 20, 26, 0, 'Удалить желание?', 'Шторка, окно'),
    ('titleMedium', 'Inter', 600, 17, 22, 0, 'Наушники с шумодавом', 'Название в списке'),
    ('bodyLarge', 'Inter', 400, 17, 24, 0, 'Серые или чёрные, с чехлом.', 'Основной текст'),
    ('bodyMedium', 'Inter', 400, 15, 22, 0, 'Аня добавила 3 желания', 'Текст в карточке'),
    ('bodySmall', 'Inter', 400, 14, 20, 0, '≈ 12 000 ₽ · Техника', 'Подпись, «Карандаш»'),
    ('labelLarge', 'Inter', 600, 16, 20, 0, 'Иду в магазин', 'Кнопка'),
    ('labelMedium', 'Inter', 500, 15, 20, 0, 'Впечатления', 'Чип'),
    ('labelSmall', 'Inter', 500, 14, 18, 0, 'Покупки', 'Вкладка, счётчик'),
]
WN = {400: 'Regular', 500: 'Medium', 600: 'SemiBold', 700: 'Bold', 800: 'ExtraBold'}


def type_rows():
    out = []
    for name, fam, w, size, lh, ls, sample, role in TYPE:
        color = L['inkMuted'] if name == 'bodySmall' else L['ink']
        out.append(
            f'<div style="display: grid; grid-template-columns: 170px minmax(0, 1fr) 190px; gap: 16px; align-items: baseline; padding: 10px 0; border-bottom: 1px solid {L["line"]}">'
            f'<div style="font-size: 14px; font-weight: 600; color: {L["inkMuted"]}">{name}</div>'
            f'<div style="font-family: {fam}, sans-serif; font-weight: {w}; font-size: {size}px; line-height: {lh}px; letter-spacing: {ls}px; color: {color}; white-space: nowrap; overflow: hidden; text-overflow: ellipsis">{sample}</div>'
            f'<div style="font-size: 14px; color: {L["inkMuted"]}; line-height: 1.35">{fam} {WN[w]} {size}/{lh}<br>{role}</div></div>')
    return ''.join(out)


SPACE = [('xs', 4), ('s', 8), ('m', 12), ('l', 16), ('xl', 24), ('xxl', 32), ('xxxl', 48)]
RAD = [('Чекбокс', 8, 40), ('Поле', 14, 52), ('Значок', 16, 56), ('Плитка', 18, 60), ('Карточка', 22, 68), ('Шторка', 28, 76)]
SIZES = [('Цель нажатия', '48'), ('Главная кнопка', '56'), ('Кнопка', '48'), ('Чип', '40'), ('Поле', '56'),
         ('Строка списка', '64'), ('Плитка товара', '88'), ('Вкладки', '72'), ('Аватар', '40 / 56'), ('Значок', '24 / 20')]


def type_inner():
    space = ''.join(
        f'<div style="display: flex; align-items: center; gap: 14px"><div style="width: 56px; font-size: 14px; color: {L["inkMuted"]}">{n}</div>'
        f'<div style="width: {v * 4}px; height: 16px; border-radius: 4px; background: {L["kumach"]}"></div><div style="font-size: 14px; font-weight: 600">{v}</div></div>'
        for n, v in SPACE)
    rad = ''.join(
        f'<div style="display: flex; flex-direction: column; gap: 6px; align-items: flex-start"><div style="width: {s}px; height: {s}px; border-radius: {r}px; background: {L["sunken"]}; border: 1.5px solid {L["outline"]}; box-sizing: border-box"></div>'
        f'<div style="font-size: 14px; font-weight: 600">{r}</div><div style="font-size: 14px; color: {L["inkMuted"]}">{n}</div></div>'
        for n, r, s in RAD)
    sizes = ''.join(
        f'<div style="display: flex; justify-content: space-between; gap: 12px; font-size: 15px; padding: 6px 0; border-bottom: 1px solid {L["line"]}"><span>{n}</span><b>{v} dp</b></div>'
        for n, v in SIZES)
    card = f'background: {L["tile"]}; border-radius: 28px; padding: 26px 28px; display: flex; flex-direction: column; gap: 14px'
    h2 = f'margin: 0; {UNB}; font-weight: 700; font-size: 20px'
    cap = f'margin: 0; font-size: 15px; line-height: 1.45; color: {L["inkMuted"]}'
    return '\n'.join([
        header('Шрифты, отступы, скругления',
               'Unbounded — заголовки экранов и разделов, суммы. Inter — всё остальное. Мельче 14 sp текста нет, даже у вкладок. В приложении — свои файлы шрифтов: латиница, кириллица, цифры, ₽, тонкий пробел; 7 начертаний, около 420 КБ.',
               'Шаг 0.3 · 06.12.2026<br>Дизайн-система'),
        f'''  <div style="display: grid; grid-template-columns: minmax(0, 1.55fr) minmax(0, 1fr); gap: 24px; flex-grow: 1">
    <div style="{card}">
      <h2 style="{h2}">Шкала текста</h2>
      <div style="display: flex; flex-direction: column">{type_rows()}</div>
      <p style="{cap}">Цены в столбик — цифрами одной ширины (tnum). Суммы — «12 000 ₽» с тонким неразрывным пробелом.</p>
    </div>
    <div style="display: flex; flex-direction: column; gap: 24px">
      <div style="{card}"><h2 style="{h2}">Отступы, сетка 4 dp</h2>{space}<p style="{cap}">Поля экрана 16, на разложенном Fold — 24. Внутри карточки 16, между карточками 12, в шторке 24.</p></div>
      <div style="{card}"><h2 style="{h2}">Скругления</h2><div style="display: flex; gap: 12px; align-items: flex-end">{rad}</div><p style="{cap}">Кнопки и чипы — «таблетки».</p></div>
      <div style="{card}"><h2 style="{h2}">Размеры</h2><div style="display: flex; flex-direction: column">{sizes}</div></div>
    </div>
  </div>'''])


# ------------------------------------------------------------------ доска 3: компоненты
def comp_column(dark):
    P = D if dark else L
    mu = P['inkMuted']

    def sec(title, body, note=''):
        n = f'<span style="font-weight: 400; color: {mu}"> · {note}</span>' if note else ''
        return (f'<div style="display: flex; flex-direction: column; gap: 10px">'
                f'<div style="font-size: 14px; font-weight: 600; color: {P["ink"]}">{title}{n}</div>{body}</div>')

    btn = (f'<div style="display: flex; gap: 12px; align-items: center; flex-wrap: wrap">'
           f'<button style="height: 56px; padding: 0 24px 0 20px; border-radius: 999px; border: none; background: {P["kumach"]}; color: {P["onKumach"]}; font: 600 16px Inter, sans-serif; display: inline-flex; align-items: center; gap: 8px">{icon("plus", 20, 2.2)}Желание</button>'
           f'<button style="height: 48px; padding: 0 20px; border-radius: 999px; border: 1.5px solid {P["outline"]}; background: {P["tile"]}; color: {P["ink"]}; font: 600 16px Inter, sans-serif">Иду в магазин</button>'
           f'<button style="height: 48px; padding: 0 12px; border-radius: 999px; border: none; background: transparent; color: {P["kumachText"]}; font: 600 16px Inter, sans-serif">Отмена</button></div>')

    def chip(label, sel=False):
        bg, fg = (P['ink'], P['onInk']) if sel else (P['sunken'], P['ink'])
        return f'<button style="height: 40px; padding: 0 16px; border-radius: 999px; border: none; background: {bg}; color: {fg}; font: 500 15px Inter, sans-serif">{label}</button>'
    chips = (f'<div style="display: flex; gap: 8px; flex-wrap: wrap; align-items: center">{chip("Все", True)}{chip("Вещи")}{chip("Техника")}{chip("Впечатления")}'
             f'<span style="height: 32px; padding: 0 12px; border-radius: 999px; background: {P["blush"]}; color: {P["kumachText"]}; font: 700 14px Inter, sans-serif; display: inline-flex; align-items: center">+1</span></div>')

    def gift(title, sub, tile_icon, trailing):
        return (f'<div style="background: {P["tile"]}; border-radius: 22px; padding: 16px; display: flex; gap: 14px; align-items: center">'
                f'<div style="width: 56px; height: 56px; border-radius: 16px; background: {P["blush"]}; color: {P["kumachText"]}; display: flex; align-items: center; justify-content: center; flex: none">{icon(tile_icon, 26, 1.8)}</div>'
                f'<div style="flex-grow: 1; min-width: 0; display: flex; flex-direction: column; gap: 4px"><div style="font: 600 17px/22px Inter, sans-serif; color: {P["ink"]}">{title}</div>'
                f'<div style="font: 400 14px/20px Inter, sans-serif; color: {mu}">{sub}</div></div>{trailing}</div>')
    vote = (f'<button aria-label="Снять голос, голосов: 3" aria-pressed="true" style="height: 48px; min-width: 72px; padding: 0 16px; border-radius: 999px; border: 1.5px solid {P["blush"]}; background: {P["blush"]}; color: {P["kumachText"]}; font: 700 16px Inter, sans-serif; display: inline-flex; align-items: center; justify-content: center; gap: 8px; flex: none; box-sizing: border-box">{icon("thumb", 20, 2)}3</button>')
    booked = (f'<span style="height: 32px; padding: 0 12px; border-radius: 999px; background: {P["gold"]}; color: {P["onGold"]}; font: 600 14px Inter, sans-serif; display: inline-flex; align-items: center; gap: 6px; flex: none">{icon("star", 16, 2)}Бронь</span>')
    cards = (f'<div style="display: flex; flex-direction: column; gap: 12px">'
             f'{gift("Наушники с шумодавом", "≈ 12 000 ₽ · Техника", "phones", vote)}'
             f'{gift("Сертификат в театр", "5 000 ₽ · Впечатления · Паша", "gift", booked)}</div>')

    def tile(name, sub, ic, need):
        bg, fg = (P['kumach'], P['onKumach']) if need else (P['sunken'], P['ink'])
        s = f'<span style="font-size: 14px; font-weight: 500">{sub}</span>' if sub else ''
        return (f'<button style="height: 88px; border-radius: 18px; border: none; background: {bg}; color: {fg}; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 2px; font: 600 15px Inter, sans-serif; padding: 0 4px">'
                f'{icon(ic, 26, 1.8)}{name}{s}</button>')
    tiles = (f'<div style="display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 8px">'
             f'{tile("Молоко", "3,2 %", "milk", True)}{tile("Батон", "", "bread", True)}{tile("Кофе", "", "coffee", False)}{tile("Молоко", "", "milk", False)}</div>')

    def row(text, sub, checked):
        box = (f'<span style="width: 24px; height: 24px; border-radius: 8px; background: {P["pine"]}; color: {P["onPine"]}; display: flex; align-items: center; justify-content: center; flex: none">{icon("check", 18, 2.6)}</span>'
               if checked else f'<span style="width: 24px; height: 24px; border-radius: 8px; border: 2px solid {P["outline"]}; box-sizing: border-box; flex: none"></span>')
        tc = f'color: {mu}; text-decoration: line-through' if checked else f'color: {P["ink"]}'
        return (f'<label style="height: 64px; display: flex; align-items: center; gap: 14px; padding: 0 16px; background: {P["tile"]}">'
                f'{box}<span style="flex-grow: 1; font: 500 17px Inter, sans-serif; {tc}">{text}</span><span style="font: 400 14px Inter, sans-serif; color: {mu}">{sub}</span></label>')
    rows = (f'<div style="border-radius: 22px; overflow: hidden; display: flex; flex-direction: column; gap: 1px; background: {P["line"]}">'
            f'{row("Мука", "2 кг", False)}{row("Яблоки", "Тёма", True)}</div>')

    def field(label, value, state):
        border = {'idle': f'1.5px solid {P["outline"]}', 'focus': f'2px solid {P["kumach"]}', 'error': f'2px solid {P["kumachText"]}'}[state]
        helper = {'idle': '', 'focus': f'<div style="font-size: 14px; color: {mu}">До 80 знаков</div>',
                  'error': f'<div style="font-size: 14px; color: {P["kumachText"]}; font-weight: 500">Без названия не сохранить</div>'}[state]
        vc = mu if not value else P['ink']
        v = value or 'Что хочется'
        return (f'<div style="display: flex; flex-direction: column; gap: 6px; min-width: 0"><div style="font-size: 14px; font-weight: 500; color: {mu}">{label}</div>'
                f'<div style="height: 56px; border-radius: 14px; background: {P["tile"]}; border: {border}; box-sizing: border-box; display: flex; align-items: center; padding: 0 16px; font: 400 17px Inter, sans-serif; color: {vc}">{v}</div>{helper}</div>')
    fields = (f'<div style="display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px">'
              f'{field("Название", "", "idle")}{field("Название", "Наушники", "focus")}{field("Название", "", "error")}</div>')

    seg = (f'<div style="display: inline-flex; padding: 4px; border-radius: 999px; background: {P["sunken"]}; gap: 4px; align-self: flex-start">'
           f'<button style="height: 40px; padding: 0 18px; border-radius: 999px; border: none; background: {P["tile"]}; color: {P["ink"]}; font: 600 15px Inter, sans-serif">Мой список</button>'
           f'<button style="height: 40px; padding: 0 18px; border-radius: 999px; border: none; background: transparent; color: {mu}; font: 500 15px Inter, sans-serif">Списки семьи</button></div>')

    banner = (f'<div style="display: flex; gap: 10px; align-items: center; background: {P["goldSoft"]}; border-radius: 14px; padding: 12px 14px; font-size: 15px; color: {P["ink"]}">'
              f'{icon("eyeoff", 20, 2)}Аня не видит голоса, брони и комментарии</div>')

    def nav_item(label, ic, sel=False, badge=False):
        col = P['kumachText'] if sel else mu
        ind = f'background: {P["blush"]}; ' if sel else ''
        b = (f'<span style="position: absolute; top: -4px; right: 6px; min-width: 22px; height: 22px; padding: 0 5px; box-sizing: border-box; border-radius: 999px; background: {P["kumach"]}; color: {P["onKumach"]}; font: 700 14px/22px Inter, sans-serif; text-align: center">3</span>' if badge else '')
        return (f'<a href="#" style="flex: 1; display: flex; flex-direction: column; align-items: center; gap: 4px; padding-top: 10px; text-decoration: none; color: {col}; font: {"600" if sel else "500"} 14px Inter, sans-serif">'
                f'<span style="position: relative; width: 56px; height: 32px; border-radius: 999px; {ind}display: flex; align-items: center; justify-content: center">{icon(ic, 24, 1.9)}{b}</span>{label}</a>')
    nav = (f'<nav style="height: 72px; background: {P["tile"]}; border-top: 1px solid {P["line"]}; display: flex; border-radius: 0 0 22px 22px">'
           f'{nav_item("Главная", "home")}{nav_item("Покупки", "cart", badge=True)}{nav_item("Подарки", "gift", True)}{nav_item("Меню", "menu")}{nav_item("Ещё", "more")}</nav>')

    sheet = (f'<div style="position: relative; height: 300px; border-radius: 22px; overflow: hidden; background: {P["paper"]}">'
             f'<div style="position: absolute; inset: 0; padding: 18px; display: flex; flex-direction: column; gap: 10px">'
             f'<div style="height: 22px; width: 50%; border-radius: 8px; background: {P["sunken"]}"></div><div style="height: 72px; border-radius: 22px; background: {P["tile"]}"></div><div style="height: 72px; border-radius: 22px; background: {P["tile"]}"></div></div>'
             f'<div style="position: absolute; inset: 0; background: {"rgba(0,0,0,0.6)" if dark else "rgba(0,0,0,0.4)"}"></div>'
             f'<div style="position: absolute; left: 0; right: 0; bottom: 0; background: {P["tile"]}; border-radius: 28px 28px 0 0; padding: 12px 24px 20px; display: flex; flex-direction: column; gap: 12px">'
             f'<div style="width: 32px; height: 4px; border-radius: 2px; background: {P["outline"]}; align-self: center"></div>'
             f'<div style="font: 600 20px/26px Inter, sans-serif; color: {P["ink"]}">Удалить желание?</div>'
             f'<div style="font: 400 15px/22px Inter, sans-serif; color: {mu}">Голоса и бронь к нему тоже удалятся.</div>'
             f'<div style="display: flex; gap: 8px; justify-content: flex-end"><button style="height: 48px; padding: 0 16px; border-radius: 999px; border: none; background: transparent; color: {P["kumachText"]}; font: 600 16px Inter, sans-serif">Отмена</button>'
             f'<button style="height: 48px; padding: 0 22px; border-radius: 999px; border: none; background: {P["kumach"]}; color: {P["onKumach"]}; font: 600 16px Inter, sans-serif">Удалить</button></div></div></div>')

    parts = [
        sec('Кнопки', btn, 'главная 56, остальные 48'),
        sec('Чипы', chips, 'выбранный — графит'),
        sec('Карточки', cards, 'плитка, скругление 22'),
        sec('Плитки товаров', tiles, 'кумач — нужно купить, подложка — куплено'),
        sec('Список с галочками', rows, 'строка 64'),
        sec('Поля', fields, 'обычное, в фокусе, с ошибкой'),
        sec('Переключатель', seg),
        sec('Плашка', banner, 'золото-фон'),
        sec('Нижние вкладки', nav, 'подписи 14, а не 12'),
        sec('Шторка', sheet, 'скругление 28, затемнение под ней'),
    ]
    return (f'<div style="background: {P["paper"]}; color: {P["ink"]}; border-radius: 28px; padding: 28px; display: flex; flex-direction: column; gap: 20px; {"" if dark else "border: 1px solid " + L["line"] + "; "}box-sizing: border-box">'
            f'<h2 style="margin: 0; {UNB}; font-weight: 700; font-size: 22px">{"Тёмная тема" if dark else "Светлая тема"}</h2>'
            + ''.join(parts) + '</div>')


comp_inner = '\n'.join([
    header('Компоненты',
           'Кнопки, чипы, карточки, плитки, поля, вкладки и шторка в обеих темах. На экране одна главная кнопка — красная; удаление подтверждается в шторке. Выключенные кнопки не рисуем: чего нельзя сделать — того на экране нет.',
           'Шаг 0.3 · 06.12.2026<br>Дизайн-система'),
    f'  <div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 24px; flex-grow: 1">\n    {comp_column(False)}\n    {comp_column(True)}\n  </div>'])

open(OUT + 'DsColors.dc.html', 'w').write(board('Семсовет: цвета и контраст', 1440, 1540, colors_inner))
open(OUT + 'DsType.dc.html', 'w').write(board('Семсовет: шрифты, отступы, скругления', 1440, 1360, type_inner()))
open(OUT + 'DsComponents.dc.html', 'w').write(board('Семсовет: компоненты', 1440, 1920, comp_inner))
print('ok')
