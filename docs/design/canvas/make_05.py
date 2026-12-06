"""Доски шага 0.5 для холста: подарки.

Запуск:  python3 -B docs/design/canvas/make_05.py
Пишет Gifts05List, Gifts05Add, Gifts05Empty и Gifts05Unfold (.dc.html) рядом с собой. Компоненты — в mock.py.
Размеры досок (SIZES) измерены в браузере с настоящими шрифтами; если экраны меняются — перемерить.
"""
from mock import *  # noqa: F401,F403
from mock import FW, FH, IW, IH, UW, UH, L, D, UNB, PASHA, TEMA, NINA, ANYA, ICON_LIGHT  # noqa: F401

META = 'Шаг 0.5 · 06.12.2026'
SIZES = {'Gifts05List.dc.html': (2700, 2912), 'Gifts05Add.dc.html': (2528, 2431),
         'Gifts05Empty.dc.html': (3224, 1093), 'Gifts05Unfold.dc.html': (2040, 1840)}

P_, A_, T_, N_ = (PASHA, 'П'), (ANYA, 'А'), (TEMA, 'Т'), (NINA, 'Н')


def body(P, inner, gap=12, pad='4px 16px 16px', clip=True):
    o = 'min-height: 0; overflow: hidden; ' if clip else ''
    return f'<div style="flex-grow: 1; {o}display: flex; flex-direction: column; gap: {gap}px; padding: {pad}">{inner}</div>'


def muted(P, text, size=14, extra=''):
    return f'<div style="font: 400 {size}px/{round(size * 1.43)}px Inter, sans-serif; color: {P["inkMuted"]}{extra}">{text}</div>'


def hero(P, ic, title, text, tone='blush'):
    return (f'<div style="display: flex; flex-direction: column; align-items: center; text-align: center; gap: 12px; padding: 40px 12px 20px">'
            f'{icon_tile(P, ic, tone, 72)}<div style="{UNB}; font-weight: 600; font-size: 18px; line-height: 24px; color: {P["ink"]}">{title}</div>'
            f'<div style="font: 400 16px/23px Inter, sans-serif; color: {P["inkMuted"]}; max-width: 360px">{text}</div></div>')


def num(P, n):
    return f'<span style="font: 700 14px Inter, sans-serif; color: {P["kumachText"]}; flex: none">№{n}</span>'


# ================================================================== данные демо-семьи
ANYA_WISHES = [
    dict(n=1, kind='phones', title='Наушники с шумодавом', price='≈ 12 000 ₽', cat='Техника', votes=[P_, T_, N_], mine=True),
    dict(n=2, kind='plaid', title='Тёплый плед', price='≈ 4 000 ₽', cat='Дом', votes=[T_], book='Паша'),
    dict(n=3, kind='spa', title='Сертификат в спа', price='5 000 ₽', cat='Впечатления', votes=[], pool='Скидываются: 3\u00a0000 из 5\u00a0000\u00a0₽'),
    dict(n=4, kind='book', title='Книга рецептов', price='≈ 1 500 ₽', cat='Книги и хобби', votes=[N_], tag='изменено 05.12'),
    dict(n=None, kind='case', title='Новый чехол для телефона', price='≈ 1 500 ₽', cat='Вещи', votes=[], idea='идея Паши'),
]
MY_WISHES = [
    (1, 'coffee', 'Кофемолка жерновая', '≈ 6 000 ₽ · Дом'),
    (2, 'dice', 'Настольная игра на компанию', '≈ 3 500 ₽ · Книги и хобби'),
    (3, 'cup', 'Термокружка', '≈ 2 000 ₽ · Вещи'),
    (4, 'ticket', 'Билеты на хоккей', 'Впечатления'),
]


# ================================================================== список Ани
def wish_card(P, w, compact=False, sel=False):
    ph = 72 if compact else 88
    top = []
    if w.get('n'):
        top.append(num(P, w['n']))
    if w.get('idea'):
        top.append(tag(P, w['idea'], 'gold'))
    if w.get('tag'):
        top.append(tag(P, w['tag']))
    toprow = f'<div style="display: flex; gap: 8px; align-items: center; flex-wrap: wrap">{"".join(top)}</div>' if top else ''
    meta = muted(P, f'{w["price"]} · {w["cat"]}')
    if w.get('book'):
        bottom = booking_chip(P, w['book'])
    elif w.get('pool'):
        bottom = (f'<span style="display: inline-flex; align-items: center; gap: 6px; font: 500 14px Inter, sans-serif; color: {P["pineText"]}">'
                  f'{icon("coins", 18, 2)}{w["pool"]}</span>')
    else:
        bottom = ''
    vs = voters(P, w['votes']) if w['votes'] else ''
    pill = vote_pill(P, len(w['votes']), w.get('mine', False), None if w['votes'] else '')
    foot = (f'<div style="display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-top: 4px">'
            f'<div style="display: flex; align-items: center; gap: 8px; min-width: 0; flex-wrap: wrap">{vs}{bottom}</div>{pill}</div>')
    bg = P['blush'] if sel else P['tile']
    return (f'<div style="background: {bg}; border-radius: 22px; padding: 12px; display: flex; gap: 12px; flex: none">'
            f'{photo(w["kind"], ph, ph, 16, w["title"])}'
            f'<div style="flex-grow: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px">{toprow}'
            f'<div style="font: 600 17px/22px Inter, sans-serif; color: {P["ink"]}">{w["title"]}</div>{meta}{foot}</div></div>')


