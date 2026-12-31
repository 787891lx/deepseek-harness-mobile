package com.labteto.dshmobile.ios

import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.screens.main.AttachmentUri
import com.labteto.dshmobile.ui.screens.main.ComposerDraft
import com.labteto.dshmobile.ui.screens.main.FileUploadState
import com.labteto.dshmobile.ui.screens.main.PendingAttachment
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.launch
import kotlinx.io.Buffer
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerMode
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.darwin.NSObject
import platform.posix.memcpy
import kotlin.io.encoding.Base64

/** The byte-backed file URI an iOS document picker hands to the composer. */
internal class IosAttachmentUri(
    val bytes: ByteArray,
    val displayName: String,
) : AttachmentUri() {
    override fun toString(): String = displayName
}

internal class IosPickedFile(
    val bytes: ByteArray,
    val name: String,
)

private var imagePickerDelegate: ImagePickerDelegate? = null
private var filePickerDelegate: FilePickerDelegate? = null

internal fun iosPickImage(
    controller: UIViewController,
    onPicked: (PendingAttachment.Image?) -> Unit,
) {
    val delegate = ImagePickerDelegate { image ->
        imagePickerDelegate = null
        onPicked(image?.let(::toPendingImage))
    }
    imagePickerDelegate = delegate
    val picker = UIImagePickerController()
    picker.sourceType = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary
    picker.allowsEditing = false
    picker.delegate = delegate
    controller.presentViewController(picker, true, null)
}

internal fun iosPickFile(
    controller: UIViewController,
    onPicked: (List<IosPickedFile>) -> Unit,
) {
    val delegate = FilePickerDelegate { files ->
        filePickerDelegate = null
        onPicked(files)
    }
    filePickerDelegate = delegate
    val picker = UIDocumentPickerViewController(
        documentTypes = listOf("public.data"),
        inMode = UIDocumentPickerMode.UIDocumentPickerModeImport,
    )
    picker.delegate = delegate
    picker.allowsMultipleSelection = true
    controller.presentViewController(picker, true, null)
}

internal fun iosAddImage(composer: ComposerDraft, image: PendingAttachment.Image) {
    composer.attachments.add(image)
}

internal fun iosAddFiles(store: SessionStore, composer: ComposerDraft, files: List<IosPickedFile>) {
    for (picked in files) {
        val file = PendingAttachment.File(
            id = NSUUID().UUIDString,
            uri = IosAttachmentUri(picked.bytes, picked.name),
            name = picked.name,
            size = picked.bytes.size.toLong(),
            state = FileUploadState.Uploading(0),
        )
        composer.attachments.add(file)
        uploadIosFile(store, composer, file, picked.bytes)
    }
}

private fun uploadIosFile(
    store: SessionStore,
    target: ComposerDraft,
    file: PendingAttachment.File,
    bytes: ByteArray,
) {
    updateIosFile(target, file.id) { it.copy(state = FileUploadState.Uploading(0)) }
    store.composers.scope.launch {
        val result = store.uploadFile(
            name = file.name,
            size = file.size,
            open = { Buffer().write(bytes) },
            onProgress = { sent ->
                updateIosFile(target, file.id) { it.copy(state = FileUploadState.Uploading(sent)) }
            },
            targetSessionId = target.key.sessionId,
            targetHost = target.key.host,
        )
        updateIosFile(target, file.id) {
            when (result) {
                is RpcResult.Ok -> it.copy(state = FileUploadState.Ready(result.value.receiptId, result.value.file))
                is RpcResult.Err -> it.copy(state = FileUploadState.Failed(result.error.message))
            }
        }
    }
}

private fun updateIosFile(
    target: ComposerDraft,
    id: String,
    transform: (PendingAttachment.File) -> PendingAttachment.File,
) {
    val attachments = target.attachments
    val index = attachments.indexOfFirst { it is PendingAttachment.File && it.id == id }
    if (index >= 0) attachments[index] = transform(attachments[index] as PendingAttachment.File)
}

@OptIn(ExperimentalForeignApi::class)
private fun toPendingImage(image: UIImage): PendingAttachment.Image? {
    val data = UIImageJPEGRepresentation(image, 0.9) ?: return null
    val bytes = data.toByteArray()
    val (w, h) = image.size.useContents { width to height }
    val scale = image.scale
    return PendingAttachment.Image(
        mediaType = "image/jpeg",
        base64 = Base64.Default.encode(bytes),
        preview = null,
        bytes = bytes.size,
        width = (w * scale).toInt(),
        height = (h * scale).toInt(),
        name = "photo.jpg",
    )
}

private class ImagePickerDelegate(
    private val onPicked: (UIImage?) -> Unit,
) : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
    override fun imagePickerController(
        picker: UIImagePickerController,
        didFinishPickingMediaWithInfo: Map<Any?, *>,
    ) {
        val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
        picker.dismissViewControllerAnimated(true, null)
        onPicked(image)
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true, null)
        onPicked(null)
    }
}

private class FilePickerDelegate(
    private val onPicked: (List<IosPickedFile>) -> Unit,
) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        controller.dismissViewControllerAnimated(true, null)
        val files = didPickDocumentsAtURLs.mapNotNull { url -> (url as? NSURL)?.let(::readPickedFile) }
        onPicked(files)
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        controller.dismissViewControllerAnimated(true, null)
        onPicked(emptyList())
    }
}

private fun readPickedFile(url: NSURL): IosPickedFile? {
    val access = url.startAccessingSecurityScopedResource()
    try {
        val data = NSFileManager.defaultManager.contentsAtPath(url.path ?: return null) ?: return null
        return IosPickedFile(
            bytes = data.toByteArray(),
            name = url.lastPathComponent ?: "file",
        )
    } finally {
        if (access) url.stopAccessingSecurityScopedResource()
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size <= 0) return ByteArray(0)
    val result = ByteArray(size)
    result.usePinned { pinned ->
        memcpy(pinned.addressOf(0), bytes, length)
    }
    return result
}
