"""Доски шага 0.4 для холста: вход, семья, Главная, разложенный Fold.

Запуск:  python3 -B docs/design/canvas/make_04.py
Пишет Login04, Family04, Home04 и Unfold04 (.dc.html) рядом с собой. Компоненты — в mock.py.
Размеры досок (SIZES) измерены в браузере с настоящими шрифтами; если экраны меняются — перемерить.
"""
from mock import *  # noqa: F401,F403
from mock import ROOT, FW, FH, IW, IH, UW, UH, L, D, UNB, PASHA, TEMA, NINA, ANYA, APPLE  # noqa: F401

META = 'Шаг 0.4 · 06.12.2026'
SIZES = {'Login04.dc.html': (2528, 2199), 'Family04.dc.html': (3224, 2015),
         'Home04.dc.html': (2176, 1405), 'Unfold04.dc.html': (2040, 2689)}


# ================================================================== экраны: вход
def login_form(P, ios=False):
    apple = ''
    if ios:
        abg, afg = ('#FFFFFF', '#000000') if P['dark'] else ('#000000', '#FFFFFF')
        apple = (f'<div style="display: flex; align-items: center; gap: 12px; color: {P["inkMuted"]}; font-size: 14px">'
                 f'<span style="flex: 1; height: 1px; background: {P["line"]}"></span>или<span style="flex: 1; height: 1px; background: {P["line"]}"></span></div>'
                 f'<button style="height: 56px; width: 100%; border-radius: 999px; border: none; background: {abg}; color: {afg}; font: 600 17px Inter, sans-serif; '
                 f'display: flex; align-items: center; justify-content: center; gap: 8px">{APPLE}Войти с Apple</button>')
    return (f'{field(P, "Почта", "pasha@example.com", state="focus", lead="mail")}'
            f'{main_button(P, "Получить код", full=True)}{apple}'
            f'<div style="font: 400 14px/20px Inter, sans-serif; color: {P["inkMuted"]}; text-align: center">Пароля нет — пришлём код из 6 цифр</div>')


def scr_login(P, ios=False):
    w, h = (IW, IH) if ios else (FW, FH)
    top = 64 if ios else 76
    return screen(P, status_bar(P, ios)
                  + f'<div style="flex-grow: 1; display: flex; flex-direction: column; padding: {top}px 24px 16px; gap: 16px">'
                    f'<div style="display: flex; flex-direction: column; align-items: center; gap: 18px; text-align: center; margin-bottom: 20px">{app_icon(P, 88)}{wordmark(P, 30)}'
                    f'<div style="font: 400 17px/24px Inter, sans-serif; color: {P["inkMuted"]}; max-width: 300px">Подарки, покупки, меню и документы — для всей семьи</div></div>'
                    f'{login_form(P, ios)}<div style="flex-grow: 1"></div>'
                    f'<div style="display: flex; justify-content: center">{text_button(P, "Войти по QR-коду", "qr")}</div></div>'
                  + gesture(P, ios), w, h, ios)


def scr_code(P):
    cells = ''
    for i, d in enumerate(['4', '8', '1', '', '', '']):
        b = f'2px solid {P["kumach"]}' if i == 3 else f'1.5px solid {P["outline"]}'
        caret = f'<span style="width: 2px; height: 26px; background: {P["kumach"]}"></span>' if i == 3 else ''
        cells += (f'<div style="width: 56px; height: 64px; border-radius: 14px; background: {P["tile"]}; border: {b}; box-sizing: border-box; '
                  f'display: flex; align-items: center; justify-content: center; font: 600 26px Inter, sans-serif; color: {P["ink"]}">{d}{caret}</div>')
    return screen(P, status_bar(P) + top_bar(P, 'Код из письма')
                  + f'<div style="flex-grow: 1; display: flex; flex-direction: column; padding: 16px 24px; gap: 20px">'
                    f'<div style="font: 400 17px/24px Inter, sans-serif; color: {P["ink"]}">Отправили письмо на <b style="font-weight: 600">pasha@example.com</b>. Код действует 10 минут.</div>'
                    f'<div role="group" aria-label="Код из 6 цифр" style="display: flex; gap: 10px; justify-content: space-between">{cells}</div>'
                    f'<div style="font: 400 15px/22px Inter, sans-serif; color: {P["inkMuted"]}">Вход сразу после шестой цифры — кнопку нажимать не нужно.</div>'
                    f'<div style="display: flex; flex-direction: column; align-items: flex-start; gap: 2px; margin-left: -12px">'
                    f'<div style="height: 48px; display: flex; align-items: center; padding: 0 12px; font: 500 16px Inter, sans-serif; color: {P["inkMuted"]}">Отправить снова через 0:42</div>'
                    f'{text_button(P, "Изменить почту")}</div></div>' + keypad(P) + gesture(P, bg=P['sunken']))