def occasion_card(P, compact=False):
    return (f'<div style="background: {P["goldSoft"]}; border-radius: 18px; padding: 12px 14px; display: flex; flex-direction: column; gap: 6px; flex: none">'
            f'<div style="display: flex; gap: 10px; align-items: center; font: 600 16px/22px Inter, sans-serif; color: {P["ink"]}">{icon("party", 20, 2)}День рождения · сб 19.12 · через 13 дней</div>'
            f'<div style="display: flex; gap: 10px; align-items: center; font: 400 15px/22px Inter, sans-serif; color: {P["ink"]}">{icon("eyeoff", 20, 2)}Аня не видит голоса, брони и комментарии</div></div>')


def filters(P, pad=16):
    cats = chip_row([chip(P, 'Все', True), chip(P, 'Техника'), chip(P, 'Дом'), chip(P, 'Впечатления'), chip(P, 'Вещи'), chip(P, 'Книги и хобби')], pad)
    sort = (f'<div style="display: flex; gap: 8px; flex: none">{chip(P, "По порядку Ани", drop=True)}{chip(P, "Любая цена", drop=True)}</div>')
    return cats + sort


def anya_top(P, lead='back'):
    return top_bar(P, 'Аня', lead=lead, actions=f'<div style="padding-right: 4px">{avatar(ANYA, "А", 36)}</div>')


def scr_anya(P):
    cards = ''.join(wish_card(P, w) for w in ANYA_WISHES)
    return screen(P, status_bar(P) + anya_top(P)
                  + body(P, occasion_card(P) + filters(P) + cards, pad='0 16px 96px')
                  + tabs(P, 'Подарки') + fab(P, 'Идея для Ани', 'bulb', 108), FW, ANYA_H)


ANYA_H = 1190


# ================================================================== обзор и свой список
def scr_overview(P):
    mine = card(P, card_head(P, icon_tile(P, 'gift'), 'Мой список', '4 желания · голоса и брони вам не видны', chev(P)))

    def person(c, l, name, line1, line2, mark=False):
        m = (f'<div style="display: flex; align-items: center; gap: 6px; font: 600 14px/20px Inter, sans-serif; color: {P["kumachText"]}">'
             f'<span style="width: 8px; height: 8px; border-radius: 50%; background: {P["kumach"]}"></span>Вы ещё не голосовали</div>') if mark else ''
        return card(P, f'<div style="display: flex; gap: 14px; align-items: center">{avatar(c, l, 56)}'
                       f'<div style="flex-grow: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px">'
                       f'<div style="font: 600 17px/22px Inter, sans-serif; color: {P["ink"]}">{name}</div>{muted(P, line1)}{muted(P, line2)}{m}</div>{chev(P)}</div>')
    people = (person(ANYA, 'А', 'Аня', 'ДР · сб 19.12 · через 13 дней', '5 желаний')
              + person(TEMA, 'Т', 'Тёма', 'Новый год · через 25 дней', '6 желаний', True)
              + person(NINA, 'Н', 'Нина', 'Новый год · через 25 дней', '3 желания'))
    return screen(P, status_bar(P) + top_bar(P, 'Подарки', lead=None)
                  + body(P, mine + section_title(P, 'Списки семьи') + people, pad='0 16px 96px')
                  + tabs(P, 'Подарки') + fab(P, 'Желание', 'plus', 108))


def my_row(P, n, kind, title, sub):
    return (f'<div style="background: {P["tile"]}; border-radius: 22px; padding: 12px 4px 12px 12px; display: flex; gap: 12px; align-items: center; flex: none">'
            f'<span style="{UNB}; font-weight: 700; font-size: 18px; color: {P["kumachText"]}; width: 30px; text-align: center; flex: none">{n}</span>'
            f'{photo(kind, 64, 64, 14, title)}<div style="flex-grow: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px">'
            f'<div style="font: 600 17px/22px Inter, sans-serif; color: {P["ink"]}">{title}</div>{muted(P, sub)}</div>'
            f'<button aria-label="Перетащить, чтобы поменять порядок" style="width: 48px; height: 48px; border: none; background: transparent; color: {P["inkMuted"]}; display: flex; align-items: center; justify-content: center; flex: none; padding: 0">{icon("grip", 24, 2)}</button></div>')


