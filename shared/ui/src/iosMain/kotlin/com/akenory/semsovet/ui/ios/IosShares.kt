@file:OptIn(ExperimentalForeignApi::class)

package com.akenory.semsovet.ui.ios

import com.akenory.semsovet.core.gifts.Wishes
import com.akenory.semsovet.ui.components.IncomingShares
import com.akenory.semsovet.ui.components.SharedItem
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID

/**
 * «Поделиться → Семсовет» на iPhone (шаг 2.8а). Share Extension (`iosApp/ShareExtension`) кладёт присланное в папку
 * `share` общей папки группы приложений [GROUP]: `text.txt` — ссылка и текст, `photo-<n>` — картинки; потом
 * открывает [LINK]. Приложение забирает папку, когда его открыли по этой ссылке или когда в него вернулись,
 * и отдаёт [IncomingShares] — дальше шторка «В мой список», как на Android.
 */
internal object IosShares {
    const val GROUP = "group.com.akenory.semsovet"
    const val LINK = "semsovet://share"
    private const val TEXT = "text.txt"
    private const val PHOTO = "photo-"

    private val photos by lazy { IosPhotos() }

    fun take() {
        val files = NSFileManager.defaultManager
        val root = files.containerURLForSecurityApplicationGroupIdentifier(GROUP)?.path ?: return
        val inbox = "$root/share"
        if (!files.fileExistsAtPath(inbox)) return
        // Сначала унести папку к себе: расширение может прислать следующее, пока картинки сжимаются.
        val taken = NSTemporaryDirectory().trimEnd('/') + "/share-" + NSUUID().UUIDString
        if (!files.moveItemAtPath(inbox, toPath = taken, error = null)) return
        val names = files.contentsOfDirectoryAtPath(taken, error = null).orEmpty().filterIsInstance<String>().sorted()
        val text = files.contentsAtPath("$taken/$TEXT")?.toByteArray()?.decodeToString()?.trim()?.takeIf { it.isNotEmpty() }
        val images = names.filter { it.startsWith(PHOTO) }.take(Wishes.PHOTOS_MAX).map { "$taken/$it" }
        photos.fromFiles(images) { list ->
            files.removeItemAtPath(taken, error = null)
            if (text != null || list.isNotEmpty()) IncomingShares.shared.open(SharedItem(text = text, photos = list))
        }
    }
}
