"""Доски шага 0.6 для холста: покупки.

Запуск:  python3 -B docs/design/canvas/make_06.py
Пишет Shop06List, Shop06Store, Shop06Notify, Shop06Unfold и Shop06Icons (.dc.html) рядом с собой.
Компоненты — в mock.py, значки товаров — в docs/design/system/products.py (их же возьмёт шаг 3.2).
Размеры досок (SIZES) измерены в браузере с настоящими шрифтами; если экраны меняются — перемерить.
"""
import os
import sys

from mock import *  # noqa: F401,F403
from mock import FW, FH, IW, IH, UW, UH, L, D, UNB, PASHA, ANYA, TEMA, NINA, IC, PHOTO, ROOT  # noqa: F401

sys.path.insert(0, os.path.join(ROOT, 'docs', 'design', 'system'))
from products import PRODUCTS, SECTIONS, BY_ID  # noqa: E402

META = 'Шаг 0.6 · 07.12.2026'
SIZES = {'Shop06List.dc.html': (2540, 1935), 'Shop06Store.dc.html': (2978, 2173), 'Shop06Notify.dc.html': (1584, 2199),
         'Shop06Unfold.dc.html': (1916, 1746), 'Shop06Icons.dc.html': (2832, 1801)}

for _pid, _ru, _sec, _paths in PRODUCTS:
    IC['p_' + _pid] = ''.join(f'<path d="{d}"></path>' for d in _paths)
IC.update({
    'bag': '<path d="M5 8h14l-1 12H6z"></path><path d="M9 10V7a3 3 0 0 1 6 0v3"></path>',
    'cloudoff': '<path d="M3 3l18 18"></path><path d="M7 18h10.5M20.3 15.6A4 4 0 0 0 17 9.5a6 6 0 0 0-8.6-3.4M5.6 8.4A4.5 4.5 0 0 0 7 18"></path>',
    'trash': '<path d="M5 7h14M10 7V4.5h4V7M6.5 7l1 13h9l1-13"></path>',
    'minus': '<path d="M5 12h14"></path>',
    'leaf': '<path d="M5 19c0-8 5-13 14-14-1 9-6 14-14 14zM5 19l7-7"></path>',
    'suitcase': '<rect x="4" y="7.5" width="16" height="12" rx="2"></rect><path d="M9 7.5V5h6v2.5M4 12.5h16"></path>',
    'cross': '<path d="M9.5 4h5v5.5H20v5h-5.5V20h-5v-5.5H4v-5h5.5z"></path>',
})
PHOTO['cheese'] = ('p_cheese', '#F6E3B0', '#E9C66E', '#4F3A0C')

SEC = dict(SECTIONS)
SEC_ICON = {'veg': 'apple', 'dairy': 'milk', 'meat': 'fish', 'bread': 'bread', 'grocery': 'buckwheat', 'drinks': 'water',
            'chemistry': 'dish_soap', 'home': 'bulb', 'pharmacy': 'pills', 'other': 'cat_food'}


def body(P, inner, gap=12, pad='4px 16px 16px', clip=True):
    o = 'min-height: 0; overflow: hidden; ' if clip else ''
    return f'<div style="flex-grow: 1; {o}display: flex; flex-direction: column; gap: {gap}px; padding: {pad}">{inner}</div>'


def muted(P, text, size=14, extra=''):
    return f'<div style="font: 400 {size}px/{round(size * 1.43)}px Inter, sans-serif; color: {P["inkMuted"]}{extra}">{text}</div>'


def hero(P, ic, title, text, tone='blush'):
    return (f'<div style="display: flex; flex-direction: column; align-items: center; text-align: center; gap: 12px; padding: 32px 12px 16px">'
            f'{icon_tile(P, ic, tone, 72)}<div style="{UNB}; font-weight: 600; font-size: 18px; line-height: 24px; color: {P["ink"]}">{title}</div>'
            f'<div style="font: 400 16px/23px Inter, sans-serif; color: {P["inkMuted"]}; max-width: 340px">{text}</div></div>')


def heading(P, text, size=20):
    return f'<div style="{UNB}; font-weight: 700; font-size: {size}px; line-height: {size + 6}px; color: {P["ink"]}">{text}</div>'


def label(P, text):
    return f'<div style="font: 500 14px/20px Inter, sans-serif; color: {P["inkMuted"]}">{text}</div>'