def my_list_body(P):
    rows = ''.join(my_row(P, *w) for w in MY_WISHES)
    return (muted(P, 'Порядок важен: №1 — самое желанное. Потяните за точки справа, чтобы поменять.', 15, '; padding: 0 4px')
            + rows + plashka(P, 'gift', 'Голосов, броней и комментариев здесь нет — даже их числа. Пусть будет сюрприз.'))


def scr_my_list(P):
    return screen(P, status_bar(P) + top_bar(P, 'Мой список')
                  + body(P, my_list_body(P), pad='0 16px 96px') + tabs(P, 'Подарки') + fab(P, 'Желание', 'plus', 108))


# ================================================================== карточка желания
def secret_block(P, comments=True):
    vote = (f'<div style="display: flex; align-items: center; gap: 12px">{voters(P, [P_, T_, N_], 32)}'
            f'<div style="flex-grow: 1; min-width: 0; font: 400 15px/21px Inter, sans-serif; color: {P["ink"]}"><b style="font-weight: 600">3 голоса:</b> вы, Тёма и Нина</div>'
            f'{vote_pill(P, 3, True, "Ваш")}</div>')
    acts = f'<div style="display: flex; gap: 8px; flex-wrap: wrap">{sec_button(P, "Беру на себя", "star")}{sec_button(P, "Скидываемся", "coins")}</div>'
    com = ''
    if comments:
        def c(col, l, name, text, when):
            return (f'<div style="display: flex; gap: 10px; align-items: flex-start">{avatar(col, l, 32)}'
                    f'<div style="display: flex; flex-direction: column; gap: 2px"><div style="font: 600 14px/20px Inter, sans-serif; color: {P["ink"]}">{name} <span style="font-weight: 400; color: {P["inkMuted"]}">· {when}</span></div>'
                    f'<div style="font: 400 16px/23px Inter, sans-serif; color: {P["ink"]}">{text}</div></div></div>')
        inp = (f'<div style="display: flex; align-items: center; gap: 4px; height: 52px; border-radius: 14px; border: 1.5px solid {P["outline"]}; background: {P["tile"]}; padding: 0 4px 0 16px; box-sizing: border-box">'
               f'<span style="flex-grow: 1; font: 400 16px Inter, sans-serif; color: {P["inkMuted"]}">Написать…</span>{icon_button(P, "send", "Отправить", P["kumachText"])}</div>')
        com = (f'<div style="height: 1px; background: {P["line"]}"></div>'
               + c(NINA, 'Н', 'Нина', 'На маркетплейсе скидка до пятницы', 'вчера')
               + c(TEMA, 'Т', 'Тёма', 'Мама говорила, что хочет белые', '2 ч назад') + inp)
    return (f'<div style="border-radius: 22px; overflow: hidden; background: {P["tile"]}; flex: none">'
            f'<div style="background: {P["goldSoft"]}; padding: 12px 16px; display: flex; gap: 10px; align-items: center; font: 600 16px Inter, sans-serif; color: {P["ink"]}">{icon("eyeoff", 20, 2)}Тайно от Ани</div>'
            f'<div style="padding: 16px; display: flex; flex-direction: column; gap: 14px">{vote}{acts}'
            f'{muted(P, "«Куплено» появится у того, кто взял подарок на себя.")}{com}</div></div>')


def wish_head(P):
    price = f'<div style="{UNB}; font-weight: 700; font-size: 22px; line-height: 28px; color: {P["ink"]}">≈ 12 000 ₽</div>'
    return (f'<div style="display: flex; flex-direction: column; gap: 4px">'
            f'<div style="display: flex; gap: 8px; align-items: center">{num(P, 1)}{muted(P, "в списке Ани · Техника")}</div>'
            f'<div style="font: 600 20px/26px Inter, sans-serif; color: {P["ink"]}">Наушники с шумодавом</div>{price}</div>')


def wish_info(P):
    note = (f'<div style="background: {P["sunken"]}; border-radius: 16px; padding: 12px 14px; font: 400 16px/23px Inter, sans-serif; color: {P["ink"]}">'
            f'<b style="font-weight: 600">Аня:</b> серые или чёрные, с чехлом. Можно любые из этих двух.</div>')
    link = group(P, [row(P, icon_tile(P, 'link', 'sunken', 40), 'Открыть в магазине', 'ozon.ru · и ещё 1 ссылка', h=64)])
    return wish_head(P) + note + link


def dots(n, active, color, idle):
    return ''.join(f'<span style="width: {18 if i == active else 8}px; height: 8px; border-radius: 4px; background: {color if i == active else idle}"></span>' for i in range(n))