def invited_card(P):
    head = card_head(P, icon_tile(P, 'qr', 'sunken', 48), 'Вас пригласили?', 'Откройте ссылку из сообщения ещё раз или отсканируйте QR-код')
    return card(P, head + f'<div style="margin-left: 50px">{text_button(P, "Сканировать QR-код")}</div>', gap=4)


def scr_new_family(P):
    return screen(P, status_bar(P) + top_bar(P, 'Новая семья')
                  + f'<div style="flex-grow: 1; display: flex; flex-direction: column; padding: 16px 24px; gap: 18px">'
                    f'<div style="font: 400 17px/24px Inter, sans-serif; color: {P["ink"]}">Вы будете владельцем семьи. Остальных позовёте приглашением — это займёт минуту.</div>'
                    f'{field(P, "Как вас зовут", "Паша")}{field(P, "Название семьи", "Семья Ивановых", state="focus", helper="Его видят только свои")}'
                    f'{main_button(P, "Создать семью", full=True)}<div style="flex-grow: 1"></div>'
                    f'{invited_card(P)}</div>'
                  + gesture(P))


def scr_child_scan(P):
    corner = 'position: absolute; width: 44px; height: 44px; border: 0 solid #FFFFFF'
    cam = ('background: radial-gradient(120% 80% at 30% 35%, #6b5e50 0%, #3b342d 45%, #1b1815 100%)')
    frame = (f'<div style="position: relative; width: 248px; height: 248px">'
             f'<span style="{corner}; left: 0; top: 0; border-left-width: 5px; border-top-width: 5px; border-top-left-radius: 22px"></span>'
             f'<span style="{corner}; right: 0; top: 0; border-right-width: 5px; border-top-width: 5px; border-top-right-radius: 22px"></span>'
             f'<span style="{corner}; left: 0; bottom: 0; border-left-width: 5px; border-bottom-width: 5px; border-bottom-left-radius: 22px"></span>'
             f'<span style="{corner}; right: 0; bottom: 0; border-right-width: 5px; border-bottom-width: 5px; border-bottom-right-radius: 22px"></span>'
             f'<div style="position: absolute; inset: 40px; opacity: .55">{qr(168, 3)}</div></div>')
    W = {'ink': '#FFFFFF', 'dark': True}
    return screen(P, f'<div style="position: absolute; inset: 0; {cam}"></div>'
                     f'<div style="position: relative; display: flex; flex-direction: column; height: 100%">{status_bar(W, True)}'
                     f'<div style="height: 56px; display: flex; align-items: center; padding: 0 8px">{icon_button(P, "close", "Закрыть", "#FFFFFF")}</div>'
                     f'<div style="flex-grow: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 28px; padding: 0 24px">'
                     f'<div style="{UNB}; font-weight: 700; font-size: 22px; line-height: 28px; color: #FFFFFF; text-align: center">Наведи камеру<br>на QR-код</div>{frame}</div>'
                     f'<div style="margin: 0 16px 16px; background: rgba(0, 0, 0, .62); border-radius: 22px; padding: 16px; display: flex; gap: 14px; align-items: center; color: #FFFFFF">'
                     f'<span style="width: 48px; height: 48px; border-radius: 14px; background: rgba(255, 255, 255, .16); display: flex; align-items: center; justify-content: center; flex: none">{icon("qr", 26, 1.9)}</span><div style="font: 400 16px/23px Inter, sans-serif">Код покажет мама или папа: <b style="font-weight: 600">Семья → Тёма → Войти на его телефоне</b></div></div>'
                     f'{gesture(W, True)}</div>', IW, IH, True)