# ================================================================== плитки товаров
def ptile(P, pid=None, name=None, note='', who=None, bought=False):
    """Плитка товара: «нужно купить» — Кумач, «куплено» — Подложка. Точка в углу — кто добавил."""
    bg, fg = (P['sunken'], P['ink']) if bought else (P['kumach'], P['onKumach'])
    name = name or BY_ID[pid][1]
    ic = (icon('p_' + pid, 32, 1.8) if pid
          else f'<span style="{UNB}; font-weight: 700; font-size: 24px; line-height: 32px">{name[0]}</span>')
    nm = (f'<div style="font: 600 14px/18px Inter, sans-serif; overflow: hidden; display: -webkit-box; -webkit-line-clamp: {1 if note else 2}; '
          f'-webkit-box-orient: vertical; overflow-wrap: break-word">{name}</div>')
    nt = (f'<div style="font: 400 14px/18px Inter, sans-serif; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 100%">{note}</div>'
          if note else '')
    dot = (f'<span aria-label="Добавил{"а" if who == ANYA else ""} {"Аня" if who == ANYA else "Паша"}" style="position: absolute; top: 8px; right: 8px; '
           f'width: 10px; height: 10px; border-radius: 50%; background: {who}; box-shadow: 0 0 0 2px {P["tile"] if bought else P["onKumach"]}"></span>' if who else '')
    return (f'<div style="position: relative; min-height: 92px; border-radius: 18px; background: {bg}; color: {fg}; display: flex; flex-direction: column; '
            f'align-items: center; gap: 6px; padding: 12px 6px 8px; box-sizing: border-box; text-align: center; min-width: 0">{dot}{ic}{nm}{nt}</div>')


def mtile(P, pid, name=None, h=72):
    """Плитка поменьше — для виджета."""
    name = name or BY_ID[pid][1]
    return (f'<div style="height: {h}px; border-radius: 16px; background: {P["kumach"]}; color: {P["onKumach"]}; display: flex; flex-direction: column; '
            f'align-items: center; justify-content: center; gap: 4px; padding: 0 4px; min-width: 0">{icon("p_" + pid, 24, 1.8)}'
            f'<div style="font: 600 14px/18px Inter, sans-serif; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 100%">{name}</div></div>')


def ktile(P, pid, size=56):
    return (f'<div style="width: {size}px; height: {size}px; border-radius: 16px; background: {P["kumach"]}; color: {P["onKumach"]}; display: flex; '
            f'align-items: center; justify-content: center; flex: none">{icon("p_" + pid, round(size * 0.5), 1.8)}</div>')


def grid(tiles, cols=3):
    return f'<div style="display: grid; grid-template-columns: repeat({cols}, minmax(0, 1fr)); gap: 8px; flex: none">{"".join(tiles)}</div>'


# ================================================================== данные демо-семьи
P_, A_ = PASHA, ANYA
NEED = [
    ('veg', [('banana', '1 кг', A_), ('tomato', '', P_), ('cucumber', '', P_)]),
    ('dairy', [('milk', '3,2 %', A_), ('cottage', '2 шт', A_), ('eggs', '10 шт', P_)]),
]
RECENT = ['cheese', 'apple', 'bread', 'butter', 'kefir', 'coffee', 'sour_cream', 'pasta', 'potato', 'onion', 'tea', 'water']
LISTS = [('Продукты', 7), ('Дом и хозяйство', 2), ('Аптека', 0)]


def need(P, data=NEED, cols=3, gap=12):
    out = ''
    for sid, items in data:
        if not items:
            continue
        tiles = [ptile(P, pid, note=note, who=who) for pid, note, who in items]
        out += f'<div style="display: flex; flex-direction: column; gap: 8px; flex: none">{section_title(P, SEC[sid])}{grid(tiles, cols)}</div>'
    return f'<div style="display: flex; flex-direction: column; gap: {gap}px; flex: none">{out}</div>'


def recent(P, ids=RECENT, cols=3, title='Недавно купленное'):
    return (f'<div style="display: flex; flex-direction: column; gap: 8px; flex: none">{section_title(P, title)}'
            f'{grid([ptile(P, x, bought=True) for x in ids], cols)}</div>')


def list_chips(P, sel='Продукты', n=6, pad=16):
    counts = [(name, n if name == 'Продукты' else c) for name, c in LISTS]
    chips = [chip(P, name + (f' · {c}' if c else ''), name == sel) for name, c in counts]
    chips.append(chip(P, f'<span style="display: flex; margin-left: -4px">{icon("plus", 18, 2.2)}</span>Список'))
    return chip_row(chips, pad)


def add_field(P, value='', focus=False):
    border = f'2px solid {P["kumach"]}' if focus else f'1.5px solid {P["outline"]}'
    v = (f'<span style="color: {P["ink"]}">{value}</span>' if value
         else f'<span style="color: {P["inkMuted"]}">Добавить…</span>')
    caret = f'<span style="width: 2px; height: 22px; background: {P["kumach"]}; margin-left: -9px"></span>' if focus else ''
    return (f'<div style="height: 56px; flex: none; border-radius: 14px; background: {P["tile"]}; border: {border}; box-sizing: border-box; display: flex; '
            f'align-items: center; gap: 10px; padding: 0 16px; font: 400 17px Inter, sans-serif"><span style="color: {P["kumachText"]}; display: flex">'
            f'{icon("plus", 22, 2.2)}</span>{v}{caret}</div>')