def scr_wish(P):
    gallery = (f'<div style="position: relative; flex: none">{photo("phones", "100%", 300, 0, "Наушники с шумодавом")}'
               f'<div style="position: absolute; left: 8px; top: 4px"><button aria-label="Назад" style="width: 48px; height: 48px; border-radius: 50%; border: none; background: {P["tile"]}; color: {P["ink"]}; display: flex; align-items: center; justify-content: center; padding: 0">{icon("back", 24, 2)}</button></div>'
               f'<div style="position: absolute; left: 0; right: 0; bottom: 12px; display: flex; gap: 6px; justify-content: center">{dots(3, 0, "#FFFFFF", "rgba(255,255,255,.55)")}</div></div>')
    return screen(P, status_bar(P) + gallery
                  + body(P, wish_info(P) + secret_block(P), gap=14, pad='16px 16px 16px', clip=False)
                  + tabs(P, 'Подарки'), FW, WISH_H)


WISH_H = 1120


# ================================================================== тайная идея
def scr_idea(P):
    inner = (f'<div style="font: 600 20px/26px Inter, sans-serif; color: {P["ink"]}">Идея для Ани</div>'
             + plashka(P, 'eyeoff', 'Аня эту идею не увидит. Остальные — как обычное желание с пометкой «идея Паши»: голосуют и бронируют так же.')
             + field(P, 'Что подарить', 'Новый чехол для телефона', state='focus')
             + f'<div style="display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.4fr); gap: 12px">{field(P, "Цена", "1 500", suffix="₽")}{field(P, "Почему", "Старый треснул")}</div>'
             + main_button(P, 'Добавить идею', full=True))
    return screen(P, sheet(P, status_bar(P) + anya_top(P) + body(P, occasion_card(P) + filters(P) + wish_card(P, ANYA_WISHES[0]), pad='0 16px') + tabs(P, 'Подарки'), inner))


# ================================================================== добавить
def link_preview(P):
    return (f'<div style="display: flex; gap: 12px; align-items: center; background: {P["pineSoft"]}; border-radius: 16px; padding: 10px 12px">'
            f'<span style="color: {P["pineText"]}; display: flex">{icon("check", 22, 2.4)}</span>'
            f'<div style="font: 400 15px/21px Inter, sans-serif; color: {P["ink"]}">Название и картинку подтянули из магазина</div></div>')


def photos_row(P, size=72):
    add = (f'<button style="width: {size}px; height: {size}px; border-radius: 16px; border: 2px dashed {P["outline"]}; background: transparent; color: {P["ink"]}; '
           f'display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 2px; font: 500 14px Inter, sans-serif; flex: none; box-sizing: border-box">{icon("camera", 24, 1.9)}Фото</button>')
    return (f'<div style="display: flex; flex-direction: column; gap: 6px"><div style="font-size: 14px; font-weight: 500; color: {P["inkMuted"]}">Фото и скриншоты · до 5</div>'
            f'<div style="display: flex; gap: 8px">{photo("coffee", size, size, 16, "Кофемолка")}{add}</div></div>')


def cats(P, sel='Дом'):
    names = ['Вещи', 'Техника', 'Впечатления', 'Красота и уход', 'Дом', 'Книги и хобби', 'Сертификат', 'Другое']
    return (f'<div style="display: flex; flex-direction: column; gap: 6px"><div style="font-size: 14px; font-weight: 500; color: {P["inkMuted"]}">Категория</div>'
            f'<div style="display: flex; gap: 8px; flex-wrap: wrap">{"".join(chip(P, n, n == sel) for n in names)}</div></div>')


def add_form(P):
    return (field(P, 'Ссылка', 'ozon.ru/product/kofemolka-…', lead='link') + link_preview(P) + photos_row(P)
            + field(P, 'Название', 'Кофемолка жерновая')
            + field(P, 'Цена, примерно', '6 000', suffix='₽', helper='Можно вилкой: «10–15 тыс.»')
            + cats(P) + field(P, 'Заметка', placeholder='Размер, цвет, «любой из этих двух»'))


ADD_H = 960


def scr_add(P):
    return screen(P, status_bar(P) + top_bar(P, 'Новое желание', lead='close')
                  + body(P, add_form(P), gap=16, pad='8px 24px 16px', clip=False)
                  + f'<div style="flex: none; padding: 12px 24px 16px; background: {P["paper"]}; border-top: 1px solid {P["line"]}">{main_button(P, "Сохранить", full=True)}</div>'
                  + gesture(P), FW, ADD_H)


