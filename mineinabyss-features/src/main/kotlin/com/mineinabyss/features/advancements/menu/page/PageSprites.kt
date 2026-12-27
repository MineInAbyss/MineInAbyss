package com.mineinabyss.features.advancements.menu.page

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import org.bukkit.entity.TextDisplay
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.abs


class PageSprites(glyphs: Glyphs, private val newDisplay: () -> TextDisplay) {
    private val order = newDisplay().apply {
        val fonts = DRAW_ORDER.map { font ->
            Component.text(glyphs.inFont(font).joinToString("") { it.text }).font(Key.key("exp", font))
        }
        text(Component.textOfChildren(*fonts.toTypedArray()))
        lineWidth = Int.MAX_VALUE
        textOpacity = PageArea.NO_CLIP.toByte()
        transformation = HIDDEN
    }

    private inner class Sprite {
        val display = newDisplay()
        private var sent: Picture? = null
        private var sentScroll = Double.NaN
        private var sentClip = 0

        fun restart() {
            sent = null
        }

        fun show(picture: Picture, scroll: Double, clip: Int) {
            val last = sent
            val cutOff = if (picture.scrolls) clip else PageArea.NO_CLIP
            if (picture == last && cutOff == sentClip && (scroll == sentScroll || !picture.scrolls)) return
            val isBackground = picture.layer == PageLayer.BACKGROUND
            if (last == null || last.glyph != picture.glyph || last.color != picture.color || cutOff != sentClip) {
                val color = if (isBackground) cutOff shl 16 or BACKGROUND_MARKER else picture.color
                display.text(
                    Component.text(picture.glyph.text, TextColor.color(color)).font(Key.key("exp", picture.glyph.font))
                )
                display.textOpacity = (if (isBackground) 255 else cutOff).toByte()
            }
            display.interpolationDuration = if (last == null) 0 else 2
            display.interpolationDelay = 0
            display.transformation = picture.transformation(scroll)
            sent = picture
            sentScroll = scroll
            sentClip = cutOff
        }

        fun hide() {
            display.interpolationDuration = 0
            display.interpolationDelay = 0
            display.transformation = HIDDEN
            restart()
        }
    }

    private val shown = HashMap<Any, Sprite>()
    private val free = ArrayDeque<Sprite>()

    fun show(pictures: Map<Any, Picture>, area: PageArea, scroll: Double) {
        val middle = PageArea.SCREEN_HEIGHT / 2
        val visible = pictures.filterValues {
            val reach = (abs(it.u.y) + abs(it.v.y)) / 2 + area.seen.h / 2 + MARGIN
            !it.scrolls || abs(it.center.y - scroll - middle) < reach
        }
        val gone = shown.keys.filter { it !in visible }
        gone.forEach { free += shown.remove(it)!!.also { sprite -> sprite.restart() } }
        for ((key, picture) in visible) {
            shown.getOrPut(key) { free.removeLastOrNull() ?: Sprite() }.show(picture, scroll, area.clip)
        }
        hideFree()
    }

    private val hidden = HashSet<Sprite>()

    private fun hideFree() {
        hidden.retainAll(free.toSet())
        for (sprite in free) if (hidden.add(sprite)) sprite.hide()
    }

    fun remove() {
        order.remove()
        (shown.values + free).forEach { it.display.remove() }
    }

    private companion object {
        val DRAW_ORDER = listOf("faint", "shadow", "line", "frame", "icon").map { "menu_page_$it" }
        val HIDDEN = Transformation(Vector3f(), Quaternionf(), Vector3f(), Quaternionf())

        const val BACKGROUND_MARKER = 0x0001FD

        const val MARGIN = 160.0
    }
}
