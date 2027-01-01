package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.overlay.MinecraftFont
import com.mineinabyss.features.overlay.OverlayElement
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.TextBlock
import com.mineinabyss.idofront.textcomponents.miniMsg

abstract class ProfileWidgets(style: GuideStyle, images: GuideImages, content: GuideContent) : GuideWidgets(style, images, content) {
    protected val p = l.profile

    /** Drawn over the clip rows, since those of the right page start further down beside a painting */
    protected fun rightTitle(text: String): OverlayElement {
        val line = "$title$text"
        val w = layout.textWidth(MinecraftFont.widthWithTags(line), s.subheading)
        return OverlayElement(
            l.rightX, p.titleTop, w, lineHeight(s.subheading), line.miniMsg(), s.subheading,
            depth = GuideAssets.CHROME_DISTANCE, scaleWithDepth = true,
        )
    }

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