# ================================================================== «Поделиться» из магазина
def store_page(P):
    """Страница товара в каком-то магазине — нейтральная, без чужого фирменного стиля."""
    g1, g2, g3 = ('#ECECEC', '#D9D9D9', '#8A8A8A') if not P['dark'] else ('#2B2B2B', '#3A3A3A', '#9A9A9A')
    bg = '#FFFFFF' if not P['dark'] else '#141414'
    ink = '#1A1A1A' if not P['dark'] else '#EDEDED'
    return (f'<div style="position: absolute; inset: 0; background: {bg}; display: flex; flex-direction: column">'
            f'{status_bar(dict(P, ink=ink))}'
            f'<div style="height: 56px; display: flex; align-items: center; gap: 12px; padding: 0 16px"><span style="width: 24px; height: 24px; color: {ink}">{icon("back", 24, 2)}</span>'
            f'<span style="flex-grow: 1; height: 36px; border-radius: 10px; background: {g1}"></span></div>'
            f'<div style="margin: 8px 16px; height: 300px; border-radius: 16px; overflow: hidden">{photo("coffee", "100%", 300, 16, "Кофемолка")}</div>'
            f'<div style="padding: 8px 16px; display: flex; flex-direction: column; gap: 10px">'
            f'<div style="font: 700 24px Inter, sans-serif; color: {ink}">5 990 ₽</div>'
            f'<div style="font: 400 17px/24px Inter, sans-serif; color: {ink}">Кофемолка жерновая, 15 степеней помола</div>'
            f'<div style="width: 60%; height: 14px; border-radius: 7px; background: {g2}"></div>'
            f'<div style="width: 40%; height: 14px; border-radius: 7px; background: {g2}"></div>'
            f'<div style="margin-top: 8px; height: 52px; border-radius: 12px; background: {g3}"></div></div></div>')


def scr_share_system(P):
    """Системное окно «Поделиться» Android — нарисовано условно."""
    sbg = '#F3F3F3' if not P['dark'] else '#232323'
    ink = '#1A1A1A' if not P['dark'] else '#EDEDED'
    sub = '#5E5E5E' if not P['dark'] else '#B0B0B0'
    circ = '#DADADA' if not P['dark'] else '#3C3C3C'

    def app(label, inner, hi=False):
        ring = f'box-shadow: 0 0 0 3px {P["kumach"]}; ' if hi else ''
        return (f'<div style="display: flex; flex-direction: column; align-items: center; gap: 8px; width: 88px">'
                f'<div style="width: 60px; height: 60px; border-radius: 18px; {ring}display: flex; align-items: center; justify-content: center; background: {circ}; color: {ink}; overflow: hidden">{inner}</div>'
                f'<div style="font: 500 14px/18px Inter, sans-serif; color: {ink}; text-align: center">{label}</div></div>')
    ours = f'<img src="{ICON_LIGHT}" alt="" style="width: 60px; height: 60px">'
    apps = (app('Семсовет<br>в мой список', ours, True) + app('Сообщения', icon('send', 26, 1.9)) + app('Почта', icon('mail', 26, 1.9)) + app('Копировать', icon('copy', 26, 1.9)))
    sheet_html = (f'<div style="position: absolute; inset: 0; background: rgba(0,0,0,.4)"></div>'
                  f'<div style="position: absolute; left: 0; right: 0; bottom: 0; background: {sbg}; border-radius: 28px 28px 0 0; padding: 12px 20px 0; display: flex; flex-direction: column; gap: 18px">'
                  f'<div style="width: 32px; height: 4px; border-radius: 2px; background: {sub}; align-self: center; opacity: .6"></div>'
                  f'<div style="display: flex; gap: 12px; align-items: center">{photo("coffee", 48, 48, 10, "")}'
                  f'<div style="display: flex; flex-direction: column; min-width: 0"><span style="font: 600 16px/22px Inter, sans-serif; color: {ink}">Кофемолка жерновая, 15 степеней…</span>'
                  f'<span style="font: 400 14px/20px Inter, sans-serif; color: {sub}">ozon.ru</span></div></div>'
                  f'<div style="font: 600 15px Inter, sans-serif; color: {sub}">Поделиться</div>'
                  f'<div style="display: flex; justify-content: space-between">{apps}</div>'
                  f'<div style="height: 24px"></div>{gesture(dict(P, ink=ink))}</div>')
    return screen(P, store_page(P) + sheet_html)


def scr_share_ours(P):
    pv = (f'<div style="display: flex; gap: 14px; align-items: center; background: {P["sunken"]}; border-radius: 18px; padding: 12px">'
          f'{photo("coffee", 80, 80, 14, "Кофемолка")}<div style="display: flex; flex-direction: column; gap: 2px; min-width: 0">'
          f'<div style="font: 600 17px/22px Inter, sans-serif; color: {P["ink"]}">Кофемолка жерновая</div>{muted(P, "≈ 6 000 ₽ · ozon.ru")}</div></div>')
    inner = (f'<div style="display: flex; justify-content: space-between; align-items: center"><div style="font: 600 20px/26px Inter, sans-serif; color: {P["ink"]}">В мой список</div>'
             f'{tag(P, "№5", "blush")}</div>{pv}'
             f'{chip_row([chip(P, "Дом", True), chip(P, "Техника"), chip(P, "Вещи"), chip(P, "Другое")], 24)}'
             f'{main_button(P, "Сохранить", full=True)}'
             f'<div style="display: flex; justify-content: center; margin-top: -8px">{text_button(P, "Дописать подробнее")}</div>')
    return screen(P, sheet(P, store_page(P), inner))


