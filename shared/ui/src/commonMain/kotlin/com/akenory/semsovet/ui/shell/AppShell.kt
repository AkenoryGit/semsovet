package com.akenory.semsovet.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akenory.semsovet.core.layout.Layout
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing

/**
 * Широкий ли экран: разложенный Fold, от 600 dp (ТЗ 06-home, п. 6.3). Экраны читают его, чтобы показать
 * две панели — список слева, карточку справа.
 *
 * Правило для экранов: состояние, которое должно пережить сложение и разложение (прокрутка, выбранное),
 * объявляется выше ветки «широкий / узкий» — `rememberSaveable` над `if (wide)`, а не внутри веток.
 * Иначе при смене ширины ветка создаётся заново и прокрутка сбрасывается (урок Персоналки).
 */
val LocalWide = compositionLocalOf { false }

const val TAB_BAR_TAG = "tab-bar"
const val RAIL_TAG = "rail"
const val DETAIL_PANE_TAG = "detail-pane"

fun tabTag(tab: Tab) = "tab-${tab.name}"

fun badgeTag(tab: Tab) = "tab-badge-${tab.name}"

/** Высота нижних вкладок: линия сверху и сами вкладки. Полоса жестов системы — под ними, отдельно. */
private val TabBarHeight: Dp = Sizes.tabBar + 1.dp

/**
 * Оболочка приложения: на узком экране (сложенный Fold, iPhone) — вкладки снизу, на широком — столбиком
 * слева (ТЗ 06-home, п. 6.2–6.3).
 *
 * Открытая вкладка не теряется при сложении и разложении Fold: выбранная вкладка приходит сверху
 * ([selected]), а содержимое вкладки всегда стоит на одном и том же месте дерева — меняется только отступ
 * под вкладки, поэтому Compose не пересоздаёт экран и его прокрутку. Окно при этом не пересоздаётся
 * (`configChanges` в манифесте), а на случай пересоздания всё лежит в `rememberSaveable`.
 */