# ================================================================== экраны: семья
def members(P, sel=None):
    def r(color, letter, name, sub):
        return row(P, avatar(color, letter), name, sub, sel=(sel == name))
    return group(P, [r(PASHA, 'П', 'Паша', 'Вы · взрослый, владелец'), r(ANYA, 'А', 'Аня', 'Взрослый'),
                     r(TEMA, 'Т', 'Тёма', 'Ребёнок · без своего телефона'), r(NINA, 'Н', 'Нина', 'Родственник · только подарки')])


def family_body(P, sel=None):
    invite = group(P, [row(P, icon_tile(P, 'userplus', 'sunken', 40), 'Родственник', 'до вс 13.12',
                           f'<div style="margin-right: -4px">{text_button(P, "Отменить")}</div>')])
    more = group(P, [row(P, icon_tile(P, 'user', 'sunken', 40), 'Добавить без приложения', 'Профиль ведут взрослые'),
                     row(P, icon_tile(P, 'phone', 'sunken', 40), 'Мои телефоны', '2 телефона'),
                     row(P, icon_tile(P, 'sliders', 'sunken', 40), 'Настройки семьи', 'Название, праздники')])
    return (f'<div style="font: 400 15px/22px Inter, sans-serif; color: {P["inkMuted"]}; padding: 0 4px">Семья Ивановых · 4 человека</div>'
            f'{members(P, sel)}{section_title(P, "Ждут ответа")}{invite}{more}')


def scr_family(P):
    return screen(P, status_bar(P) + top_bar(P, 'Семья')
                  + f'<div style="flex-grow: 1; min-height: 0; overflow: hidden; display: flex; flex-direction: column; gap: 12px; padding: 4px 16px 96px">{family_body(P)}</div>'
                  + tabs(P, 'Ещё') + fab(P, 'Пригласить', 'userplus', 108))


def role_option(P, title, sub, sel=False):
    radio = (f'<span style="width: 24px; height: 24px; border-radius: 50%; border: 2px solid {P["kumach"] if sel else P["outline"]}; box-sizing: border-box; display: flex; align-items: center; justify-content: center; flex: none">'
             + (f'<span style="width: 12px; height: 12px; border-radius: 50%; background: {P["kumach"]}"></span>' if sel else '') + '</span>')
    bg = P['blush'] if sel else P['tile']
    bd = f'2px solid {P["kumach"]}' if sel else f'1.5px solid {P["line"]}'
    return (f'<label style="display: flex; gap: 14px; align-items: flex-start; padding: 14px 16px; border-radius: 18px; background: {bg}; border: {bd}; box-sizing: border-box">'
            f'<span style="padding-top: 1px; display: flex">{radio}</span><span style="display: flex; flex-direction: column; gap: 2px">'
            f'<span style="font: 600 17px/22px Inter, sans-serif; color: {P["ink"]}">{title}</span>'
            f'<span style="font: 400 14px/20px Inter, sans-serif; color: {P["ink"] if sel else P["inkMuted"]}">{sub}</span></span></label>')


def family_bg(P):
    return (status_bar(P) + top_bar(P, 'Семья')
            + f'<div style="flex-grow: 1; min-height: 0; overflow: hidden; display: flex; flex-direction: column; gap: 12px; padding: 4px 16px">{family_body(P)}</div>' + tabs(P, 'Ещё'))


def scr_invite_role(P):
    inner = (f'<div style="font: 600 20px/26px Inter, sans-serif; color: {P["ink"]}">Кого пригласить?</div>'
             f'<div style="display: flex; flex-direction: column; gap: 10px">'
             f'{role_option(P, "Взрослый", "Всё: подарки, покупки, меню. Документы — по доступу к папке. Может приглашать.", True)}'
             f'{role_option(P, "Ребёнок", "Подарки, покупки и меню. Войти можно по QR-коду, без почты.")}'
             f'{role_option(P, "Родственник", "Только подарки: свой список и списки семьи.")}</div>'
             f'{main_button(P, "Создать приглашение", full=True)}')
    return screen(P, sheet(P, family_bg(P), inner))


