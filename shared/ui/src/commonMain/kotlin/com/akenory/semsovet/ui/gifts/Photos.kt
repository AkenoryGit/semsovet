package com.akenory.semsovet.ui.gifts

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.akenory.semsovet.core.format.Plural
import com.akenory.semsovet.core.gifts.WishPhoto
import com.akenory.semsovet.core.gifts.Wishes
import com.akenory.semsovet.core.wire.FileRef
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.Chip
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

const val PHOTO_CAMERA_TAG = "photo_camera"
const val PHOTO_GALLERY_TAG = "photo_gallery"
const val PHOTO_VIEWER_TAG = "photo_viewer"

fun photoTag(index: Int) = "photo-$index"

/**
 * Картинка из файла семьи (шаг 2.2а): пока грузится или не открылась (нет связи) — спокойная плашка цвета
 * карточки, без значков ошибки. Разбор JPEG — не в главном потоке.
 */
@OptIn(ExperimentalResourceApi::class)
@Composable
fun PhotoImage(session: Session, ref: FileRef, modifier: Modifier, description: String? = null, crop: Boolean = true) {
    val bitmap by produceState<ImageBitmap?>(null, ref.id) {
        val bytes = session.photos.load(ref) ?: return@produceState
        value = withContext(Dispatchers.Default) { runCatching { bytes.decodeToImageBitmap() }.getOrNull() }
    }
    val shown = bitmap
    if (shown == null) {
        Box(modifier.background(SemsovetTheme.colors.tile).semantics { if (description != null) contentDescription = description })
    } else {
        Image(shown, description, modifier, contentScale = if (crop) ContentScale.Crop else ContentScale.Fit)
    }
}

/**
 * Фото в шторке желания: миниатюры (нажатие — посмотреть или убрать) и «Снять» / «Из галереи», пока их
 * меньше пяти. [sending] — отправляются на сервер.
 */
@Composable
fun PhotosField(session: Session, photos: List<WishPhoto>, sending: Boolean, error: String?, onAdd: (camera: Boolean) -> Unit, onOpen: (Int) -> Unit) {
    val colors = SemsovetTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Фото или скриншоты", style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
        if (photos.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                photos.forEachIndexed { index, photo ->
                    PhotoImage(
                        session, photo.thumb,
                        Modifier.size(72.dp).clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Image, onClickLabel = "Посмотреть") { onOpen(index) }
                            .testTag(photoTag(index)),
                        description = "Фото ${index + 1} из ${photos.size}",
                    )
                }
            }
        }
        when {
            sending -> Text("Отправляю фото…", style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
            photos.size < Wishes.PHOTOS_MAX -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Chip("Снять", selected = false, onClick = { onAdd(true) }, modifier = Modifier.testTag(PHOTO_CAMERA_TAG))
                Chip("Из галереи", selected = false, onClick = { onAdd(false) }, modifier = Modifier.testTag(PHOTO_GALLERY_TAG))
            }
        }
        if (error != null) Text(error, style = SemsovetTheme.type.bodySmall, color = colors.kumachText)
        if (photos.isEmpty() && !sending) Text("До ${Plural.count(Wishes.PHOTOS_MAX, "штуки", "штук", "штук")}", style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
    }
}

/**
 * Фото во весь экран (02-gifts: «фото и скриншоты листаются»): листаются пальцем, «Закрыть» и, если можно
 * править, «Убрать из желания».
 */
@Composable
fun PhotoViewer(session: Session, photos: List<WishPhoto>, start: Int, onClose: () -> Unit, onRemove: ((Int) -> Unit)? = null) {
    val pager = rememberPagerState(initialPage = start.coerceIn(0, (photos.size - 1).coerceAtLeast(0))) { photos.size }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).testTag(PHOTO_VIEWER_TAG)) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                PhotoImage(session, photos[page].full, Modifier.fillMaxSize(), description = "Фото ${page + 1} из ${photos.size}", crop = false)
            }
            Row(
                Modifier.fillMaxWidth().align(Alignment.TopStart).padding(Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(Sizes.button).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClickLabel = "Закрыть", onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Close, contentDescription = "Закрыть", tint = Color.White, modifier = Modifier.size(Sizes.iconSmall))
                }
                if (photos.size > 1) Text("${pager.currentPage + 1} из ${photos.size}", color = Color.White, style = SemsovetTheme.type.bodyMedium)
            }
            if (onRemove != null) {
                // Белым по тёмному: кумач на чёрном читается плохо.
                Box(
                    Modifier.align(Alignment.BottomCenter).padding(Spacing.l).heightIn(min = Sizes.button).clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.16f))
                        .clickable(role = Role.Button) { onRemove(pager.currentPage) }
                        .padding(horizontal = Spacing.l),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Убрать из желания", color = Color.White, style = SemsovetTheme.type.labelLarge)
                }
            }
        }
    }
}

/** Миниатюра первого фото в строке списка; фото нет — ничего. */
@Composable
fun WishThumb(session: Session, photos: List<WishPhoto>, size: Dp = 56.dp) {
    val first = photos.firstOrNull() ?: return
    PhotoImage(session, first.thumb, Modifier.size(size).clip(RoundedCornerShape(10.dp)))
}