@Composable
fun AppShell(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
    tabs: List<Tab> = Tab.entries - Tab.GARAGE,
    badges: Map<Tab, Int> = emptyMap(),
    content: @Composable (Tab) -> Unit,
) {
    val colors = SemsovetTheme.colors
    val holder = rememberSaveableStateHolder()
    val direction = LocalLayoutDirection.current
    // Системные панели и вырез камеры; клавиатура сюда не входит — вкладки под ней не поднимаются.
    val safe = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
    val safeStart = safe.calculateStartPadding(direction)
    val safeEnd = safe.calculateEndPadding(direction)
    val safeTop = safe.calculateTopPadding()
    val safeBottom = safe.calculateBottomPadding()

    BoxWithConstraints(modifier.fillMaxSize().background(colors.paper)) {
        val wide = Layout.isWide(maxWidth.value)
        val contentPadding = if (wide) {
            PaddingValues(start = safeStart + Layout.RAIL_DP.dp, top = safeTop, end = safeEnd, bottom = safeBottom)
        } else {
            PaddingValues(start = safeStart, top = safeTop, end = safeEnd, bottom = safeBottom + TabBarHeight)
        }

        // Содержимое — всегда первым и на одном месте: при смене ширины меняется только отступ.
        Box(Modifier.fillMaxSize().padding(contentPadding)) {
            CompositionLocalProvider(LocalWide provides wide) {
                holder.SaveableStateProvider(selected.name) {
                    content(selected)
                }
            }
        }

        if (wide) {
            NavRail(
                tabs = tabs,
                badges = badges,
                selected = selected,
                onSelect = onSelect,
                insets = PaddingValues(start = safeStart, top = safeTop, bottom = safeBottom),
                modifier = Modifier.align(Alignment.CenterStart),
            )
        } else {
            TabBar(
                tabs = tabs,
                badges = badges,
                selected = selected,
                onSelect = onSelect,
                insets = PaddingValues(start = safeStart, end = safeEnd, bottom = safeBottom),
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** Нижние вкладки (макеты шагов 0.4–0.5): плитка, линия сверху, пять вкладок поровну; под ними — полоса жестов. */
@Composable
private fun TabBar(
    tabs: List<Tab>,
    badges: Map<Tab, Int>,
    selected: Tab,
    onSelect: (Tab) -> Unit,
    insets: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val colors = SemsovetTheme.colors
    Column(modifier.fillMaxWidth().background(colors.tile).testTag(TAB_BAR_TAG)) {
        HorizontalDivider(thickness = 1.dp, color = colors.line)
        Row(
            Modifier
                .fillMaxWidth()
                .height(Sizes.tabBar)
                .padding(start = insets.calculateStartPadding(LocalLayoutDirection.current))
                .padding(end = insets.calculateEndPadding(LocalLayoutDirection.current))
                .selectableGroup(),
        ) {
            tabs.forEach { tab ->
                TabItem(
                    tab = tab,
                    selected = tab == selected,
                    onClick = { onSelect(tab) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    badge = badges[tab] ?: 0,
                )
            }
        }
        Spacer(Modifier.height(insets.calculateBottomPadding()))
    }
}

/** Вкладки столбиком слева на разложенном Fold (ТЗ 06-home, п. 6.3): плитка и линия справа, под строкой состояния. */
@Composable
private fun NavRail(
    tabs: List<Tab>,
    badges: Map<Tab, Int>,
    selected: Tab,
    onSelect: (Tab) -> Unit,
    insets: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val colors = SemsovetTheme.colors
    val start = insets.calculateStartPadding(LocalLayoutDirection.current)
    Row(
        modifier
            .fillMaxHeight()
            .padding(top = insets.calculateTopPadding())
            .background(colors.tile)
            .testTag(RAIL_TAG),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(start = start, top = Spacing.xl, bottom = insets.calculateBottomPadding())
                .width(Layout.RAIL_DP.dp - 1.dp)
                .selectableGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            tabs.forEach { tab ->
                TabItem(
                    tab = tab,
                    selected = tab == selected,
                    onClick = { onSelect(tab) },
                    modifier = Modifier.fillMaxWidth().height(Sizes.listItem),
                    badge = badges[tab] ?: 0,
                )
            }
        }
        VerticalDivider(thickness = 1.dp, color = colors.line)
    }
}

/**
 * Вкладка: значок в «таблетке» 56 × 32 над подписью. Выбранная — «Кумач-текст» на «Румянце»,
 * остальные — «Карандаш» без подложки. Подпись — 14 sp, мельче текста в приложении нет.
 */
@Composable
private fun TabItem(
    tab: Tab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Int = 0,
) {
    val colors = SemsovetTheme.colors
    val tint = if (selected) colors.kumachText else colors.inkMuted
    // Нажимается вся вкладка (цель больше 48 dp), а отклик на нажатие — только по «таблетке», как в Material.
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .selectable(selected = selected, interactionSource = interaction, indication = null, role = Role.Tab, onClick = onClick)
            .testTag(tabTag(tab)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterVertically),
    ) {
        // Таблетка со значком; число — поверх её угла, поэтому снаружи обрезки по форме таблетки.
        Box {
            Box(
                modifier = Modifier
                    .size(width = 56.dp, height = 32.dp)
                    .clip(Corners.pill)
                    .background(if (selected) colors.blush else Color.Transparent)
                    .indication(interaction, ripple()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(TabIcons.of(tab), contentDescription = null, tint = tint, modifier = Modifier.size(Sizes.icon))
            }
            // Число на вкладке (шаг 3.4): сколько нужно купить; ноль не показываем.
            if (badge > 0) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-6).dp).heightIn(min = 20.dp).widthIn(min = 20.dp).clip(Corners.pill)
                        .background(colors.kumach).padding(horizontal = 5.dp).testTag(badgeTag(tab)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (badge > 99) "99+" else badge.toString(),
                        style = SemsovetTheme.type.labelSmall.copy(fontWeight = FontWeight.SemiBold, lineHeight = 18.sp),
                        color = colors.onKumach,
                        maxLines = 1,
                    )
                }
            }
        }
        Text(
            text = tab.title,
            style = SemsovetTheme.type.labelSmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Верхняя панель вкладки: заголовок слева, Unbounded 22 sp (макеты шагов 0.4–0.5). */
@Composable
fun TopBar(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = Spacing.screen)
            .wrapContentHeight(Alignment.CenterVertically)
            .semantics { heading() },
        style = SemsovetTheme.type.headlineMedium,
        color = SemsovetTheme.colors.ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Две панели на широком экране (ТЗ 06-home, п. 6.3): список слева, карточка справа. На узком — только список.
 *
 * Список всегда первый в одном и том же ряду: при сложении Fold он не пересоздаётся, прокрутка остаётся.
 */
@Composable
fun TwoPane(
    list: @Composable () -> Unit,
    detail: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wide = LocalWide.current
    val colors = SemsovetTheme.colors
    BoxWithConstraints(modifier.fillMaxSize()) {
        val listWidth = Layout.listPaneDp(maxWidth.value).dp
        Row(Modifier.fillMaxSize()) {
            Box(if (wide) Modifier.width(listWidth).fillMaxHeight() else Modifier.weight(1f).fillMaxHeight()) {
                list()
            }
            if (wide) {
                VerticalDivider(thickness = 1.dp, color = colors.line)
                Box(Modifier.weight(1f).fillMaxHeight().testTag(DETAIL_PANE_TAG)) {
                    detail()
                }
            }
        }
    }
}