def scr_invite_ready(P):
    link = (f'<div style="display: flex; align-items: center; gap: 8px; height: 56px; border-radius: 14px; background: {P["sunken"]}; padding: 0 4px 0 16px">'
            f'<span style="flex-grow: 1; min-width: 0; font: 500 16px Inter, sans-serif; color: {P["ink"]}; white-space: nowrap; overflow: hidden; text-overflow: ellipsis">semsovet.planovo-app.ru/i/7Q4K-M2</span>'
            f'{icon_button(P, "copy", "Скопировать ссылку")}</div>')
    inner = (f'<div style="display: flex; flex-direction: column; gap: 4px"><div style="font: 600 20px/26px Inter, sans-serif; color: {P["ink"]}">Приглашение для взрослого</div>'
             f'<div style="font: 400 15px/22px Inter, sans-serif; color: {P["inkMuted"]}">Одноразовое, действует до вс 13.12</div></div>'
             f'<div style="display: flex; justify-content: center"><div style="padding: 10px; border-radius: 20px; background: #FFFFFF; border: 1px solid {P["line"]}">{qr(196, 11)}</div></div>'
             f'{link}<div style="font: 400 14px/20px Inter, sans-serif; color: {P["inkMuted"]}">Без приложения ссылка откроет страницу «Скачать Семсовет» — с APK для Android и TestFlight для iPhone.</div>'
             f'{main_button(P, "Поделиться ссылкой", "share", full=True)}')
    return screen(P, sheet(P, family_bg(P), inner))


def sizes_grid(P, cols=2):
    items = [('Одежда', '122–128'), ('Обувь', '31'), ('Джинсы', '122'), ('Рост', '126 см')]
    cells = ''.join(f'<div style="background: {P["sunken"]}; border-radius: 16px; padding: 10px 14px; display: flex; flex-direction: column; gap: 2px">'
                    f'<span style="font: 400 14px/20px Inter, sans-serif; color: {P["inkMuted"]}">{k}</span>'
                    f'<span style="font: 600 18px/24px Inter, sans-serif; color: {P["ink"]}">{v}</span></div>' for k, v in items)
    return f'<div style="display: grid; grid-template-columns: repeat({cols}, minmax(0, 1fr)); gap: 8px">{cells}</div>'


def profile_body(P, cols=2, big=False):
    av = 72 if not big else 88
    head = (f'<div style="display: flex; gap: 16px; align-items: center; padding: 4px 4px 4px">{avatar(TEMA, "Т", av)}'
            f'<div style="display: flex; flex-direction: column; gap: 4px"><div style="{UNB}; font-weight: 700; font-size: 22px; line-height: 28px; color: {P["ink"]}">Тёма</div>'
            f'<div style="font: 400 15px/22px Inter, sans-serif; color: {P["inkMuted"]}">Ребёнок · 7 лет · ДР 14.03</div></div></div>')
    sizes = card(P, f'<div style="display: flex; justify-content: space-between; align-items: baseline; gap: 12px">'
                    f'<div style="font: 600 17px/22px Inter, sans-serif; color: {P["ink"]}">Размеры</div>'
                    f'<div style="font: 400 14px/20px Inter, sans-serif; color: {P["inkMuted"]}">на 05.12.2026</div></div>{sizes_grid(P, cols)}')

    def like(ic, color, k, v):
        return (f'<div style="display: flex; gap: 12px; align-items: flex-start"><span style="color: {color}; display: flex; padding-top: 1px">{icon(ic, 22, 2)}</span>'
                f'<div style="font: 400 16px/23px Inter, sans-serif; color: {P["ink"]}"><b style="font-weight: 600">{k}:</b> {v}</div></div>')
    likes = card(P, like('heart', P['kumachText'], 'Люблю', 'динозавры, лего, рисовать')
                 + like('ban', P['inkMuted'], 'Не дарить', 'шоколад, мягкие игрушки'))
    links = group(P, [row(P, icon_tile(P, 'gift', 'blush', 40), 'Список желаний', '4 желания'),
                      row(P, icon_tile(P, 'qr', 'sunken', 40), 'Войти на его телефоне', 'QR-код для входа без почты')])
    return head + sizes + likes + links


