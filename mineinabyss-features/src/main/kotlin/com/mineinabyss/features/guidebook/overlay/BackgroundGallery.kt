package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.ProfileBackground
import com.mineinabyss.features.guidebook.editProfile
import com.mineinabyss.features.guidebook.hasUnlocked
import com.mineinabyss.features.guidebook.profile
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.PlaneLayout
import com.mineinabyss.features.overlay.emoteElement
import com.mineinabyss.idofront.textcomponents.miniMsg
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor

/** Pixels of the frame textures around the picture */
private const val FRAME_BORDER = 4
private const val FRAME_USED_BORDER = 3

/** The picture is multiplied with it */
private val LOCKED_TINT = TextColor.color(0x6c6c6c)

/** Share of the tile's height */
private const val PADLOCK_SIZE = 0.35
private const val PADLOCK_DISTANCE = PlaneLayout.PLANE_DISTANCE - 0.02

/** Pixels the scrollbar texture keeps free above and below the thumb */
private const val SCROLLBAR_INSET = 4

class BackgroundGallery(style: GuideStyle, images: GuideImages, content: GuideContent) : ProfileWidgets(style, images, content) {
    fun build(ctx: OverlayBook.Screen): List<PlaneElement> {
        val backgrounds = content.profile.backgrounds
        val heading = rightTitle(backgrounds.title)
        val used = images.backgroundOf(ctx.player.profile) ?: return listOf(heading)

        val area = p.gallery
        val columns = p.galleryColumns
        val tileW = (area.w - p.galleryGap * (columns - 1)) / columns
        val frame = Emotes.get(GuideAssets.FRAME)
        val tileH = tileW * layout.aspect * frame.height / Emotes.width(frame)
        val tiles = backgrounds.entries.filter { it.id in images.backgrounds }.flatMapIndexed { i, background ->
            val x = area.x + i % columns * (tileW + p.galleryGap)
            val y = area.y + i / columns * (tileH + p.galleryGap * layout.aspect)
            tile(ctx, background, background.id == used, Box(x, y, tileW, tileH))
        }
        return listOf(heading) + scrolled(ctx, tiles, area.box) + scrollbar(ctx.state)
    }

    private fun tile(ctx: OverlayBook.Screen, background: ProfileBackground, used: Boolean, area: Box): List<PlaneElement> {
        val owned = ctx.player.hasUnlocked(background)
        val frame = Emotes.get(if (used) GuideAssets.FRAME_USED else GuideAssets.FRAME)
        val border = if (used) FRAME_USED_BORDER else FRAME_BORDER
        val picture = Emotes.get(background.id)
        return listOfNotNull(
            artwork(frame, area, GuideAssets.CONTENT_BACK_DISTANCE, id = "frame:${background.id}"),
            layout.emoteElement(
                picture, scaleOf(picture, area.h * (frame.height - 2 * border) / frame.height),
                area.x + area.w / 2, area.y + area.h / 2, anchorX = 0.5, anchorY = 0.5,
                color = LOCKED_TINT.takeUnless { owned },
                tooltip = { tooltip(background, used, owned) },
                hit = area,
                growsOnHover = false,
                id = "background:${background.id}",
                onClick = { use(ctx, background) }.takeIf { owned },
            ),
            if (owned) null else padlock(background, area),
        )
    }

    private fun tooltip(background: ProfileBackground, used: Boolean, owned: Boolean): List<Component> {
        val texts = content.profile.backgrounds
        val status = when {
            used -> texts.inUse
            owned -> texts.use
            else -> texts.locked
        }
        return listOfNotNull(background.name, status, background.locked.takeUnless { owned }).map { it.miniMsg() }
    }

    private fun use(ctx: OverlayBook.Screen, background: ProfileBackground) {
        ctx.player.editProfile { copy(background = background.id) }
        ctx.refresh()
    }

    private fun padlock(background: ProfileBackground, area: Box): PlaneElement {
        val emote = Emotes.get(GuideAssets.LOCKED)
        return layout.emoteElement(
            emote, scaleOf(emote, area.h * PADLOCK_SIZE), area.x + area.w / 2, area.y + area.h / 2, anchorX = 0.5, anchorY = 0.5,
            depth = PADLOCK_DISTANCE, scaleWithDepth = true, id = "padlock:${background.id}",
        )
    }

    private fun scrollbar(state: BookState): List<PlaneElement> {
        if (state.maxScroll == 0.0) return emptyList()

        val (top, bottom, thumb) = listOf("top", "bottom", "thumb").map { Emotes.get("${GuideAssets.SCROLLBAR}_$it") }
        val area = p.scrollbar.box
        val upper = area.copy(h = area.h / 2)
        val pixel = upper.h / top.height
        val inset = SCROLLBAR_INSET * pixel
        val slider = artwork(thumb, area.copy(y = area.y + inset, h = thumb.height * pixel), GuideAssets.CHROME_DISTANCE)
        return listOf(
            artwork(top, upper, GuideAssets.CHROME_BACK_DISTANCE),
            artwork(bottom, upper.copy(y = area.y + upper.h), GuideAssets.CHROME_BACK_DISTANCE),
            slider.slide(state.scroll, dx = 0.0, dy = (area.h - 2 * inset - slider.height) / state.maxScroll),
        )
    }
}