# ================================================================== телефон Тёмы
KID = [('brick', 'Конструктор'), ('scooter', 'Самокат'), ('dino', 'Динозавр'), ('robot', ''), ('palette', 'Краски')]


def scr_kid_list(P):
    tiles = ''.join(
        f'<div style="display: flex; flex-direction: column; gap: 8px">{photo(k, "100%", 160, 22, t or "Фото без названия")}'
        + (f'<div style="font: 600 18px/24px Inter, sans-serif; color: {P["ink"]}; text-align: center">{t}</div>' if t else
           f'<div style="display: flex; justify-content: center">{tag(P, "Новое", "blush")}</div>')
        + '</div>' for k, t in KID)
    head = (f'<div style="display: flex; justify-content: space-between; align-items: center; padding: 8px 4px 4px">'
            f'<h1 style="margin: 0; {UNB}; font-weight: 700; font-size: 26px; line-height: 32px; color: {P["ink"]}">Мои желания</h1>{avatar(TEMA, "Т", 44)}</div>')
    grid = f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px 12px">{tiles}</div>'
    big = (f'<div style="position: absolute; left: 16px; right: 16px; bottom: 132px; display: flex; justify-content: center">'
           f'<button style="height: 64px; padding: 0 28px; border-radius: 999px; border: none; background: {P["kumach"]}; color: {P["onKumach"]}; font: 700 18px Inter, sans-serif; '
           f'display: inline-flex; align-items: center; gap: 10px; box-shadow: 0 4px 14px rgba(120, 30, 20, .25)">{icon("camera", 26, 2.2)}Сфотографировать</button></div>')
    t = tabs(P, 'Подарки', badge=False).replace(gesture(P, bg=P['tile']), gesture(P, True, P['tile']))
    return screen(P, status_bar(P, True) + body(P, head + grid, gap=12, pad='0 16px') + t + big, IW, IH, True)


def scr_kid_camera(P):
    cam = 'background: radial-gradient(110% 70% at 50% 40%, #8a7a66 0%, #4a4036 50%, #1d1a16 100%)'
    W = {'ink': '#FFFFFF', 'dark': True}
    toy = f'<div style="width: 220px; height: 220px; border-radius: 40px; background: rgba(255,255,255,.12); display: flex; align-items: center; justify-content: center; color: #F6E3B0">{icon("robot", 150, 1.4)}</div>'
    return screen(P, f'<div style="position: absolute; inset: 0; {cam}"></div>'
                     f'<div style="position: relative; display: flex; flex-direction: column; height: 100%">{status_bar(W, True)}'
                     f'<div style="height: 56px; display: flex; align-items: center; padding: 0 8px">{icon_button(P, "close", "Закрыть", "#FFFFFF")}</div>'
                     f'<div style="{UNB}; font-weight: 700; font-size: 22px; line-height: 28px; color: #FFFFFF; text-align: center; padding: 0 24px">Сфотографируй,<br>что хочешь</div>'
                     f'<div style="flex-grow: 1; display: flex; align-items: center; justify-content: center">{toy}</div>'
                     f'<div style="display: flex; flex-direction: column; align-items: center; gap: 12px; padding-bottom: 16px">'
                     f'<button aria-label="Сфотографировать" style="width: 84px; height: 84px; border-radius: 50%; border: 5px solid #FFFFFF; background: rgba(255,255,255,.25); padding: 0; display: flex; align-items: center; justify-content: center">'
                     f'<span style="width: 62px; height: 62px; border-radius: 50%; background: #FFFFFF"></span></button>'
                     f'<div style="background: rgba(0,0,0,.62); border-radius: 18px; padding: 10px 16px; font: 400 16px/23px Inter, sans-serif; color: #FFFFFF; text-align: center; margin: 0 24px">Название не нужно — мама и папа допишут</div></div>'
                     f'{gesture(W, True)}</div>', IW, IH, True)


# ================================================================== пустые и особые
def scr_my_empty(P):
    tip = card(P, card_head(P, icon_tile(P, 'share', 'sunken', 48), 'Быстрее всего — из магазина', 'В магазине нажмите «Поделиться» → «Семсовет». Ссылка, название и картинка встанут сами.'))
    return screen(P, status_bar(P) + top_bar(P, 'Мой список')
                  + body(P, hero(P, 'gift', 'Пока пусто', 'Добавьте, что хотели бы получить. Семья увидит список, а вы не увидите, кто что выбрал.') + tip, pad='0 16px 96px')
                  + tabs(P, 'Подарки') + fab(P, 'Желание', 'plus', 108))