def scr_profile(P):
    return screen(P, status_bar(P) + top_bar(P, '', actions=icon_button(P, 'pencil', 'Изменить профиль'))
                  + f'<div style="flex-grow: 1; min-height: 0; overflow: hidden; display: flex; flex-direction: column; gap: 12px; padding: 0 16px">{profile_body(P)}</div>'
                  + tabs(P, 'Ещё'))


def scr_child_qr(P):
    steps = ''.join(f'<div style="display: flex; gap: 12px; align-items: flex-start"><span style="width: 28px; height: 28px; border-radius: 50%; background: {P["sunken"]}; color: {P["ink"]}; '
                    f'font: 700 15px/28px Inter, sans-serif; text-align: center; flex: none">{i}</span><span style="font: 400 16px/24px Inter, sans-serif; color: {P["ink"]}; padding-top: 2px">{t}</span></div>'
                    for i, t in enumerate(['На телефоне Тёмы откройте Семсовет.', 'Нажмите «Войти по QR-коду».', 'Наведите камеру на этот код.'], 1))
    return screen(P, status_bar(P) + top_bar(P, 'Вход Тёмы')
                  + f'<div style="flex-grow: 1; display: flex; flex-direction: column; gap: 18px; padding: 8px 24px 16px">'
                    f'<div style="display: flex; flex-direction: column; align-items: center; gap: 14px">'
                    f'<div style="padding: 12px; border-radius: 22px; background: #FFFFFF; border: 1px solid {P["line"]}">{qr(236, 5)}</div>'
                    f'<div style="display: flex; gap: 8px; align-items: center; font: 600 16px Inter, sans-serif; color: {P["pineText"]}">{icon("clock", 20, 2)}Код действует ещё 9:41</div></div>'
                    f'<div style="display: flex; flex-direction: column; gap: 12px">{steps}</div>'
                    f'<div style="flex-grow: 1"></div>{plashka(P, "user", "Почта Тёме не нужна. Код одноразовый: войти по нему можно только на одном телефоне.")}</div>'
                  + gesture(P))


def scr_sizes_edit(P):
    return screen(P, status_bar(P) + top_bar(P, 'Размеры Тёмы', lead='close')
                  + f'<div style="flex-grow: 1; display: flex; flex-direction: column; gap: 16px; padding: 8px 24px 16px">'
                    f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px 12px">'
                    f'{field(P, "Одежда", "122–128")}{field(P, "Обувь", "31", state="focus")}{field(P, "Джинсы", "122")}'
                    f'{field(P, "Кольцо", placeholder="Не знаем")}{field(P, "Рост", "126", suffix="см")}</div>'
                    f'{plashka(P, "bell", "Дети растут быстро: напомним обновить размеры через полгода, 05.06.2027.")}'
                    f'<div style="flex-grow: 1"></div>{main_button(P, "Сохранить", full=True)}</div>' + gesture(P))


