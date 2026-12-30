package com.jlindemann.science.learn

import android.graphics.Bitmap
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation
import java.security.MessageDigest

/**
 * The illustration on a guide's cover. The homepage makes every cover to one pattern: the title at the left, the
 * illustration on a white panel at the right. A guide's own header has the title as text, so it shows the panel
 * alone. The panels differ a little in place and size, so each is found by its white rather than cut at a fixed
 * place; the website (learn-art.js) and the Windows app (CoverPanel.cs) find it in the same way.
 */
object CoverPanel {

    /** A part of a cover, in its pixels. */
    data class Box(val x: Int, val y: Int, val width: Int, val height: Int)

    /** Where the panel is on most covers: the cut the homepage's own guide pages make. */
    fun usual(width: Int, height: Int): Box =
        Box((width * 0.5).toInt(), (height * 0.3214).toInt(), (width * 0.4505).toInt(), (height * 0.3456).toInt())

    /** The white panel in a cover's [pixels] (ARGB), or [usual] when there is none where a cover has it. */
    fun find(pixels: IntArray, width: Int, height: Int): Box {
        var left = width
        var right = 0
        var top = -1
        var bottom = 0
        for (y in 0 until height) {
            // The longest run of white in the row: across the panel, or as much of it as the drawing leaves.
            var run = 0
            var best = 0
            var end = 0
            for (x in 0 until width) {
                run = if (isWhite(pixels[y * width + x])) run + 1 else 0
                if (run > best) {
                    best = run
                    end = x + 1
                }
            }
            if (best <= width / 4) continue
            left = minOf(left, end - best)
            right = maxOf(right, end)
            if (top < 0) top = y
            bottom = y + 1
        }
        val start = left.toDouble() / width
        val across = (right - left).toDouble() / width
        val down = (bottom - top).toDouble() / height
        val found = top >= 0 && start > 0.35 && start < 0.6 && across > 0.35 && across < 0.62 && down > 0.25 && down < 0.5
        return if (found) Box(left, top, right - left, bottom - top) else usual(width, height)
    }

    private fun isWhite(color: Int): Boolean =
        (color ushr 24) >= 250 && (color shr 16 and 0xFF) >= 253 && (color shr 8 and 0xFF) >= 253 && (color and 0xFF) >= 253
}

/** Cuts a guide's cover down to its [CoverPanel]. Glide runs it off the main thread and keeps what it makes. */
class CoverPanelCut : BitmapTransformation() {

    override fun transform(pool: BitmapPool, toTransform: Bitmap, outWidth: Int, outHeight: Int): Bitmap {
        val width = toTransform.width
        val height = toTransform.height
        val pixels = IntArray(width * height)
        toTransform.getPixels(pixels, 0, width, 0, 0, width, height)
        val box = CoverPanel.find(pixels, width, height)
        return Bitmap.createBitmap(toTransform, box.x, box.y, box.width, box.height)
    }

    override fun updateDiskCacheKey(messageDigest: MessageDigest) = messageDigest.update(ID.toByteArray())

    override fun equals(other: Any?): Boolean = other is CoverPanelCut

    override fun hashCode(): Int = ID.hashCode()

    private companion object {
        const val ID = "com.jlindemann.science.learn.CoverPanelCut.1"
    }
}
