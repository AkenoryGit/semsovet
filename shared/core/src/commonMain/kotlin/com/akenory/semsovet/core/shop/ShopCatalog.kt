package com.akenory.semsovet.core.shop

/** Товар каталога: название, раздел магазина и значок (id из `docs/design/system/products.py`; null — буква). */
data class CatalogItem(val name: String, val section: String, val icon: String?)

/** Подсказка при вводе: товар из каталога или своей истории; [note] — уточнение из ввода («молоко 2» → «2»). */
data class ShopSuggestion(val name: String, val section: String, val icon: String?, val note: String, val mine: Boolean)

/**
 * Встроенный каталог (03-shopping п. 3.3): около 300 частых товаров со значками и разделами. Запись —
 * «Название:значок» или просто «Название»; значки — 60 нарисованных на шаге 0.6, похожим товарам — общий.
 */
object ShopCatalog {
    private val raw = mapOf(
        "veg" to "Яблоки:apple, Бананы:banana, Апельсины:orange, Мандарины:orange, Грейпфрут:orange, Лимон:lemon, Лайм:lemon, " +
            "Виноград:grapes, Клубника:strawberry, Малина:strawberry, Черника, Голубика, Вишня, Черешня, Груши, Персики, Нектарины, " +
            "Абрикосы, Сливы, Киви, Ананас, Манго, Гранат, Хурма, Арбуз, Дыня, Авокадо, Помидоры:tomato, Помидоры черри:tomato, " +
            "Огурцы:cucumber, Картофель:potato, Молодой картофель:potato, Батат:potato, Морковь:carrot, Лук:onion, Красный лук:onion, " +
            "Лук-порей:greens, Зелёный лук:greens, Чеснок:garlic, Капуста:cabbage, Пекинская капуста:cabbage, Цветная капуста:cabbage, " +
            "Брокколи, Кабачки, Баклажаны, Перец болгарский, Свёкла, Редис, Тыква, Имбирь, Зелень:greens, Укроп:greens, " +
            "Петрушка:greens, Кинза:greens, Базилик:greens, Салат:greens, Руккола:greens, Шпинат:greens, Шампиньоны, Грибы",
        "dairy" to "Молоко:milk, Молоко овсяное:milk, Сливки:milk, Кефир:kefir, Ряженка:kefir, Простокваша:kefir, Айран:kefir, " +
            "Снежок:kefir, Сметана:sour_cream, Творог:cottage, Творожная масса:cottage, Сырки, Сыр:cheese, Сыр плавленый:cheese, " +
            "Моцарелла:cheese, Пармезан:cheese, Брынза:cheese, Сыр творожный:cheese, Масло сливочное:butter, Маргарин:butter, " +
            "Йогурт:yogurt, Питьевой йогурт:yogurt, Творожок:yogurt, Пудинг:yogurt, Яйца:eggs, Перепелиные яйца:eggs, " +
            "Сгущёнка:canned, Мороженое",
        "meat" to "Курица:chicken, Куриное филе:chicken, Куриные бёдра:chicken, Куриные крылья:chicken, Куриные голени:chicken, " +
            "Индейка:chicken, Утка:chicken, Наггетсы:chicken, Мясо:beef, Говядина:beef, Свинина:beef, Баранина:beef, Телятина:beef, " +
            "Шашлык:beef, Печень:beef, Фарш:mince, Котлеты:mince, Пельмени:mince, Вареники:mince, Колбаса:sausage, Ветчина:sausage, " +
            "Бекон:sausage, Салями:sausage, Буженина:sausage, Сосиски:sausages, Сардельки:sausages, Рыба:fish, Лосось:fish, " +
            "Сёмга:fish, Форель:fish, Треска:fish, Минтай:fish, Скумбрия:fish, Селёдка:fish, Хек:fish, Креветки, Кальмары, " +
            "Крабовые палочки, Икра",
        "bread" to "Хлеб:bread, Хлеб чёрный:bread, Хлеб белый:bread, Бородинский хлеб:bread, Булочки:bread, Батон:baton, " +
            "Багет:baton, Лаваш, Тортильи, Круассаны:croissant, Печенье:cookies, Пряники:cookies, Вафли:cookies, Сушки:cookies, " +
            "Крекеры:cookies, Сухари, Хлебцы, Пирожки, Пирог, Торт, Пирожные, Блины, Кекс",
        "grocery" to "Гречка:buckwheat, Пшено:buckwheat, Булгур:buckwheat, Киноа:buckwheat, Чечевица:buckwheat, Горох:buckwheat, " +
            "Нут:buckwheat, Фасоль:buckwheat, Перловка:buckwheat, Рис:rice, Овсянка:rice, Мюсли:rice, Хлопья:rice, Манка:flour, " +
            "Макароны:pasta, Спагетти:pasta, Лапша:pasta, Лапша быстрого приготовления:pasta, Мука:flour, Разрыхлитель:flour, " +
            "Дрожжи:flour, Крахмал:flour, Ванилин:flour, Сахар:sugar, Сахарная пудра:sugar, Соль:salt, Перец чёрный:salt, " +
            "Специи:salt, Сода пищевая:salt, Лавровый лист:salt, Масло растительное:oil, Масло подсолнечное:oil, " +
            "Масло оливковое:oil, Уксус:oil, Соевый соус:oil, Кетчуп, Майонез, Горчица, Томатная паста:canned, Аджика:canned, " +
            "Чай:tea, Чай зелёный:tea, Чай чёрный:tea, Кофе:coffee, Кофе молотый:coffee, Кофе в зёрнах:coffee, Какао:coffee, " +
            "Консервы:canned, Тушёнка:canned, Тунец:canned, Шпроты:canned, Горошек зелёный:canned, Кукуруза:canned, Оливки:canned, " +
            "Маслины:canned, Огурцы маринованные:canned, Грибы маринованные:canned, Мёд:honey, Варенье:honey, Джем:honey, " +
            "Шоколад:chocolate, Конфеты:chocolate, Шоколадная паста:chocolate, Орехи, Арахис, Грецкие орехи, Миндаль, Семечки, " +
            "Сухофрукты, Изюм, Курага, Чернослив, Финики, Зефир, Мармелад, Пастила, Халва, Чипсы, Попкорн, Желатин, Кокосовая стружка",
        "drinks" to "Вода:water, Минеральная вода:water, Газированная вода:soda, Газировка:soda, Лимонад:soda, Кола:soda, " +
            "Квас:soda, Энергетик:soda, Сок:juice, Сок апельсиновый:juice, Сок яблочный:juice, Сок томатный:juice, Нектар:juice, " +
            "Морс:juice, Компот:juice, Холодный чай:juice, Сироп:juice, Пиво:soda, Вино, Шампанское",
        "chemistry" to "Средство для посуды:dish_soap, Таблетки для посудомойки:dish_soap, Соль для посудомойки:dish_soap, " +
            "Чистящее средство:dish_soap, Средство для унитаза:dish_soap, Средство для стёкол:dish_soap, Антижир:dish_soap, " +
            "Стиральный порошок:powder, Гель для стирки:powder, Капсулы для стирки:powder, Кондиционер для белья:powder, " +
            "Отбеливатель:powder, Пятновыводитель:powder, Губки:sponge, Тряпки:sponge, Микрофибра:sponge, " +
            "Туалетная бумага:toilet_paper, Бумажные полотенца:towels, Салфетки:towels, Влажные салфетки:towels, " +
            "Бумажные платочки:towels, Мешки для мусора:trash_bags, Шампунь:shampoo, Бальзам для волос:shampoo, " +
            "Гель для душа:shampoo, Мыло:shampoo, Жидкое мыло:shampoo, Пена для бритья:shampoo, Пена для ванны:shampoo, " +
            "Зубная паста, Зубные щётки, Зубная нить, Ополаскиватель для рта, Дезодорант, Крем для рук, Крем для лица, " +
            "Бритвы, Ватные диски, Ватные палочки, Прокладки, Освежитель воздуха",
        "home" to "Батарейки:batteries, Аккумуляторы:batteries, Лампочка:bulb, Лампочки:bulb, Фольга, Пищевая плёнка, Пергамент, " +
            "Пакеты для заморозки:trash_bags, Пакеты:trash_bags, Контейнеры, Одноразовая посуда, Свечи, Спички, Зажигалка, " +
            "Клей, Скотч, Изолента, Удлинитель, Зарядка, Перчатки, Земля для цветов, Удобрения, Средство от комаров, Ловушки для моли",
        "pharmacy" to "Таблетки:pills, Витамины:pills, Обезболивающее:pills, Жаропонижающее:pills, Активированный уголь:pills, " +
            "Таблетки от аллергии:pills, Пластырь:plaster, Бинт:plaster, Вата:plaster, Перекись водорода, Зелёнка, Йод, " +
            "Антисептик, Капли в нос, Капли для глаз, Сироп от кашля, Леденцы от горла, Спрей для горла, Мазь, Градусник, Маски",
        "other" to "Корм для кошки:cat_food, Корм для собаки:cat_food, Влажный корм:cat_food, Наполнитель для лотка:cat_food, " +
            "Подгузники:diapers, Детские салфетки:diapers, Детское питание, Детское пюре, Смесь детская, Цветы, Открытка, " +
            "Подарочный пакет, Воздушные шары, Пицца, Суши",
    )