# ================================================================== экраны: Главная
def home_cards(P):
    shop = card(P, card_head(P, icon_tile(P, 'cart'), 'Продукты — 7', 'Аня добавила 3 сегодня')
                + f'<div style="display: flex; gap: 6px; flex-wrap: wrap">{"".join(mini_chip(P, t) for t in ["Молоко", "Батон", "Яйца", "Сыр", "ещё 3"])}</div>'
                + f'<div>{sec_button(P, "Иду в магазин", "cart")}</div>')
    leader = (f'<div style="display: flex; gap: 12px; align-items: center; background: {P["sunken"]}; border-radius: 16px; padding: 10px 12px">'
              f'<span style="color: {P["ink"]}; display: flex">{icon("phones", 22, 1.9)}</span>'
              f'<div style="flex-grow: 1; min-width: 0; display: flex; flex-direction: column"><span style="font: 400 14px/20px Inter, sans-serif; color: {P["inkMuted"]}">Лидирует</span>'
              f'<span style="font: 600 16px/22px Inter, sans-serif; color: {P["ink"]}">Наушники с шумодавом</span></div>'
              f'<span style="font: 700 15px Inter, sans-serif; color: {P["kumachText"]}; display: flex; align-items: center; gap: 6px; flex: none">{icon("thumb", 18, 2)}3</span></div>')
    gift = card(P, card_head(P, icon_tile(P, 'gift'), 'ДР Ани · через 13 дней', 'сб 19.12 · дарят Паша, Тёма и Нина')
                + leader
                + f'<div style="display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap">'
                  f'<span style="display: flex; gap: 8px; align-items: center; font: 400 14px Inter, sans-serif; color: {P["inkMuted"]}">{icon("eyeoff", 18, 2)}Аня этого не видит</span>'
                  f'{sec_button(P, "Выбрать подарок")}</div>')
    menu = card(P, card_head(P, icon_tile(P, 'menu', 'pine'), 'Ужин: печёночный торт',
                             f'<span style="display: inline-flex; align-items: center; gap: 6px"><span style="width: 10px; height: 10px; border-radius: 50%; background: {PASHA}"></span>хотелка Паши</span>', chev(P)))

    def new_line(color, letter, text, sub, act):
        return (f'<div style="display: flex; gap: 12px; align-items: center">{avatar(color, letter, 32)}'
                f'<div style="flex-grow: 1; min-width: 0; display: flex; flex-direction: column"><span style="font: 500 16px/22px Inter, sans-serif; color: {P["ink"]}">{text}</span>'
                f'<span style="font: 400 14px/20px Inter, sans-serif; color: {P["inkMuted"]}">{sub}</span></div>{act}</div>')
    new = card(P, card_head(P, icon_tile(P, 'sparkle', 'gold'), 'Новое за сутки')
               + new_line(TEMA, 'Т', 'Тёма хочет блинчики', 'хотелка · 2 ч назад', plus_one(P))
               + new_line(NINA, 'Н', 'Нина добавила желание', 'Тёплый плед · вчера', chev(P)))
    dl = card(P, card_head(P, icon_tile(P, 'doc', 'gold'), 'Загранпаспорт Ани', 'истекает через 5 месяцев · 12.05.2027', chev(P)))
    return shop, gift, menu, new, dl


def greeting(P, hello='Добрый вечер, Паша'):
    return (f'<div style="display: flex; justify-content: space-between; align-items: center; gap: 12px; padding: 12px 0 4px">'
            f'<div style="display: flex; flex-direction: column; gap: 2px; min-width: 0"><div style="font: 500 15px/20px Inter, sans-serif; color: {P["inkMuted"]}">вс 06.12</div>'
            f'<h1 style="margin: 0; {UNB}; font-weight: 700; font-size: 26px; line-height: 32px; letter-spacing: -0.3px; color: {P["ink"]}">{hello}</h1></div>'
            f'<button aria-label="Мой профиль" style="width: 48px; height: 48px; border: none; padding: 0; background: transparent; display: flex; align-items: center; justify-content: center">{avatar(PASHA, "П", 40)}</button></div>')


HOME_H = 1064


def scr_home(P):
    cards = ''.join(home_cards(P))
    return screen(P, status_bar(P)
                  + f'<div style="flex-grow: 1; display: flex; flex-direction: column; gap: 12px; padding: 0 16px 16px">{greeting(P)}{cards}</div>'
                  + tabs(P, 'Главная'), FW, HOME_H)


def scr_home_empty(P):
    starters = group(P, [row(P, icon_tile(P, 'userplus', 'blush', 40), 'Пригласить семью', 'Ссылкой или QR-кодом'),
                         row(P, icon_tile(P, 'gift', 'blush', 40), 'Добавить своё желание', 'Чтобы знали, что подарить'),
                         row(P, icon_tile(P, 'cart', 'blush', 40), 'Записать, что купить', 'Список увидят все взрослые')])
    hero = (f'<div style="display: flex; flex-direction: column; align-items: center; text-align: center; gap: 12px; padding: 36px 16px 20px">'
            f'{icon_tile(P, "home", "blush", 72)}<div style="{UNB}; font-weight: 600; font-size: 18px; line-height: 24px; color: {P["ink"]}">Пока тихо</div>'
            f'<div style="font: 400 16px/23px Inter, sans-serif; color: {P["inkMuted"]}; max-width: 340px">Здесь будет главное на сегодня: что купить, ближайший праздник и что на ужин.</div></div>')
    return screen(P, status_bar(P)
                  + f'<div style="flex-grow: 1; display: flex; flex-direction: column; gap: 12px; padding: 0 16px 16px">{greeting(P, "Добрый день, Паша")}{hero}{section_title(P, "С чего начать")}{starters}</div>'
                  + tabs(P, 'Главная', badge=False))


