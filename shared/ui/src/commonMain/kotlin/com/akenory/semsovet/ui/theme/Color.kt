// Сгенерировано docs/design/system/make_tokens.py из tokens.json — правки вносить туда.
package com.akenory.semsovet.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Цвета «Семсовета» по ролям, светлая и тёмная тема.
 * Контраст всех пар «текст — фон» не ниже 4,5 : 1 (docs/design/system/contrast.md).
 */
@Immutable
data class SemsovetColors(
    /** Бумага: фон экрана */
    val paper: Color,
    /** Плитка: карточки, нижние вкладки, шторки, поля */
    val tile: Color,
    /** Подложка: чипы, «недавно купленное», плашки внутри карточек */
    val sunken: Color,
    /** Линия: разделители и рамки-украшения (не для полей) */
    val line: Color,
    /** Рамка: рамка поля ввода и второстепенной кнопки — видна на любом фоне */
    val outline: Color,
    /** Графит: основной текст, выбранный чип */
    val ink: Color,
    /** На графите: текст на выбранном чипе */
    val onInk: Color,
    /** Карандаш: подписи, второстепенный текст, невыбранные вкладки */
    val inkMuted: Color,
    /** Кумач: главная кнопка, «нужно купить», счётчики — только заливка */
    val kumach: Color,
    /** На кумаче: текст и значки на кумаче */
    val onKumach: Color,
    /** Кумач-текст: красный текст и значки: выбранная вкладка, ссылки, «Удалить», ошибки */
    val kumachText: Color,
    /** Румянец: выбранное, подсветка вкладки, «+1» */
    val blush: Color,
    /** Золото: звёзды, бронь — только заливка, рядом всегда текст */
    val gold: Color,
    /** На золоте: текст на золоте */
    val onGold: Color,
    /** Золото-фон: плашки «Аня не видит…», сроки документов */
    val goldSoft: Color,
    /** Хвоя: галочка «куплено», «приготовлено», сейф открыт — заливка */
    val pine: Color,
    /** На хвое: галочка и текст на хвое */
    val onPine: Color,
    /** Хвоя-текст: зелёный текст: «Куплено», «Готово» */
    val pineText: Color,
    /** Хвоя-фон: плашки «куплено», «всё готово» */
    val pineSoft: Color,
    /** Затемнение: под шторкой и окном (40 % и 60 % чёрного) */
    val scrim: Color,
    val isDark: Boolean,
)

val LightColors = SemsovetColors(
    paper = Color(0xFFF6F1E7),
    tile = Color(0xFFFFFDF8),
    sunken = Color(0xFFEFE6D6),
    line = Color(0xFFE3D8C5),
    outline = Color(0xFF8A8073),
    ink = Color(0xFF22201C),
    onInk = Color(0xFFFFFDF8),
    inkMuted = Color(0xFF696259),
    kumach = Color(0xFFC8342B),
    onKumach = Color(0xFFFFFDF8),
    kumachText = Color(0xFFA32920),
    blush = Color(0xFFF6DFD8),
    gold = Color(0xFFE2A93B),
    onGold = Color(0xFF22201C),
    goldSoft = Color(0xFFF7E7C4),
    pine = Color(0xFF2F7A55),
    onPine = Color(0xFFFFFDF8),
    pineText = Color(0xFF2B6F4D),
    pineSoft = Color(0xFFDDEDE2),
    scrim = Color(0x66000000),
    isDark = false,
)

val DarkColors = SemsovetColors(
    paper = Color(0xFF1A1816),
    tile = Color(0xFF26231F),
    sunken = Color(0xFF2F2B26),
    line = Color(0xFF3A3631),
    outline = Color(0xFF80786C),
    ink = Color(0xFFF3ECE0),
    onInk = Color(0xFF1A1816),
    inkMuted = Color(0xFFB5AB9C),
    kumach = Color(0xFFCC3A30),
    onKumach = Color(0xFFFFFFFF),
    kumachText = Color(0xFFF28D83),
    blush = Color(0xFF4A2723),
    gold = Color(0xFFF0BC55),
    onGold = Color(0xFF1A1816),
    goldSoft = Color(0xFF463A1F),
    pine = Color(0xFF5DBB8A),
    onPine = Color(0xFF1A1816),
    pineText = Color(0xFF5DBB8A),
    pineSoft = Color(0xFF1F3A2C),
    scrim = Color(0x99000000),
    isDark = true,
)

/** Цвета людей в семье. Инициалы и подписи на них — белым (Color(0xFFFFFFFF)). */
val PersonColors: List<Color> = listOf(
    Color(0xFF3B6EA8), // Синий
    Color(0xFFB2456B), // Малиновый
    Color(0xFF277A60), // Зелёный
    Color(0xFF9C6420), // Охра
    Color(0xFF6E56A6), // Фиолетовый
    Color(0xFF1F7383), // Бирюзовый
    Color(0xFFA5523A), // Терракота
    Color(0xFF58616E), // Сланец
)

val OnPersonColor = Color(0xFFFFFFFF)