def scr_other_empty(P):
    return screen(P, status_bar(P) + top_bar(P, 'Нина', actions=f'<div style="padding-right: 4px">{avatar(NINA, "Н", 36)}</div>')
                  + body(P, hero(P, 'bulb', 'Нина пока ничего не добавила', 'Можно подсказать ей добавить желания — или предложить свою идею: Нина её не увидит.', 'gold'), pad='0 16px 96px')
                  + tabs(P, 'Подарки') + fab(P, 'Идея для Нины', 'bulb', 108))


def scr_received(P):
    q = card(P, card_head(P, icon_tile(P, 'party', 'pine'), 'Вам подарили «Наушники с шумодавом»?', 'После дня рождения 19.12')
             + f'<div style="display: flex; gap: 8px; align-items: center">{sec_button(P, "Да, получила", "check")}{text_button(P, "Нет")}</div>'
             + muted(P, 'Отметите — желание уйдёт в «Исполнено». Не отметите — уйдёт само через 14 дней.'))
    rows = ''.join(my_row(P, n, k, t, s) for n, k, t, s in [(1, 'plaid', 'Тёплый плед', '≈ 4 000 ₽ · Дом'), (2, 'spa', 'Сертификат в спа', '5 000 ₽ · Впечатления'),
                                                           (3, 'book', 'Книга рецептов', '≈ 1 500 ₽ · Книги и хобби')])
    done = group(P, [row(P, icon_tile(P, 'check', 'pine', 40), 'Исполнено', '3 желания')])
    return screen(P, status_bar(P) + top_bar(P, 'Мой список')
                  + body(P, q + rows + done, pad='0 16px 96px') + tabs(P, 'Подарки') + fab(P, 'Желание', 'plus', 108))


# ================================================================== разложенный Fold
def u_gifts(P):
    left = (f'<div style="width: 400px; flex: none; border-right: 1px solid {P["line"]}; display: flex; flex-direction: column; position: relative">'
            f'{anya_top(P, lead=None)}{body(P, occasion_card(P) + filters(P) + "".join(wish_card(P, w, True, i == 0) for i, w in enumerate(ANYA_WISHES)), pad="0 16px 16px")}'
            f'<div style="position: absolute; right: 16px; bottom: 16px">{main_button(P, "Идея для Ани", "bulb")}</div></div>')
    right = (f'<div style="flex-grow: 1; min-width: 0; overflow: hidden; display: flex; flex-direction: column; gap: 14px; padding: 16px 24px">'
             f'<div style="display: flex; gap: 16px">{photo("phones", 168, 168, 22, "Наушники с шумодавом")}'
             f'<div style="display: flex; flex-direction: column; gap: 10px; min-width: 0">{wish_head(P)}'
             f'{muted(P, "<b>Аня:</b> серые или чёрные, с чехлом", 15)}{text_button(P, "Открыть в магазине", "link").replace("padding: 0 12px", "padding: 0")}</div></div>'
             f'{secret_block(P, comments=False)}</div>')
    return u_screen(P, left + right, 'Подарки')


def u_my(P):
    left = (f'<div style="width: 400px; flex: none; border-right: 1px solid {P["line"]}; display: flex; flex-direction: column">'
            f'{top_bar(P, "Мой список", lead=None)}{body(P, "".join(my_row(P, *w) for w in MY_WISHES), pad="0 16px 16px")}</div>')
    form = (f'<div style="display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 16px 12px">'
            f'<div style="grid-column: 1 / 3">{field(P, "Ссылка", "ozon.ru/product/kofemolka-…", lead="link")}</div>'
            f'{field(P, "Название", "Кофемолка жерновая")}{field(P, "Цена, примерно", "6 000", suffix="₽")}</div>')
    right = (f'<div style="flex-grow: 1; min-width: 0; overflow: hidden; display: flex; flex-direction: column; gap: 14px; padding: 0 24px 16px">'
             f'{top_bar(P, "Новое желание", lead="close").replace("padding: 0 8px 0 4px", "padding: 0")}{form}'
             f'<div style="display: flex; gap: 16px; align-items: flex-end">{photos_row(P, 64)}<div style="flex-grow: 1">{link_preview(P)}</div></div>'
             f'{chip_row([chip(P, n, n == "Дом") for n in ["Вещи", "Техника", "Впечатления", "Дом", "Книги и хобби", "Другое"]], 24)}'
             f'<div style="flex-grow: 1"></div><div style="display: flex; justify-content: flex-end">{main_button(P, "Сохранить")}</div></div>')
    return u_screen(P, left + right, 'Подарки')