    val all: List<CatalogItem> = raw.flatMap { (section, text) ->
        text.split(", ").map { entry ->
            val (name, icon) = entry.split(':').let { it[0].trim() to it.getOrNull(1)?.trim() }
            CatalogItem(name, section, icon)
        }
    }

    private val spaces = Regex("\\s+")

    /** Ключ для сравнения: строчные, «ё» как «е», пробелы схлопнуты. */
    fun key(name: String): String = name.trim().lowercase().replace('ё', 'е').replace(spaces, " ")

    private val byKey: Map<String, CatalogItem> = all.associateBy { key(it.name) }

    /** Каталог с ключами и id товаров — чтобы подсказки на каждую букву не считали их заново. */
    private class Entry(val item: CatalogItem, val key: String, val id: String)

    private val entries = all.map { Entry(it, key(it.name), ShopItems.idFor(it.name)) }

    /**
     * Товар каталога по названию: точное совпадение или самое длинное название каталога, с которого начинается
     * [name] целыми словами — «батарейки AA» → «Батарейки», «хлеб бородинский» → «Хлеб». Не нашли — null.
     */
    fun find(name: String): CatalogItem? {
        val k = key(name)
        byKey[k]?.let { return it }
        val words = k.split(' ')
        for (n in words.size - 1 downTo 1) {
            byKey[words.take(n).joinToString(" ")]?.let { return it }
        }
        return null
    }

