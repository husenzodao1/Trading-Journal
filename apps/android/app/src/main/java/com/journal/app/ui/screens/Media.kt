package com.journal.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Image → WEBP (≤ 1600px). With crop: centre-cropped to exactly 16:9 (landscape) or 9:16 (portrait),
 * so every screenshot fits the note blocks precisely.
 */
suspend fun compressImage(ctx: Context, uri: Uri, crop: Boolean = false): ByteArray = withContext(Dispatchers.IO) {
    // Any image type (JPEG, PNG, WEBP, HEIC, GIF…); ImageDecoder also applies EXIF rotation
    val src = (if (Build.VERSION.SDK_INT >= 28) runCatching {
        android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)) { d, _, _ -> d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE }
    }.getOrNull() else null)
        ?: ctx.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) } ?: error(com.journal.app.i18n.tr("Не удалось прочитать изображение"))
    val cropped = if (!crop) src else {
        val land = src.width >= src.height
        val (rw, rh) = if (land) 16 to 9 else 9 to 16
        val w: Int; val h: Int
        if (src.width * rh > src.height * rw) { h = src.height; w = h * rw / rh } else { w = src.width; h = w * rh / rw }
        Bitmap.createBitmap(src, (src.width - w) / 2, (src.height - h) / 2, w, h)
    }
    val scale = minOf(1f, 1600f / maxOf(cropped.width, cropped.height))
    val bmp = if (scale < 1f) Bitmap.createScaledBitmap(cropped, (cropped.width * scale).toInt(), (cropped.height * scale).toInt(), true) else cropped
    ByteArrayOutputStream().use { out ->
        @Suppress("DEPRECATION")
        bmp.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 84, out)
        out.toByteArray()
    }
}