# ================================================================== доски
def build(rows_spec):
    light, dark = [], []
    for fn, title, note, w in rows_spec:
        light.append(labeled(title, note, w, fn(L)))
        dark.append(labeled(title, '', w, fn(D)))
    return [('Светлая тема', light), ('Тёмная тема', dark)]


B_LIST = build([
    (scr_overview, '1. Подарки', 'Сначала «Мой список», дальше семья: ближайший повод, число желаний и «вы ещё не голосовали».', FW),
    (scr_my_list, '2. Мой список', '№1 — самое желанное, порядок меняется перетаскиванием. Ни голосов, ни броней, ни их числа.', FW),
    (scr_anya, '3. Список Ани', 'Экран целиком. Повод и «Аня не видит…», фильтры, сортировка. В карточках — голоса, бронь, «скидываемся», идея Паши.', FW),
    (scr_wish, '4. Желание Ани', 'Экран целиком. Фото листаются, заметка Ани, ссылка в магазин; ниже — блок «Тайно от Ани».', FW),
    (scr_idea, '5. Идея для Ани', 'Тайная идея: подарок, которого нет в её списке. Аня её не увидит.', FW),
])
B_ADD = build([
    (scr_add, '6. Новое желание', 'Экран целиком. Вставили ссылку — название и картинка подтянулись. Обязательно только название.', FW),
    (scr_share_system, '7. «Поделиться» в магазине', 'Системное окно Android, нарисовано условно. Первое нажатие — «Семсовет».', FW),
    (scr_share_ours, '8. В мой список', 'Второе нажатие — «Сохранить». Категорию можно выбрать сразу или потом.', FW),
    (scr_kid_list, '9. Желания Тёмы', 'Телефон Тёмы. Крупные картинки, мало слов, большая кнопка «Сфотографировать».', IW),
    (scr_kid_camera, '10. Фото желания', 'Одно фото — и желание в списке. Название допишут взрослые.', IW),
])
B_EMPTY = [('', [
    labeled('11. Мой список пустой', 'Подсказка: проще всего добавлять из магазина.', FW, scr_my_empty(L)),
    labeled('11. Мой список пустой — тёмная', '&nbsp;', FW, scr_my_empty(D)),
    labeled('12. Чужой список пустой', 'Вместо пустоты — «Идея для Нины».', FW, scr_other_empty(L)),
    labeled('12. Чужой список пустой — тёмная', '&nbsp;', FW, scr_other_empty(D)),
    labeled('13. После праздника', 'Телефон Ани 20.12: «Вам подарили?» — и желание уходит в «Исполнено».', FW, scr_received(L)),
    labeled('13. После праздника — тёмная', '&nbsp;', FW, scr_received(D)),
])]
B_UNFOLD = [
    ('', [labeled('14. Список Ани и желание, разложенный', 'Две панели: список слева, выбранное желание справа с блоком «Тайно от Ани».', UW, u_gifts(L)),
          labeled('14. — тёмная', '&nbsp;', UW, u_gifts(D))]),
    ('', [labeled('15. Мой список и новое желание, разложенный', 'Форма открывается справа, список остаётся на месте.', UW, u_my(L)),
          labeled('15. — тёмная', '&nbsp;', UW, u_my(D))]),
]

BOARDS = {
    'Gifts05List.dc.html': ('Семсовет: подарки', 'Подарки: списки и голоса',
                            'Каждый ведёт свой список по важности. Остальные голосуют, бронируют и обсуждают — тот, кому дарят, ничего этого не видит: сервер не отправляет эти записи на его телефон.', B_LIST),
    'Gifts05Add.dc.html': ('Семсовет: добавить желание', 'Подарки: добавить и «Поделиться»',
                           'Желание — по ссылке, из магазина через «Поделиться» в два нажатия или одним фото. Список ребёнка — крупными картинками.', B_ADD),
    'Gifts05Empty.dc.html': ('Семсовет: пустые и особые экраны подарков', 'Подарки: пустые экраны и после праздника',
                             'Пустой экран подсказывает следующий шаг. После повода получатель отмечает «Получено» — или желание уходит в «Исполнено» само через 14 дней.', B_EMPTY),
    'Gifts05Unfold.dc.html': ('Семсовет: подарки на разложенном Fold', 'Подарки: разложенный Fold 8',
                              'Две панели и вкладки столбиком слева. При складывании выбранное желание и прокрутка сохраняются.', B_UNFOLD),
}

if __name__ == '__main__':
    import os
    import sys
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.dirname(os.path.abspath(__file__))
    for fn, (title, h1, text, rows) in BOARDS.items():
        w, h = SIZES[fn]
        with open(os.path.join(out, fn), 'w', encoding='utf-8') as fh:
            fh.write(board(title, w, h, h1, text, rows, META))
    print('Доски шага 0.5 записаны в', out)
