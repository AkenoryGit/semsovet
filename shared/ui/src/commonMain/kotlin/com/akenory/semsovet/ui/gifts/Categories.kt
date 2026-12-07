package com.akenory.semsovet.ui.gifts

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.gifts.WishFilters
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.Group
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.ListRow
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.RowIcon
import com.akenory.semsovet.ui.components.SectionTitle
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.components.TextInput
import com.akenory.semsovet.ui.theme.SemsovetTheme
import kotlinx.coroutines.launch

const val CATEGORY_FIELD_TAG = "category_name"

fun categoryTag(name: String) = "category-$name"

/**
 * «Категории желаний» в настройках семьи (02-gifts п. 2.2, шаг 2.5): переименовать, удалить, добавить свою.
 * Правят взрослые; список общий для семьи. Желания со старым названием категории его сохраняют.
 */
@Composable
fun WishCategoriesSection(session: Session, settings: Map<String, String?>) {
    val sheets = LocalSheets.current
    val categories = WishFilters.categories(settings)
    SectionTitle("Категории желаний")
    Group {
        categories.forEach { name ->
            ListRow(
                name,
                null,
                leading = { RowIcon(Icons.Pencil) },
                modifier = Modifier.testTag(categoryTag(name)),
                onClick = { sheets.show { CategorySheet(session, categories, name) } },
            )
        }
        if (categories.size < WishFilters.CATEGORIES_MAX) {
            ListRow(
                "Добавить категорию",
                null,
                leading = { RowIcon(Icons.Plus) },
                onClick = { sheets.show { CategorySheet(session, categories, null) } },
            )
        }
    }
}

@Composable
private fun ColumnScope.CategorySheet(session: Session, categories: List<String>, old: String?) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(old.orEmpty()) }
    var error: String? by remember { mutableStateOf(null) }
    Text(if (old == null) "Новая категория" else "Категория", style = SemsovetTheme.type.titleLarge, color = SemsovetTheme.colors.ink)
    TextInput("Название", name, { name = it; error = null }, placeholder = "Рыбалка", error = error, tag = CATEGORY_FIELD_TAG)
    MainButton("Сохранить", onClick = {
        val (clean, problem) = WishFilters.checkName(name, categories - listOfNotNull(old))
        error = problem
        if (clean != null) {
            val next = if (old == null) WishFilters.add(categories, clean) else WishFilters.rename(categories, old, clean)
            scope.launch {
                session.family.setWishCategories(next)
                sheets.hide()
            }
        }
    }, modifier = Modifier.fillMaxWidth())
    // Последнюю не удаляем: без категорий список вернулся бы к стартовому набору.
    if (old != null && categories.size > 1) {
        TextAction("Удалить категорию", onClick = {
            scope.launch {
                session.family.setWishCategories(WishFilters.remove(categories, old))
                sheets.hide()
            }
        }, modifier = Modifier.offset(x = (-12).dp))
    }
}
