package com.mineinabyss.features.advancements.menu.page

import kotlin.math.min
import kotlin.math.roundToInt

data class Area(val x: Double, val y: Double, val w: Double, val h: Double)

class PageArea(page: PageLayout, private val limit: Double? = null) {
    private val crop = page.crop ?: Crop(0.0, 0.0, 1.0, 1.0)
    private val shape = page.aspect * crop.w / crop.h

    val clip: Int

    val seen: Area

    val image: Area

    val openHeight: Double

    init {
        if (page.view == View.SCROLL) {
            val width = page.panelWidth * SCREEN_WIDTH
            openHeight = width / shape * (if (limit == null) 1.0 else (limit - crop.y) / crop.h)
            val wanted = min(page.panelHeight, openHeight / SCREEN_HEIGHT) * 255
            clip = (if (limit == null) wanted.roundToInt() else wanted.toInt()).coerceIn(MIN_CLIP, NO_CLIP)
            val height = clip / 255.0 * SCREEN_HEIGHT
            seen = Area((SCREEN_WIDTH - width) / 2, (SCREEN_HEIGHT - height) / 2, width, height)
            image = seen.copy(h = width / shape)
        } else {
            val height = min(page.panelHeight * SCREEN_HEIGHT, SCREEN_WIDTH / shape)
            clip = NO_CLIP
            seen = Area((SCREEN_WIDTH - height * shape) / 2, (SCREEN_HEIGHT - height) / 2, height * shape, height)
            image = seen
            openHeight = seen.h
        }
    }

    val maxScroll = (openHeight - seen.h).coerceAtLeast(0.0)

    fun toScreen(p: Point) =
        Point(image.x + (p.x - crop.x) / crop.w * image.w, image.y + (p.y - crop.y) / crop.h * image.h)

    fun toImage(p: Point) =
        Point(crop.x + (p.x - image.x) / image.w * crop.w, crop.y + (p.y - image.y) / image.h * crop.h)

    fun isShown(p: Point): Boolean {
        val slack = 0.0002
        return p.x in crop.x - slack..crop.x + crop.w + slack && p.y in crop.y - slack..crop.y + crop.h + slack &&
                (limit == null || p.y < limit)
    }

    companion object {
        const val SCREEN_WIDTH = 1920.0
        const val SCREEN_HEIGHT = 1080.0
        const val NO_CLIP = 254
        private const val MIN_CLIP = 4
    }
}