def shop_bar(P, going=True, title='Покупки'):
    act = (sec_button(P, 'Иду в магазин', 'bag') if going else '') + icon_button(P, 'sliders', 'Настройки списка')
    return top_bar(P, title, lead=None, actions=f'<div style="display: flex; align-items: center; gap: 4px">{act}</div>')


def snack(P, inner, bottom):
    return (f'<div style="position: absolute; left: 16px; right: 16px; bottom: {bottom}px; min-height: 52px; border-radius: 14px; background: {P["ink"]}; '
            f'color: {P["onInk"]}; font: 500 15px/20px Inter, sans-serif; display: flex; align-items: center; gap: 12px; padding: 10px 16px; box-sizing: border-box; '
            f'box-shadow: 0 6px 20px rgba(0, 0, 0, .2)">{inner}</div>')


def switch(P, on=True):
    track = f'background: {P["kumach"]}; border: 2px solid {P["kumach"]}' if on else f'background: {P["sunken"]}; border: 2px solid {P["outline"]}'
    knob = (f'right: 2px; width: 24px; height: 24px; background: {P["onKumach"]}' if on
            else f'left: 4px; width: 16px; height: 16px; margin-top: 4px; background: {P["outline"]}')
    return (f'<span role="switch" aria-checked="{"true" if on else "false"}" style="position: relative; width: 52px; height: 32px; border-radius: 999px; '
            f'box-sizing: border-box; flex: none; {track}"><span style="position: absolute; top: 2px; {knob}; border-radius: 50%"></span></span>')


def checkbox(P, on=True):
    st = f'background: {P["kumach"]}; color: {P["onKumach"]}' if on else f'border: 2px solid {P["outline"]}'
    return (f'<span role="checkbox" aria-checked="{"true" if on else "false"}" style="width: 24px; height: 24px; border-radius: 8px; box-sizing: border-box; '
            f'{st}; display: flex; align-items: center; justify-content: center; flex: none; margin-right: 12px">{icon("check", 18, 2.6) if on else ""}</span>')


def keyboard(P):
    key = (f'flex: 1; max-width: 36px; height: 44px; border-radius: 8px; background: {P["tile"]}; color: {P["ink"]}; font: 400 19px Inter, sans-serif; '
           f'display: flex; align-items: center; justify-content: center')
    rows = ''.join('<div style="display: flex; gap: 4px; justify-content: center">' + ''.join(f'<span style="{key}">{c}</span>' for c in r) + '</div>'
                   for r in ['йцукенгшщзх', 'фывапролджэ', 'ячсмитьбю'])
    wide = key.replace('flex: 1; max-width: 36px', 'flex: none; width: 72px').replace('400 19px', '500 15px')
    last = (f'<div style="display: flex; gap: 4px; justify-content: center"><span style="{wide}">123</span>'
            f'<span style="{key.replace("flex: 1; max-width: 36px", "flex: 1")}"></span><span style="{wide}; background: {P["kumach"]}; color: {P["onKumach"]}">Готово</span></div>')
    return f'<div aria-hidden="true" style="flex: none; background: {P["sunken"]}; padding: 8px 6px; display: flex; flex-direction: column; gap: 8px">{rows}{last}</div>'


def suggestion(P, pid, title, sub, note=''):
    lead = (f'<div style="width: 48px; height: 48px; border-radius: 14px; background: {P["kumach"]}; color: {P["onKumach"]}; display: flex; align-items: center; '
            f'justify-content: center; flex: none">' + (icon('p_' + pid, 26, 1.8) if pid else f'<span style="{UNB}; font-weight: 700; font-size: 20px">{title[0]}</span>')
            + '</div>')
    t = f'<span style="display: inline-flex; align-items: center; gap: 8px">{title}{tag(P, note, "blush") if note else ""}</span>'
    return row(P, lead, t, sub, f'<span style="color: {P["kumachText"]}; display: flex; padding: 12px">{icon("plus", 24, 2.2)}</span>', h=64)


TAB_H = 92  # нижние вкладки 72 + полоска жестов 20


def shop_tabs(P, n=6, ios=False):
    """Нижние вкладки; на «Покупках» — сколько нужно купить в «Продуктах»."""
    t = tabs(P, 'Покупки').replace('text-align: center">7</span>', f'text-align: center">{n}</span>')
    return t.replace(gesture(P, bg=P['tile']), gesture(P, True, P['tile'])) if ios else t