    /**
     * Подсказки к вводу [text] (03-shopping п. 3.3): сначала свои товары ([history] — всё, что семья уже добавляла),
     * потом каталог; сначала те, что начинаются с введённого, потом те, где с него начинается другое слово.
     * Уже нужное в этом списке ([needed] — id товаров) не подсказывается. Не больше [limit].
     */
    fun suggest(text: String, history: List<ShopItem>, needed: Set<String>, limit: Int = 5): List<ShopSuggestion> {
        val (query, note) = ShopItems.input(text) ?: return emptyList()
        val q = key(query)

        fun rank(k: String): Int? = when {
            k.startsWith(q) -> 0
            k.split(' ').any { it.startsWith(q) } -> 1
            else -> null
        }
        val own = history.distinctBy { it.id }
        val ownIds = own.map { it.id }.toSet()
        // (порядок совпадения, своё раньше каталога, длина, ключ) → подсказка.
        val found = own.filter { it.id !in needed }.mapNotNull { item ->
            val k = key(item.name)
            rank(k)?.let { Triple(it, 0, k) to ShopSuggestion(item.name, item.section, find(item.name)?.icon, note, mine = true) }
        } + entries.filter { it.id !in ownIds && it.id !in needed }.mapNotNull { e ->
            rank(e.key)?.let { Triple(it, 1, e.key) to ShopSuggestion(e.item.name, e.item.section, e.item.icon, note, mine = false) }
        }
        return found
            .sortedWith(compareBy({ it.first.first }, { it.first.second }, { it.first.third.length }, { it.first.third }))
            .take(limit)
            .map { it.second }
    }

    /**
     * Раздел нового товара [name]: у такого же своего товара в истории — его раздел (свой товар запоминается с
     * разделом, выбранным один раз), иначе — из каталога. null — товара нигде нет, раздел спросить.
     */
    fun sectionFor(name: String, history: List<ShopItem>): String? =
        history.firstOrNull { it.id == ShopItems.idFor(name) }?.section ?: find(name)?.section
}
