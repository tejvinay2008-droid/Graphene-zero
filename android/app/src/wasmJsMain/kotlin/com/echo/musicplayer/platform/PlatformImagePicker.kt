package com.echo.musicplayer.platform

import com.echo.musicplayer.ui.image.CoverMediaType
import com.echo.musicplayer.ui.image.PickedCoverMedia
import kotlinx.browser.document
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import org.w3c.dom.HTMLInputElement
import org.w3c.files.FileReader
import org.w3c.files.get

actual object PlatformImagePicker {
    actual fun pickImage(onResult: (bytes: ByteArray?, error: String?) -> Unit) {
        try {
            val input = document.createElement("input") as? HTMLInputElement ?: run {
                onResult(null, "Failed to create input element")
                return
            }
            input.type = "file"
            input.accept = "image/png,image/jpeg,image/webp,image/gif"
            input.style.display = "none"
            document.body?.appendChild(input)

            input.onchange = {
                val files = input.files
                if (files != null && files.length > 0) {
                    val file = files[0]
                    if (file != null) {
                        val reader = FileReader()
                        reader.onload = {
                            val result = reader.result
                            if (result is ArrayBuffer) {
                                val int8Array = Int8Array(result)
                                val bytes = ByteArray(int8Array.length)
                                for (i in 0 until int8Array.length) {
                                    bytes[i] = int8Array[i]
                                }
                                onResult(bytes, null)
                            } else {
                                onResult(null, "Could not read image file bytes")
                            }
                            input.remove()
                        }
                        reader.onerror = {
                            onResult(null, "Error reading image file")
                            input.remove()
                        }
                        reader.readAsArrayBuffer(file)
                    } else {
                        input.remove()
                    }
                } else {
                    input.remove()
                }
            }
            input.click()
        } catch (e: Throwable) {
            onResult(null, e.message ?: "File picker error")
        }
    }

    actual fun pickCoverMedia(onResult: (media: PickedCoverMedia?, error: String?) -> Unit) {
        pickImage { bytes, err ->
            if (bytes != null) {
                onResult(
                    PickedCoverMedia(
                        stagedFilePath = null,
                        bytes = bytes,
                        mediaType = com.echo.musicplayer.ui.image.detectCoverMediaType("", bytes)
                    ),
                    null
                )
            } else {
                onResult(null, err)
            }
        }
    }
}