# ================================================================== разложенный Fold
def u_home(P):
    shop, gift, menu, new, dl = home_cards(P)
    return u_screen(P, f'<div style="flex-grow: 1; min-width: 0; padding: 0 24px; display: flex; flex-direction: column; gap: 12px">{greeting(P)}'
                       f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; align-items: start">'
                       f'<div style="display: flex; flex-direction: column; gap: 12px">{gift}{menu}</div>'
                       f'<div style="display: flex; flex-direction: column; gap: 12px">{shop}{new}{dl}</div></div></div>', 'Главная')


def u_family(P):
    left = (f'<div style="position: relative; width: 380px; flex: none; border-right: 1px solid {P["line"]}; display: flex; flex-direction: column">'
            f'{top_bar(P, "Семья", lead=None)}<div style="flex-grow: 1; min-height: 0; overflow: hidden; display: flex; flex-direction: column; gap: 12px; padding: 0 16px 16px">{family_body(P, "Тёма")}</div>'
            f'<div style="position: absolute; right: 16px; bottom: 16px">{main_button(P, "Пригласить", "userplus")}</div></div>')
    right = (f'<div style="flex-grow: 1; min-width: 0; display: flex; flex-direction: column">'
             f'<div style="height: 56px; display: flex; justify-content: flex-end; padding: 0 12px">{icon_button(P, "pencil", "Изменить профиль")}</div>'
             f'<div style="flex-grow: 1; min-height: 0; overflow: hidden; display: flex; flex-direction: column; gap: 12px; padding: 0 24px 16px">{profile_body(P)}</div></div>')
    return u_screen(P, left + right, 'Ещё')


def u_login(P):
    left = (f'<div style="flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 22px; padding: 0 40px; text-align: center">'
            f'{app_icon(P, 120)}{wordmark(P, 38)}<div style="font: 400 18px/26px Inter, sans-serif; color: {P["inkMuted"]}; max-width: 340px">Подарки, покупки, меню и документы — для всей семьи</div></div>')
    right = (f'<div style="flex: 1; display: flex; align-items: center; justify-content: center; padding: 0 40px">'
             f'<div style="width: 100%; max-width: 380px; background: {P["tile"]}; border-radius: 28px; padding: 32px; display: flex; flex-direction: column; gap: 16px">'
             f'<div style="{UNB}; font-weight: 700; font-size: 22px; line-height: 28px; color: {P["ink"]}">Вход</div>{login_form(P)}'
             f'<div style="display: flex; justify-content: center">{text_button(P, "Войти по QR-коду", "qr")}</div></div></div>')
    return u_screen(P, left + right)


# ================================================================== доски
def build(rows_spec):
    light, dark = [], []
    for fn, title, note, w in rows_spec:
        light.append(labeled(title, note, w, fn(L)))
        dark.append(labeled(title, '', w, fn(D)))
    return [('Светлая тема', light), ('Тёмная тема', dark)]