# ================================================================== экраны: список
def scr_list(P):
    inner = list_chips(P) + add_field(P) + need(P) + recent(P, RECENT[:6])
    return screen(P, status_bar(P) + shop_bar(P) + body(P, inner) + shop_tabs(P))


def scr_add(P):
    rows = [suggestion(P, 'milk', 'Молоко', 'Молочное', '2'),
            suggestion(P, None, 'Молоко овсяное', 'Ваш товар · Молочное'),
            suggestion(P, 'canned', 'Сгущённое молоко', 'Бакалея')]
    inner = list_chips(P) + add_field(P, 'молоко 2', True) + group(P, rows)
    return screen(P, status_bar(P) + shop_bar(P) + body(P, inner) + keyboard(P) + gesture(P, bg=P['sunken']))


def scr_custom(P):
    bg = status_bar(P) + shop_bar(P) + body(P, list_chips(P) + add_field(P, 'соус гриль', True)
                                            + group(P, [suggestion(P, None, 'Соус гриль', 'Нет в каталоге — добавить свой')]))
    chips = ''.join(chip(P, ru, sid == 'grocery') for sid, ru in SECTIONS)
    inner = (heading(P, 'Соус гриль') + muted(P, 'Такого товара нет в каталоге. В какой раздел его класть?', 16)
             + f'<div style="display: flex; flex-wrap: wrap; gap: 8px">{chips}</div>'
             + muted(P, 'Раздел запомним: в следующий раз «Соус гриль» сразу встанет в «Бакалею».', 15)
             + main_button(P, 'Добавить', full=True))
    return screen(P, sheet(P, bg, inner))


def item_form(P, photo_w=104):
    stepper = (f'<div style="display: flex; align-items: center; gap: 4px">'
               f'<button aria-label="Меньше" style="width: 48px; height: 48px; border-radius: 999px; border: none; background: {P["sunken"]}; color: {P["ink"]}; '
               f'display: flex; align-items: center; justify-content: center; padding: 0">{icon("minus", 22, 2.2)}</button>'
               f'<span style="min-width: 44px; text-align: center; font: 600 18px Inter, sans-serif">1</span>'
               f'<button aria-label="Больше" style="width: 48px; height: 48px; border-radius: 999px; border: none; background: {P["sunken"]}; color: {P["ink"]}; '
               f'display: flex; align-items: center; justify-content: center; padding: 0">{icon("plus", 22, 2.2)}</button></div>')

    def who(color, letter, name, sel):
        bg, fg = (P['ink'], P['onInk']) if sel else (P['sunken'], P['ink'])
        return (f'<button style="height: 40px; padding: 0 14px 0 6px; border-radius: 999px; border: none; background: {bg}; color: {fg}; '
                f'font: 500 15px Inter, sans-serif; display: inline-flex; align-items: center; gap: 8px; flex: none">{avatar(color, letter, 28)}{name}</button>')
    whos = who(ANYA, 'А', 'Аня', True) + who(PASHA, 'П', 'Паша', False) + who(TEMA, 'Т', 'Тёма', False)
    return (field(P, 'Уточнение', 'вот такой, 300 г')
            + f'<div style="display: flex; align-items: center; justify-content: space-between">{label(P, "Сколько")}{stepper}</div>'
            + f'<div style="display: flex; flex-direction: column; gap: 8px">{label(P, "Кто просил")}<div style="display: flex; gap: 8px">{whos}</div></div>'
            + f'<div style="display: flex; align-items: center; gap: 12px">{photo("cheese", photo_w, 72, 14, "Фото: вот такой сыр")}'
            + f'<div style="display: flex; flex-direction: column">{muted(P, "Фото — «вот такой»", 15)}'
            + f'<div style="margin-left: -12px">{text_button(P, "Переснять", "camera")}</div></div></div>')


def scr_item(P):
    bg = status_bar(P) + shop_bar(P) + body(P, list_chips(P) + add_field(P) + need(P)) + tabs(P, 'Покупки')
    inner = (card_head(P, ktile(P, 'cheese'), 'Сыр', 'Молочное · добавил Паша вчера')
             + item_form(P)
             + f'<div style="display: flex; justify-content: space-between; align-items: center"><div style="margin-left: -12px">'
             f'{text_button(P, "Удалить", "trash")}</div>{main_button(P, "Готово")}</div>')
    return screen(P, sheet(P, bg, inner))


def scr_empty(P):
    inner = (list_chips(P, 'Аптека') + add_field(P)
             + hero(P, 'p_pills', 'В «Аптеке» пусто', 'Добавьте, что нужно купить, — семья увидит сразу.')
             + recent(P, ['plaster', 'pills']))
    return screen(P, status_bar(P) + shop_bar(P, going=False) + body(P, inner) + shop_tabs(P))


