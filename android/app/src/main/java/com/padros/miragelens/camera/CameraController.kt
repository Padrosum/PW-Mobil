package com.padros.miragelens.camera

import android.content.Context
import android.net.Uri
import androidx.camera.core.ImageProxy
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer

data class YuvFrameData(
    val y: ByteArray,
    val u: ByteArray,
    val v: ByteArray,
    val width: Int,
    val height: Int,
    val yRowStride: Int,
    val uvRowStride: Int,
    val uvPixelStride: Int,
    val rotationDegrees: Int
)

object ImageHelpers {

    fun extractYuvFrame(image: ImageProxy): YuvFrameData {
        val planes = image.planes
        val yBytes = planes[0].buffer.toByteArray()
        val uBytes = planes[1].buffer.toByteArray()
        val vBytes = planes[2].buffer.toByteArray()

        return YuvFrameData(
            y = yBytes,
            u = uBytes,
            v = vBytes,
            width = image.width,
            height = image.height,
            yRowStride = planes[0].rowStride,
            uvRowStride = planes[1].rowStride,
            uvPixelStride = planes[1].pixelStride,
            rotationDegrees = image.imageInfo.rotationDegrees
        )
    }

    fun readImageBytesAndRotation(context: Context, uri: Uri): Pair<ByteArray, Int> {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Fotoğraf okunamadı")
        val rotation = readExifRotation(bytes)
        return bytes to rotation
    }

    fun readExifRotation(bytes: ByteArray): Int {
        return try {
            val exif = ExifInterface(ByteArrayInputStream(bytes))
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun ByteBuffer.toByteArray(): ByteArray {
        val dup = duplicate()
        dup.rewind()
        val arr = ByteArray(dup.remaining())
        dup.get(arr)
        return arr
    }
}
