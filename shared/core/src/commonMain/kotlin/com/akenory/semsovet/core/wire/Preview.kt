package com.akenory.semsovet.core.wire

import kotlinx.serialization.Serializable

/**
 * Превью ссылки (шаг 2.8, architecture.md п. 7): `GET /link-preview?url=…` — сервер сам открывает страницу
 * магазина и отдаёт, что нашёл. Ничего не нашлось (магазин не отдал, не та страница) — все поля пустые.
 */
object PreviewPaths {
    const val PATH = "/link-preview"
}

/** Название (до 80 знаков, как у желания), адрес картинки и цена в рублях — что нашлось. */
@Serializable
data class LinkPreview(val title: String? = null, val image: String? = null, val price: Long? = null)
