package com.keendult.pour.test.grind

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlin.math.sqrt

class BitmapPic(private val b: Bitmap) : Pic {
    override val w = b.width; override val h = b.height
    override fun read(x: Int, y: Int, w: Int, h: Int) = IntArray(w * h).also { b.getPixels(it, 0, w, x, y, w, h) }
}

/** 고르거나 찍은 사진 열기 (찍은 방향은 저절로 맞음). 너무 크면 1200만 화소로 줄임. 두 번째 값 = 줄였는지 */
fun openPhoto(r: ContentResolver, uri: Uri): Pair<Bitmap, Boolean> {
    var small = false
    val b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(r, uri)) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val n = info.size.width.toDouble() * info.size.height
        if (n > MAX) { val k = sqrt(MAX / n); d.setTargetSize((info.size.width * k).toInt(), (info.size.height * k).toInt()); small = true }
    }
    return (if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false)) to small
}
private const val MAX = 12e6