B_LOGIN = build([
    (scr_login, '1. Вход', 'Почта и код, пароля нет. «Войти по QR-коду» — для ребёнка и для приглашения, показанного с экрана.', FW),
    (scr_code, '2. Код из письма', '6 цифр, вход сам после последней. Отправить снова — через минуту.', FW),
    (scr_new_family, '3. Новая семья', 'Если семьи ещё нет. Кого пригласили — попадает сразу в свою семью.', FW),
    (lambda P: scr_login(P, True), '4. Вход на iPhone', 'То же плюс «Войти с Apple» — вопрос автору, нужен ли он (см. PROGRESS).', IW),
    (scr_child_scan, '5. Телефон Тёмы', 'Камера для входа по QR. Крупно и коротко — ребёнку трудно читать.', IW),
])
B_FAMILY = build([
    (scr_family, '6. Семья', '«Ещё → Семья». Владелец — с пометкой. Приглашение, которое ждёт ответа, можно отменить.', FW),
    (scr_invite_role, '7. Пригласить: роль', 'Шторка. Под каждой ролью — коротко, что она даёт.', FW),
    (scr_invite_ready, '8. Приглашение готово', 'QR-код и ссылка, одноразовые, на 7 дней. Главное действие — «Поделиться».', FW),
    (scr_profile, '9. Профиль Тёмы', 'Размеры с датой, «люблю» и «не дарить». Пустое не показываем: кольца нет — нет клетки.', FW),
    (scr_child_qr, '10. Вход Тёмы', 'QR-код на 10 минут. Взрослый показывает, ребёнок сканирует на своём телефоне.', FW),
    (scr_sizes_edit, '11. Размеры Тёмы', 'Правка размеров. У ребёнка — напоминание раз в полгода.', FW),
])
B_HOME = [('', [
    labeled('12. Главная — Паша, светлая', 'Экран целиком, с прокруткой. Карточки идут по ТЗ: покупки, повод, меню, новое, сроки.', FW, scr_home(L)),
    labeled('12. Главная — Паша, тёмная', 'Аня увидит ту же Главную, но без карточки о своём дне рождения.', FW, scr_home(D)),
    labeled('13. Главная — новая семья, светлая', 'Показать пока нечего — вместо карточек три первых шага.', FW, scr_home_empty(L)),
    labeled('13. Главная — новая семья, тёмная', '', FW, scr_home_empty(D)),
])]
B_UNFOLD = [
    ('', [labeled('14. Главная, разложенный', 'Карточки в две колонки. Вкладки — столбиком слева: экран лежит «альбомом», высота дороже ширины.', UW, u_home(L)),
          labeled('14. Главная, разложенный — тёмная', '', UW, u_home(D))]),
    ('', [labeled('15. Семья, разложенный', 'Две панели: список слева, профиль справа. Выбранный человек подсвечен.', UW, u_family(L)),
          labeled('15. Семья, разложенный — тёмная', '', UW, u_family(D))]),
    ('', [labeled('16. Вход, разложенный', 'Знак слева, форма справа.', UW, u_login(L)),
          labeled('16. Вход, разложенный — тёмная', '', UW, u_login(D))]),
]

BOARDS = {
    'Login04.dc.html': ('Семсовет: вход', 'Вход и новая семья',
                        'Почта и код из письма, без пароля. Новая семья — два поля. На iPhone — ещё «Войти с Apple». Ребёнок входит по QR-коду с телефона взрослого. Сложенный Fold 8 — около 476 × 752 dp, iPhone — 390 × 844.', B_LOGIN),
    'Family04.dc.html': ('Семсовет: семья', 'Семья, приглашения, профиль',
                         'Кто в семье и с какой ролью, приглашение ссылкой или QR-кодом, профиль с размерами и вход ребёнка по QR. Тёма пока без своего телефона — его профиль ведут взрослые.', B_FAMILY),
    'Home04.dc.html': ('Семсовет: Главная', 'Главная «Сегодня»',
                       'От двух до пяти карточек — и только если есть что показать. Главной красной кнопки здесь нет: у каждой карточки своё действие, не больше одного-двух.', B_HOME),
    'Unfold04.dc.html': ('Семсовет: разложенный Fold', 'Разложенный Fold 8',
                         'Около 932 × 704 dp, экран 4 : 3 лежит «альбомом». От 600 dp — две панели, вкладки столбиком слева. Прокрутка и выбранный человек сохраняются при складывании.', B_UNFOLD),
}

if __name__ == '__main__':
    import os
    import sys
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.dirname(os.path.abspath(__file__))
    for fn, (title, h1, text, rows) in BOARDS.items():
        w, h = SIZES[fn]
        with open(os.path.join(out, fn), 'w', encoding='utf-8') as fh:
            fh.write(board(title, w, h, h1, text, rows, META))
    print('Доски шага 0.4 записаны в', out)
