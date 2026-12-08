@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.akenory.semsovet.ui.ios

import com.akenory.semsovet.core.wire.FileRules
import com.akenory.semsovet.data.files.Photo
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.create
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy

/**
 * Фото для желания на iPhone (шаг 2.2а): галерея — `PHPickerViewController` (разрешение на фото не нужно),
 * камера — `UIImagePickerController` (текст разрешения — `NSCameraUsageDescription` в Info.plist). Сжатие —
 * не в главном потоке; ответ — в главном. Окна держат своих помощников слабо, поэтому они хранятся здесь.
 */
internal class IosPhotos {
    private var picker: PickerDelegate? = null
    private var camera: CameraDelegate? = null

    fun pick(owner: UIViewController, fromCamera: Boolean, max: Int, onPicked: (List<Photo>) -> Unit, onFail: (String) -> Unit) {
        if (fromCamera) shoot(owner, onPicked, onFail) else gallery(owner, max, onPicked, onFail)
    }

    private fun gallery(owner: UIViewController, max: Int, onPicked: (List<Photo>) -> Unit, onFail: (String) -> Unit) {
        val config = PHPickerConfiguration()
        config.selectionLimit = max.toLong()
        config.filter = PHPickerFilter.imagesFilter
        val window = PHPickerViewController(configuration = config)
        val helper = PickerDelegate { results ->
            picker = null
            if (results.isNotEmpty()) load(results, onPicked, onFail)
        }
        picker = helper
        window.delegate = helper
        owner.presentViewController(window, animated = true, completion = null)
    }

    private fun shoot(owner: UIViewController, onPicked: (List<Photo>) -> Unit, onFail: (String) -> Unit) {
        val source = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
        if (!UIImagePickerController.isSourceTypeAvailable(source)) return onFail("Камера недоступна — выберите фото из галереи")
        val window = UIImagePickerController()
        window.sourceType = source
        val helper = CameraDelegate { image ->
            camera = null
            if (image != null) inBackground { finish(listOfNotNull(photo(image)), onPicked, onFail) }
        }
        camera = helper
        window.delegate = helper
        owner.presentViewController(window, animated = true, completion = null)
    }

    /** Картинки из галереи — по одной, по порядку: так не нужен общий счётчик между потоками. Не открылась — пропуск. */
    private fun load(results: List<PHPickerResult>, onPicked: (List<Photo>) -> Unit, onFail: (String) -> Unit, index: Int = 0, done: List<Photo> = emptyList()) {
        val next = results.getOrNull(index) ?: return finish(done, onPicked, onFail)
        next.itemProvider.loadDataRepresentationForTypeIdentifier(IMAGE) { data, _ ->
            val photo = data?.let { UIImage(data = it) }?.let(::photo)
            load(results, onPicked, onFail, index + 1, if (photo != null) done + photo else done)
        }
    }

    private fun finish(photos: List<Photo>, onPicked: (List<Photo>) -> Unit, onFail: (String) -> Unit) = onMain {
        if (photos.isEmpty()) onFail("Не получилось открыть фото — попробуйте другое") else onPicked(photos)
    }

    /** Картинка магазина из превью ссылки (шаг 2.8) — сжать так же, как фото из галереи. */
    fun from(bytes: ByteArray, onReady: (Photo?) -> Unit) = inBackground {
        val data = if (bytes.isEmpty()) null else bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        val photo = data?.let { UIImage.imageWithData(it) }?.let(::photo)
        onMain { onReady(photo) }
    }

    /** Картинки из «Поделиться» (шаг 2.8а, файлы из общей папки группы) — сжать так же, как фото из галереи. */
    fun fromFiles(paths: List<String>, onReady: (List<Photo>) -> Unit) = inBackground {
        val list = paths.mapNotNull { path -> UIImage.imageWithContentsOfFile(path)?.let(::photo) }
        onMain { onReady(list) }
    }

    private fun photo(image: UIImage): Photo? {
        val full = image.jpeg(FileRules.PHOTO_PX) ?: return null
        val thumb = image.jpeg(FileRules.THUMB_PX) ?: return null
        return Photo(full, thumb)
    }

    private companion object {
        const val IMAGE = "public.image"
    }
}

private class PickerDelegate(private val done: (List<PHPickerResult>) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        done(didFinishPicking.filterIsInstance<PHPickerResult>())
    }
}

private class CameraDelegate(private val done: (UIImage?) -> Unit) :
    NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
    override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        done(didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage)
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true, completion = null)
        done(null)
    }
}

/** Вписать в [max] px по длинной стороне (поворот снимка рисование учитывает само) и сжать в JPEG. */
private fun UIImage.jpeg(max: Int): ByteArray? {
    val pixels = scale
    val (width, height) = size.useContents { FileRules.fit((width * pixels).toInt(), (height * pixels).toInt(), max) }
    val format = UIGraphicsImageRendererFormat()
    format.scale = 1.0
    format.opaque = true
    val renderer = UIGraphicsImageRenderer(size = CGSizeMake(width.toDouble(), height.toDouble()), format = format)
    val resized = renderer.imageWithActions { _ -> drawInRect(CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble())) }
    return UIImageJPEGRepresentation(resized, FileRules.JPEG_QUALITY / 100.0)?.toByteArray()
}

internal fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

private fun onMain(block: () -> Unit) = dispatch_async(dispatch_get_main_queue(), block)

private fun inBackground(block: () -> Unit) = dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u), block)
