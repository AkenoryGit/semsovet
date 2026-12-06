#!/usr/bin/env python3
"""Шрифты «Семсовета»: Unbounded и Inter из Google Fonts, подмножество для приложения.

Запуск:  pip install fonttools && python3 docs/design/system/make_fonts.py

Берёт статические TTF нужных начертаний через Google Fonts API, оставляет
латиницу, кириллицу, цифры, знаки препинания, ₽ и № — и кладёт их туда,
откуда их возьмёт Compose Multiplatform: shared/ui/src/commonMain/composeResources/font.
В Unbounded нет тонких пробелов (U+2009, U+202F), а суммы пишутся «12 000 ₽»
с тонким неразрывным пробелом, — скрипт добавляет их пустыми глифами.
Лицензия обоих шрифтов — SIL OFL 1.1, без зарезервированных названий; тексты лицензий
лежат рядом (fonts/OFL-*.txt) и копируются в composeResources/files/licenses.
"""
import io
import os
import re
import shutil
import urllib.request

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.ttLib.tables._g_l_y_f import Glyph

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..', '..'))
RES = os.path.join(ROOT, 'shared', 'ui', 'src', 'commonMain', 'composeResources')
FONT_DIR = os.path.join(RES, 'font')
LICENSE_DIR = os.path.join(RES, 'files', 'licenses')

# имя файла в composeResources/font → (семейство, вес)
FONTS = {
    'inter_regular': ('Inter', 400),
    'inter_medium': ('Inter', 500),
    'inter_semibold': ('Inter', 600),
    'inter_bold': ('Inter', 700),
    'unbounded_semibold': ('Unbounded', 600),
    'unbounded_bold': ('Unbounded', 700),
    'unbounded_extrabold': ('Unbounded', 800),
}

UNICODES = [
    *range(0x0020, 0x007F),   # латиница, цифры, знаки
    *range(0x00A0, 0x0100),   # неразрывный пробел, «», ×, ·, °, ½
    *range(0x0400, 0x0460),   # кириллица, Ё, украинские и белорусские буквы
    0x0490, 0x0491,           # Ґ ґ
    0x2009, 0x202F,           # тонкий и тонкий неразрывный пробел
    *range(0x2010, 0x2016),   # дефисы и тире
    *range(0x2018, 0x201F),   # кавычки ‘’‚“”„
    0x2022, 0x2026, 0x2039, 0x203A,  # • … ‹ ›
    0x20AC, 0x20BD, 0x2116,   # € ₽ №
    *range(0x2190, 0x2194),   # стрелки
    0x2212, 0x2248, 0x2264, 0x2265,  # − ≈ ≤ ≥
]
FEATURES = ['ccmp', 'locl', 'mark', 'mkmk', 'kern', 'liga', 'calt', 'case', 'tnum', 'pnum', 'lnum']

# простой User-Agent (не браузер) — тогда Google Fonts отдаёт один TTF на начертание, без разбивки по алфавитам
UA = 'curl/8.5.0'


def fetch(url):
    req = urllib.request.Request(url, headers={'User-Agent': UA})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()


def ttf_urls():
    fams = {}
    for fam, w in FONTS.values():
        fams.setdefault(fam, set()).add(w)
    q = '&'.join(f'family={f}:wght@{";".join(str(w) for w in sorted(ws))}' for f, ws in fams.items())
    css = fetch(f'https://fonts.googleapis.com/css2?{q}').decode()
    urls = {}
    for block in re.findall(r'@font-face\s*{([^}]*)}', css):
        fam = re.search(r"font-family:\s*'([^']+)'", block).group(1)
        w = int(re.search(r'font-weight:\s*(\d+)', block).group(1))
        urls[(fam, w)] = re.search(r'url\(([^)]+\.ttf)\)', block).group(1)
    return urls


def add_space(font, cp, name, width):
    """Добавляет пустой глиф-пробел, если его нет в шрифте."""
    cmap = font.getBestCmap()
    if cp in cmap:
        return
    order = font.getGlyphOrder()
    if name not in order:
        font.setGlyphOrder(order + [name])
        g = Glyph()
        g.numberOfContours = 0
        font['glyf'].glyphs[name] = g
        font['hmtx'].metrics[name] = (width, 0)
    for table in font['cmap'].tables:
        if table.isUnicode():
            table.cmap[cp] = name


def build(src_bytes, out_path):
    font = TTFont(io.BytesIO(src_bytes))
    space = font['hmtx'][font.getBestCmap()[0x20]][0]
    add_space(font, 0x2009, 'uni2009', round(space * 0.6))
    add_space(font, 0x202F, 'uni202F', round(space * 0.6))
    opts = subset.Options()
    opts.layout_features = FEATURES
    opts.hinting = False
    opts.name_IDs = ['*']
    opts.notdef_outline = True
    opts.glyph_names = False
    sub = subset.Subsetter(opts)
    sub.populate(unicodes=UNICODES)
    sub.subset(font)
    font.save(out_path)
    return os.path.getsize(out_path)


def main():
    os.makedirs(FONT_DIR, exist_ok=True)
    urls = ttf_urls()
    for name, key in FONTS.items():
        size = build(fetch(urls[key]), os.path.join(FONT_DIR, f'{name}.ttf'))
        print(f'{name}.ttf  {size / 1024:.0f} КБ')
    os.makedirs(LICENSE_DIR, exist_ok=True)
    for lic in ('OFL-Inter.txt', 'OFL-Unbounded.txt'):
        shutil.copy(os.path.join(HERE, 'fonts', lic), os.path.join(LICENSE_DIR, lic))


if __name__ == '__main__':
    main()