# ================================================================== экраны: в магазине и настройки
def scr_going(P):
    data = [('veg', [('tomato', '', P_), ('cucumber', '', P_)]),
            ('dairy', [('milk', '3,2 %', A_), ('cottage', '2 шт', A_), ('eggs', '10 шт', P_), ('sour_cream', '15 %', A_)]),
            ('bread', [('baton', '', A_)])]
    pl = plashka(P, 'bag', 'Семья знает, что вы в магазине: «Паша идёт в магазин — добавьте, что нужно». Экран не гаснет, пока список открыт.')
    inner = list_chips(P, n=7) + pl + need(P, data) + recent(P, ['banana'] + RECENT[:2])
    s = snack(P, f'{avatar(ANYA, "А", 28)}<span>Аня добавила: сметана, 15 %</span>', TAB_H + 12)
    return screen(P, status_bar(P) + shop_bar(P, going=False) + body(P, inner) + s + shop_tabs(P, 7))


def scr_offline(P):
    data = [('veg', [('tomato', '', P_), ('cucumber', '', P_)]),
            ('dairy', [('cottage', '2 шт', A_), ('eggs', '10 шт', P_)]),
            ('bread', [('baton', '', A_)])]
    pl = plashka(P, 'cloudoff', 'Нет связи. Отмечайте как обычно — отправим, когда появится сеть.')
    inner = list_chips(P, n=5) + pl + need(P, data) + recent(P, ['milk', 'banana'] + RECENT[:4])
    return screen(P, status_bar(P) + shop_bar(P, going=False) + body(P, inner) + shop_tabs(P, 5))


def member_row(P, color, letter, name, on=True, sub=''):
    return row(P, avatar(color, letter), name, sub, checkbox(P, on), h=64)


def scr_new_list(P):
    bg = status_bar(P) + shop_bar(P) + body(P, list_chips(P) + add_field(P) + need(P)) + tabs(P, 'Покупки')
    icons = ''.join(
        f'<span aria-label="{lab}" style="width: 48px; height: 48px; border-radius: 16px; display: flex; align-items: center; justify-content: center; flex: none; '
        + (f'background: {P["kumach"]}; color: {P["onKumach"]}' if ic == 'leaf' else f'background: {P["sunken"]}; color: {P["ink"]}')
        + f'">{icon(ic, 24, 1.9)}</span>'
        for ic, lab in [('cart', 'Корзина'), ('home', 'Дом'), ('cross', 'Аптека'), ('leaf', 'Дача'), ('suitcase', 'Поездка'), ('gift', 'Праздник')])
    inner = (heading(P, 'Новый список') + field(P, 'Название', 'Дача')
             + f'<div style="display: flex; flex-direction: column; gap: 8px">{label(P, "Значок")}<div style="display: flex; gap: 8px">{icons}</div></div>'
             + f'<div style="display: flex; flex-direction: column; gap: 8px">{label(P, "Кто видит")}'
             + group(P, [member_row(P, PASHA, 'П', 'Паша (вы)'), member_row(P, ANYA, 'А', 'Аня'), member_row(P, TEMA, 'Т', 'Тёма')])
             + muted(P, 'Бабушка Нина — родственник: видит только подарки.') + '</div>'
             + main_button(P, 'Создать список', full=True))
    return screen(P, sheet(P, bg, inner))


def scr_settings(P):
    g1 = group(P, [row(P, icon_tile(P, 'cart', 'blush', 40), 'Название', 'Продукты', h=64),
                   row(P, icon_tile(P, 'people', 'blush', 40), 'Кто видит', 'Паша, Аня, Тёма', h=64),
                   row(P, icon_tile(P, 'grip', 'blush', 40), 'Порядок разделов', 'Хлеб, овощи и фрукты, молочное…', h=64)])
    g2 = group(P, [row(P, icon_tile(P, 'phone', 'sunken', 40), 'Экран не гаснет', 'Пока список открыт', switch(P, True), h=64),
                   row(P, icon_tile(P, 'user', 'sunken', 40), 'Точки «кто добавил»', 'Цвет человека на плитке', switch(P, True), h=64)])
    inner = g1 + g2 + f'<div style="margin-left: -4px">{text_button(P, "Удалить список", "trash")}</div>'
    return screen(P, status_bar(P) + top_bar(P, 'Список «Продукты»') + body(P, inner, gap=16) + tabs(P, 'Покупки'))


ORDER = ['bread', 'veg', 'dairy', 'meat', 'grocery', 'drinks', 'chemistry', 'home', 'pharmacy', 'other']


