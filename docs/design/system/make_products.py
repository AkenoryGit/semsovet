#!/usr/bin/env python3
"""Значки товаров в коде: ProductIcons.kt из products.py (шаг 3.2).

Запуск:  python3 -B docs/design/system/make_products.py
Без сторонних библиотек. Пересобирает
  shared/ui/src/commonMain/kotlin/com/akenory/semsovet/ui/shop/ProductIcons.kt
Значки — те же контуры `path`, что на досках холста (линия 1,8, сетка 24); Compose собирает их через
`addPathNodes` (`Icons.outline`). Каталог товаров (`core/shop/ShopCatalog.kt`) ссылается на значки по id.
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..', '..'))
OUT = os.path.join(ROOT, 'shared', 'ui', 'src', 'commonMain', 'kotlin',
                   'com', 'akenory', 'semsovet', 'ui', 'shop', 'ProductIcons.kt')
sys.path.insert(0, HERE)
from products import PRODUCTS  # noqa: E402


def kt(s):
    return '"' + s.replace('\\', '\\\\').replace('"', '\\"').replace('$', '\\$') + '"'


def main():
    lines = [
        '// Сгенерировано docs/design/system/make_products.py из products.py — правки вносить туда.',
        'package com.akenory.semsovet.ui.shop',
        '',
        'import androidx.compose.ui.graphics.vector.ImageVector',
        'import com.akenory.semsovet.ui.components.Icons',
        '',
        '/** Значки товаров (макеты 0.6): линейные, сетка 24, линия 1,8. Id — как в каталоге `ShopCatalog`. */',
        'internal object ProductIcons {',
        '    private val paths: Map<String, List<String>> = mapOf(',
    ]
    for pid, ru, _section, paths in PRODUCTS:
        lines.append(f'        // {ru}')
        lines.append(f'        {kt(pid)} to listOf({", ".join(kt(p) for p in paths)}),')
    lines += [
        '    )',
        '',
        '    private val cache = mutableMapOf<String, ImageVector>()',
        '',
        '    val ids: Set<String> get() = paths.keys',
        '',
        '    /** Значок товара; у своего товара и неизвестного id — null (на плитке — первая буква). */',
        '    fun of(id: String?): ImageVector? {',
        '        val list = paths[id ?: return null] ?: return null',
        '        return cache.getOrPut(id) { Icons.outline(id, *list.toTypedArray(), width = 1.8f) }',
        '    }',
        '}',
        '',
    ]
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, 'w', encoding='utf-8') as f:
        f.write('\n'.join(lines))
    print(f'{len(PRODUCTS)} значков → {os.path.relpath(OUT, ROOT)}')


if __name__ == '__main__':
    main()
