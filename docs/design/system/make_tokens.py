#!/usr/bin/env python3
"""Цвета «Семсовета»: проверка контраста и Color.kt из tokens.json.

Запуск:  python3 docs/design/system/make_tokens.py
Без сторонних библиотек. Если хоть одна пара ниже порога — пишет, какая, и выходит с ошибкой,
ничего не меняя. Иначе пересобирает:
  shared/ui/src/commonMain/kotlin/com/akenory/semsovet/ui/theme/Color.kt
  docs/design/system/contrast.md
Контраст считается по WCAG 2.x: текст — не ниже 4,5 : 1, элементы (кнопка, рамка поля, галочка) — 3 : 1.
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..', '..'))
COLOR_KT = os.path.join(ROOT, 'shared', 'ui', 'src', 'commonMain', 'kotlin',
                        'com', 'akenory', 'semsovet', 'ui', 'theme', 'Color.kt')
CONTRAST_MD = os.path.join(HERE, 'contrast.md')
TEXT_MIN, UI_MIN = 4.5, 3.0


def rgb(h):
    h = h.lstrip('#')
    if len(h) == 8:      # #AARRGGBB
        h = h[2:]
    return [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]


def lum(h):
    def ch(c):
        return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
    r, g, b = (ch(c) for c in rgb(h))
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast(a, b):
    la, lb = lum(a), lum(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)


def kt_color(h):
    h = h.lstrip('#').upper()
    return f'Color(0x{h if len(h) == 8 else "FF" + h})'


def ru(x):
    return f'{x:.2f}'.replace('.', ',')


def main():
    with open(os.path.join(HERE, 'tokens.json'), encoding='utf-8') as fh:
        t = json.load(fh)
    colors = {c['id']: c for c in t['colors']}

    rows, failed = [], []
    for kind, limit in (('text', TEXT_MIN), ('ui', UI_MIN)):
        for fg, bgs in t['checks'][kind]:
            for bg in bgs:
                for theme in ('light', 'dark'):
                    r = contrast(colors[fg][theme], colors[bg][theme])
                    rows.append((kind, theme, fg, bg, r, limit))
                    if r < limit:
                        failed.append(f'{theme}: {fg} на {bg} = {r:.2f} (нужно {limit})')
    for p in t['people']:
        r = contrast(t['peopleText'], p['hex'])
        rows.append(('people', 'both', 'белый', p['ru'], r, TEXT_MIN))
        if r < TEXT_MIN:
            failed.append(f'белый на «{p["ru"]}» = {r:.2f}')

    if failed:
        print('Контраст не проходит:\n  ' + '\n  '.join(failed))
        sys.exit(1)

    write_color_kt(t, colors)
    write_contrast_md(rows, colors)
    worst = min(rows, key=lambda x: x[4] / x[5])
    print(f'Пар проверено: {len(rows)}, все проходят. Ближе всех к порогу: '
          f'{worst[1]} {worst[2]} на {worst[3]} = {worst[4]:.2f} (порог {worst[5]})')


def write_color_kt(t, colors):
    fields = '\n'.join(f'    /** {c["ru"]}: {c["use"][0].lower() + c["use"][1:]} */\n    val {c["id"]}: Color,'
                       for c in t['colors'])

    def inst(theme):
        vals = '\n'.join(f'    {c["id"]} = {kt_color(c[theme])},' for c in t['colors'])
        return f'{vals}\n    isDark = {"true" if theme == "dark" else "false"},'
    people = '\n'.join(f'    {kt_color(p["hex"])}, // {p["ru"]}' for p in t['people'])
    text = f'''// Сгенерировано docs/design/system/make_tokens.py из tokens.json — правки вносить туда.
package com.akenory.semsovet.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Цвета «Семсовета» по ролям, светлая и тёмная тема.
 * Контраст всех пар «текст — фон» не ниже 4,5 : 1 (docs/design/system/contrast.md).
 */
@Immutable
data class SemsovetColors(
{fields}
    val isDark: Boolean,
)

val LightColors = SemsovetColors(
{inst('light')}
)

val DarkColors = SemsovetColors(
{inst('dark')}
)

/** Цвета людей в семье. Инициалы и подписи на них — белым ({kt_color(t['peopleText'])}). */
val PersonColors: List<Color> = listOf(
{people}
)

val OnPersonColor = {kt_color(t['peopleText'])}
'''
    os.makedirs(os.path.dirname(COLOR_KT), exist_ok=True)
    with open(COLOR_KT, 'w', encoding='utf-8') as fh:
        fh.write(text)


def write_contrast_md(rows, colors):
    def name(i):
        return colors[i]['ru'] if i in colors else i
    out = ['# Контраст цветов', '',
           'Сгенерировано `make_tokens.py` из `tokens.json` — руками не править.', '',
           f'Текст — не ниже {ru(TEXT_MIN)} : 1, элементы (кнопка на фоне, рамка поля, галочка) — не ниже {ru(UI_MIN)} : 1.', '']
    for kind, title in (('text', 'Текст на фоне'), ('ui', 'Элементы на фоне')):
        out += [f'## {title}', '', '| Что | На чём | Светлая | Тёмная |', '| --- | --- | --- | --- |']
        pairs = {}
        for k, theme, fg, bg, r, _ in rows:
            if k == kind:
                pairs.setdefault((fg, bg), {})[theme] = r
        for (fg, bg), v in pairs.items():
            out.append(f'| {name(fg)} | {name(bg)} | {ru(v["light"])} | {ru(v["dark"])} |')
        out.append('')
    out += ['## Цвета людей', '', '| Цвет | Белые буквы |', '| --- | --- |']
    out += [f'| {bg} | {ru(r)} |' for k, _, _, bg, r, _ in rows if k == 'people']
    with open(CONTRAST_MD, 'w', encoding='utf-8') as fh:
        fh.write('\n'.join(out) + '\n')


if __name__ == '__main__':
    main()