def scr_order(P):
    rows = []
    for i, sid in enumerate(ORDER):
        lift = i == 1
        r = row(P, icon_tile(P, 'p_' + SEC_ICON[sid], 'sunken', 40), SEC[sid], '', f'<span style="color: {P["inkMuted"]}; display: flex; padding: 12px">{icon("grip", 24, 2)}</span>', h=64)
        if lift:
            r = r.replace('box-sizing: border-box; background:', f'box-sizing: border-box; box-shadow: 0 8px 24px rgba(0, 0, 0, .18); position: relative; background:')
        rows.append(r)
    inner = muted(P, 'Как вы идёте по своему магазину. Плитки в «Продуктах» встанут в том же порядке.', 15) + group(P, rows)
    return screen(P, status_bar(P) + top_bar(P, 'Порядок разделов') + body(P, inner) + tabs(P, 'Покупки'))


def scr_iphone(P):
    inner = list_chips(P) + add_field(P) + need(P) + recent(P, RECENT[:6])
    return screen(P, status_bar(P, True) + shop_bar(P) + body(P, inner) + shop_tabs(P, ios=True), IW, IH, True)


# ================================================================== уведомления и виджеты
def wallpaper(P):
    g = ('linear-gradient(160deg, #3B2F4A 0%, #1E2433 55%, #14161D 100%)' if P['dark']
         else 'linear-gradient(160deg, #F3D9C4 0%, #E9C6B5 40%, #C9B8D6 100%)')
    return f'<div style="position: absolute; inset: 0; background: {g}"></div>'


def notif(P, title, text, when='сейчас'):
    return (f'<div style="background: {P["tile"]}; border-radius: 22px; padding: 14px 16px; display: flex; flex-direction: column; gap: 6px; flex: none">'
            f'<div style="display: flex; align-items: center; gap: 8px; font: 500 14px Inter, sans-serif; color: {P["inkMuted"]}">'
            f'{app_icon(P, 20).replace("box-shadow: 0 6px 18px rgba(80, 30, 20, .18)", "box-shadow: none")}Семсовет · {when}</div>'
            f'<div style="font: 600 16px/21px Inter, sans-serif; color: {P["ink"]}">{title}</div>'
            f'<div style="font: 400 15px/20px Inter, sans-serif; color: {P["inkMuted"]}">{text}</div></div>')


def scr_notif(P):
    clock = (f'<div style="padding: 24px 8px 8px; color: {P["ink"]}"><div style="font: 300 64px/1 Inter, sans-serif; letter-spacing: -1px">18:40</div>'
             f'<div style="font: 500 16px Inter, sans-serif; margin-top: 8px">пн 07.12</div></div>')
    cards = (notif(P, 'Паша идёт в магазин', 'Добавьте, что нужно, — в «Продукты»')
             + notif(P, 'Паша добавил 2 товара в «Продукты»', 'Батон, яйца', '5 мин')
             + notif(P, 'ДР Тёмы через 14 дней', 'Пора решить подарок', '10:00'))
    shade = f'<div style="position: relative; display: flex; flex-direction: column; height: 100%">{status_bar(P)}{body(P, clock + cards, gap=10, pad="0 12px")}{gesture(P)}</div>'
    tint = 'rgba(20, 16, 12, .55)' if P['dark'] else 'rgba(255, 250, 240, .35)'
    return screen(P, wallpaper(P) + f'<div style="position: absolute; inset: 0; background: {tint}"></div>' + shade)


WIDGET = [('banana', None), ('tomato', None), ('cucumber', None), ('milk', None), ('cottage', None), ('eggs', None)]


def widget(P, cols=3, rows_=2):
    plus = (f'<button aria-label="Добавить в «Продукты»" style="width: 48px; height: 48px; border-radius: 999px; border: none; background: {P["kumach"]}; '
            f'color: {P["onKumach"]}; display: flex; align-items: center; justify-content: center; padding: 0; flex: none">{icon("plus", 24, 2.2)}</button>')
    head = (f'<div style="display: flex; align-items: center; gap: 8px">{heading(P, "Продукты", 18)}'
            f'<span style="font: 600 16px Inter, sans-serif; color: {P["inkMuted"]}">6</span><span style="flex-grow: 1"></span>{plus}</div>')
    tiles = [mtile(P, pid) for pid, _ in WIDGET[:cols * rows_]]
    return (f'<div style="background: {P["tile"]}; border-radius: 28px; padding: 12px 12px 12px 16px; display: flex; flex-direction: column; gap: 10px; '
            f'flex: none; box-shadow: 0 8px 24px rgba(0, 0, 0, .14)">{head}<div style="display: grid; grid-template-columns: repeat({cols}, minmax(0, 1fr)); gap: 8px; '
            f'margin-right: 4px">{"".join(tiles)}</div></div>')


