package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Decodes chroma-keyed (#00FF00) pet expression sprites into crisp transparent ImageBitmaps
 * with smooth anti-aliased edges and green despill, cached in memory for zero-lag transitions.
 */
object PetSpriteCutoutCache {

    private val cache = ConcurrentHashMap<Int, ImageBitmap>()

    fun getCached(@DrawableRes resId: Int): ImageBitmap? = cache[resId]

    suspend fun loadTransparentSprite(
        context: Context,
        @DrawableRes resId: Int
    ): ImageBitmap? {
        cache[resId]?.let { return it }
        return withContext(Dispatchers.Default) {
            cache[resId]?.let { return@withContext it }
            val decoded = decodeAndStripGreenScreen(context, resId) ?: return@withContext null
            val imageBitmap = decoded.asImageBitmap()
            cache[resId] = imageBitmap
            imageBitmap
        }
    }

    suspend fun preloadAllDogSprites(context: Context) {
        withContext(Dispatchers.Default) {
            PetExpression.entries.forEach { expr ->
                val resId = dogDrawableForExpression(expr)
                if (!cache.containsKey(resId)) {
                    decodeAndStripGreenScreen(context, resId)?.let { bmp ->
                        cache[resId] = bmp.asImageBitmap()
                    }
                }
            }
        }
    }

    private fun decodeAndStripGreenScreen(context: Context, @DrawableRes resId: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, resId, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= 512 && bounds.outHeight / (sampleSize * 2) >= 512) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        val raw = BitmapFactory.decodeResource(context.resources, resId, decodeOpts) ?: return null
        val bmp = if (raw.isMutable && raw.config == Bitmap.Config.ARGB_8888) {
            raw
        } else {
            val copy = raw.copy(Bitmap.Config.ARGB_8888, true)
            raw.recycle()
            copy
        }

        val width = bmp.width
        val height = bmp.height
        val pixels = IntArray(width * height)
        bmp.getPixels(pixels, 0, width, 0, 0, width, height)

        // Warm-fur / terracotta corgi has zero saturated green, so chroma excess cleanly isolates the backdrop
        // while green despill removes any subtle anti-aliased fringe along the dark-brown ink outline.
        for (i in pixels.indices) {
            val px = pixels[i]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val maxRB = if (r >= b) r else b
            val greenExcess = g - maxRB

            if (greenExcess >= 72) {
                pixels[i] = 0x00000000
            } else if (greenExcess > 15) {
                val alpha = (((72f - greenExcess) / (72f - 15f)) * 255f).toInt().coerceIn(0, 255)
                val cleanG = if (g > maxRB) maxRB else g
                pixels[i] = (alpha shl 24) or (r shl 16) or (cleanG shl 8) or b
            } else if (greenExcess > 5) {
                // Subtle despill right next to the outline to eliminate JPEG chroma bleed
                val cleanG = if (g > maxRB) maxRB else g
                pixels[i] = (0xFF shl 24) or (r shl 16) or (cleanG shl 8) or b
            } else {
                pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        bmp.setPixels(pixels, 0, width, 0, 0, width, height)
        return bmp
    }
}
