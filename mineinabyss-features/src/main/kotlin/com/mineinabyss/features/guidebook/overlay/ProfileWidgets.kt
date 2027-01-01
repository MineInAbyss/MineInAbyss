package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.overlay.MinecraftFont
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.TextBlock

abstract class ProfileWidgets(style: GuideStyle, images: GuideImages, content: GuideContent) : GuideWidgets(style, images, content) {
    protected val p = l.profile

    /** The clip rows of the right page start further down beside a painting */
    protected fun rightTitle(text: String) = pinned("$title$text", p.titleTop, s.subheading)

    protected fun fitted(line: String, w: Double, maxScale: Float) =
        TextBlock(listOf(line), layout.scaleToFit(w, MinecraftFont.widthWithTags(line), maxScale))

    protected fun inline(x: Double, y: Double, blocks: List<TextBlock>): List<PlaneElement> {
        var left = x
        return blocks.flatMap { block ->
            val w = block.width
            column(left, y, w, block).also { left += w + l.columnGap }
        }
    }
}