def home_icons(P, n=8, size=56):
    glass = 'rgba(255, 255, 255, .16)' if P['dark'] else 'rgba(255, 255, 255, .55)'
    cells = []
    for i in range(n):
        cells.append(app_icon(P, size) if i == 1 else f'<span style="width: {size}px; height: {size}px; border-radius: {size * 0.28:.0f}px; background: {glass}"></span>')
    return (f'<div style="display: grid; grid-template-columns: repeat(4, {size}px); justify-content: space-between; row-gap: 28px; padding: 0 12px">'
            + ''.join(cells) + '</div>')


def scr_widget(P):
    inner = body(P, widget(P) + '<div style="flex-grow: 1"></div>' + home_icons(P), gap=24, pad='16px 16px 24px')
    return screen(P, wallpaper(P) + f'<div style="position: relative; display: flex; flex-direction: column; height: 100%">{status_bar(P)}{inner}{gesture(P)}</div>')


def scr_widget_ios(P):
    inner = body(P, widget(P) + '<div style="flex-grow: 1"></div>' + home_icons(P, 8, 60), gap=24, pad='12px 16px 24px')
    return screen(P, wallpaper(P) + f'<div style="position: relative; display: flex; flex-direction: column; height: 100%">{status_bar(P, True)}{inner}{gesture(P, True)}</div>',
                  IW, IH, True)


# ================================================================== разложенный Fold
LEFT = 430


def u_shop(P, inner):
    return u_screen(P, inner, 'Покупки').replace('text-align: center">7</span>', 'text-align: center">6</span>')


def u_left(P):
    inner = list_chips(P) + add_field(P) + need(P)
    return (f'<div style="width: {LEFT}px; flex: none; display: flex; flex-direction: column; min-height: 0">{shop_bar(P)}{body(P, inner)}</div>')


def u_right(P, inner):
    return (f'<div style="flex-grow: 1; min-width: 0; display: flex; flex-direction: column; border-left: 1px solid {P["line"]}; background: {P["paper"]}">{inner}</div>')


def u_recent(P):
    inner = (top_bar(P, 'Недавно купленное', lead=None).replace('font-size: 22px', 'font-size: 18px')
             + body(P, muted(P, 'Нажмите — и товар снова в списке.') + grid([ptile(P, x, bought=True) for x in RECENT[:12]], 3)))
    return u_shop(P, u_left(P) + u_right(P, inner))


def u_item(P):
    inner = (top_bar(P, 'Сыр', lead='close')
             + body(P, item_form(P, 88) + '<div style="flex-grow: 1"></div>'
                    + f'<div style="display: flex; justify-content: space-between; align-items: center"><div style="margin-left: -12px">'
                    f'{text_button(P, "Удалить", "trash")}</div>{main_button(P, "Готово")}</div>', gap=16))
    return u_shop(P, u_left(P) + u_right(P, inner))


# ================================================================== набор значков
ICON_TILE, ICON_ROW = 120, 10  # плитка 120 — как три в ряд на телефоне


def icons_panel(P):
    secs = ''
    for sid, ru in SECTIONS:
        items = [p for p in PRODUCTS if p[2] == sid]
        tiles = ''.join(f'<div style="width: {ICON_TILE}px; flex: none">{ptile(P, pid)}</div>' for pid, *_ in items)
        small = ''.join(f'<span title="{n}" style="color: {P["ink"]}; display: flex">{icon("p_" + pid, 24, 1.8)}</span>' for pid, n, *_ in items)
        secs += (f'<div style="display: flex; flex-direction: column; gap: 10px; max-width: {ICON_ROW * (ICON_TILE + 8) - 8}px">'
                 f'<div style="display: flex; align-items: baseline; gap: 12px">{section_title(P, ru).replace("padding: 4px 4px 0", "padding: 0")}'
                 f'<span style="display: flex; gap: 10px">{small}</span></div>'
                 f'<div style="display: flex; flex-wrap: wrap; gap: 8px">{tiles}</div></div>')
    return (f'<div style="background: {P["paper"]}; border-radius: 30px; padding: 28px; display: flex; flex-wrap: wrap; gap: 28px 40px; width: {ICON_ROW * (ICON_TILE + 8) - 8}px; '
            f'box-sizing: content-box; align-content: flex-start; flex: none">{secs}</div>')


# ================================================================== доски
def build(rows_spec):
    light, dark = [], []
    for fn, title, note, w in rows_spec:
        light.append(labeled(title, note, w, fn(L)))
        dark.append(labeled(title, '', w, fn(D)))
    return [('Светлая тема', light), ('Тёмная тема', dark)]


B_LIST = build([
    (scr_list, '1. Продукты', 'Плитки по разделам магазина, три в ряд. Нажатие — куплено, плитка уходит в «Недавно купленное»; нажатие там — снова нужно. Точка — кто добавил.', FW),
    (scr_add, '2. Добавить «молоко 2»', 'Подсказки — из каталога и своей истории. Число после названия — уточнение. Из подсказки — 2 нажатия.', FW),
    (scr_custom, '3. Свой товар', 'Товара нет в каталоге — раздел выбирают один раз, дальше он запомнен.', FW),
    (scr_item, '4. Долгое нажатие на плитку', 'Уточнение, сколько, кто просил, фото «вот такой». Удалить — здесь же.', FW),
    (scr_empty, '5. Пустой список', 'Вместо пустоты — подсказка и «Недавно купленное», откуда всё возвращается одним нажатием.', FW),
])
B_STORE = build([
    (scr_going, '6. Иду в магазин', 'Семья получает «Паша идёт в магазин» (не чаще раза в час). Отметки Ани видны сразу. Экран не гаснет.', FW),
    (scr_offline, '7. Без связи', 'Список открывается и отмечается; всё досылается, когда появится сеть. Двое отметили одно — товар просто куплен.', FW),
    (scr_new_list, '8. Новый список', 'Название, значок и кто видит. По умолчанию — вся семья без родственников.', FW),
    (scr_settings, '9. Настройки списка', 'Кнопка с ползунками в верхней панели. Здесь же «Экран не гаснет» и точки «кто добавил».', FW),
    (scr_order, '10. Порядок разделов', 'Перетаскиванием — под свой магазин. Сверху то, что у входа.', FW),
    (scr_iphone, '11. Продукты на iPhone', 'Те же три плитки в ряд. Длинные названия («Масло растительное») переносятся по словам.', IW),
])
B_NOTIFY = build([
    (scr_notif, '12. Уведомления', 'Телефон Ани. «Иду в магазин» — сразу; «добавил N товаров» — сводкой не чаще раза в 30 минут. Выключаются в «Ещё».', FW),
    (scr_widget, '13. Виджет на Android', '«Продукты»: нажатие по товару отмечает его, «+» открывает добавление.', FW),
    (scr_widget_ios, '14. Виджет на iPhone', 'С iOS 17 товар отмечается прямо в виджете; на iOS 16 нажатие открывает список.', IW),
])
B_UNFOLD = [
    ('', [labeled('15. Продукты, разложенный', 'Слева — что купить, справа — «Недавно купленное». В обеих панелях по три плитки в ряд.', UW, u_recent(L)),
          labeled('15. — тёмная', '&nbsp;', UW, u_recent(D))]),
    ('', [labeled('16. Товар, разложенный', 'Долгое нажатие открывает товар справа, список остаётся на месте.', UW, u_item(L)),
          labeled('16. — тёмная', '&nbsp;', UW, u_item(D))]),
]
B_ICONS = [('', [labeled('Светлая тема', '', ICON_ROW * (ICON_TILE + 8) + 48, icons_panel(L)), labeled('Тёмная тема', '', ICON_ROW * (ICON_TILE + 8) + 48, icons_panel(D))])]

BOARDS = {
    'Shop06List.dc.html': ('Семсовет: покупки — список', 'Покупки: список и добавление',
                           'Как в Bring!: плитки «нужно купить» по разделам магазина, нажатие — куплено, нажатие в «Недавно купленном» — снова нужно. Оформление — своё.', B_LIST),
    'Shop06Store.dc.html': ('Семсовет: покупки — в магазине', 'Покупки: в магазине и настройки списков',
                            'Двое в магазине видят отметки друг друга сразу, без связи всё работает и досылается потом.', B_STORE),
    'Shop06Notify.dc.html': ('Семсовет: покупки — уведомления и виджеты', 'Покупки: уведомления и виджеты',
                             'Уведомления — коротко и редко. Виджет «Продукты» на главном экране телефона: отметить и добавить, не открывая приложение.', B_NOTIFY),
    'Shop06Unfold.dc.html': ('Семсовет: покупки на разложенном Fold', 'Покупки: разложенный Fold 8',
                             'Две панели: что купить — слева, недавно купленное или выбранный товар — справа.', B_UNFOLD),
    'Shop06Icons.dc.html': ('Семсовет: значки товаров', 'Значки товаров: первые 60',
                            'Линейные, сетка 24, линия 1,8 — как значки экранов. На плитке «нужно купить» и мелко, 24 dp. Остальные (до 300) — на шаге 3.2 в том же стиле.', B_ICONS),
}

if __name__ == '__main__':
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.dirname(os.path.abspath(__file__))
    for fn, (title, h1, text, rows) in BOARDS.items():
        w, h = SIZES[fn]
        with open(os.path.join(out, fn), 'w', encoding='utf-8') as fh:
            fh.write(board(title, w, h, h1, text, rows, META))
    print('Доски шага 0.6 записаны в', out)
