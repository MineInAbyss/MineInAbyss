package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.components.guidebook.MobRecord
import com.mineinabyss.features.guidebook.config.Completion
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideLayer
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.Placement
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.SpriteElement
import net.kyori.adventure.text.format.TextColor

private const val LAYER_TOP = 0.7
private const val TOTAL_TOP = 0.81
private const val BAR_HEIGHT = 0.03
private const val BAR_GAP = 0.006
private const val FRAME_DISTANCE = 2.1
private const val FILL_DISTANCE = 2.12
private const val SEAL_TOP = 0.35
private const val SEAL_HEIGHT = 0.28
private const val SEAL_DISTANCE = 2.12
private const val SEAL_ICON_DISTANCE = 2.11

/** Where the 686 by 20 pixel frame is open, reaching half a pixel under its line so no paper shows between them */
private val HOLE = Box(3.5 / 686, 4.0 / 20, 677.0 / 686, 12.5 / 20)

class BestiaryProgress(style: GuideStyle, images: GuideImages, content: GuideContent) : GuideWidgets(style, images, content) {
    private val config = content.bestiary.completion

    fun bars(layer: GuideLayer, records: Map<String, MobRecord>) =
        bar("layer_progress", LAYER_TOP, layer.colored, layer.color, content.completion(records, layer.id)) +
            bar("total_progress", TOTAL_TOP, "$title${config.total}", config.color, content.completion(records))

    private fun bar(id: String, top: Double, name: String, color: String, completion: Completion): List<PlaneElement> {
        if (completion.total == 0) return emptyList()

        val template = if (completion.isFull) config.complete else config.count
        val count = small(
            template
                .replace("{done}", "${completion.done}")
                .replace("{total}", "${completion.total}")
                .replace("{percent}", "${completion.percent}")
        )
        val share = completion.done.toDouble() / completion.total
        val frame = Box(l.leftX, top + lineHeight(s.small) + BAR_GAP, l.leftW, BAR_HEIGHT)
        val hole = Box(frame.x + frame.w * HOLE.x, frame.y + frame.h * HOLE.y, frame.w * HOLE.w * share, frame.h * HOLE.h)
        return column(l.leftX, top, l.leftW, small(name)) +
            column(l.leftX + l.leftW - count.width, top, count.width, count) +
            SpriteElement("$id:frame", Emotes.get(GuideAssets.PROGRESS_BAR), frame.at(FRAME_DISTANCE)) +
            fill(id, hole, color, completion.isFull)
    }

    /** Only the part before the brushed tip is stretched, and a full bar has no tip */
    private fun fill(id: String, area: Box, color: String, full: Boolean): List<PlaneElement> {
        val tint = TextColor.fromHexString(color)
        val tip = Emotes.get(GuideAssets.PROGRESS_FILL_TIP)
        val tipW = if (full) 0.0 else minOf(area.w, area.h * Emotes.width(tip) / tip.height / layout.aspect)
        val bodyW = area.w - tipW

        return listOfNotNull(
            SpriteElement("$id:fill", Emotes.get(GuideAssets.PROGRESS_FILL), area.copy(w = bodyW).at(FILL_DISTANCE), tint).takeIf { bodyW > 0 },
            SpriteElement("$id:tip", tip, area.copy(x = area.x + bodyW, w = tipW).at(FILL_DISTANCE), tint).takeIf { tipW > 0 },
        )
    }

    private fun Box.at(depth: Double) = Placement(x + w / 2, y + h / 2, w, h, depth)

    fun seal(layer: GuideLayer, records: Map<String, MobRecord>): List<PlaneElement> {
        if (!content.completion(records, layer.id).isFull) return emptyList()

        val w = SEAL_HEIGHT / layout.aspect
        val area = Box(l.rightX + l.rightW - w, SEAL_TOP, w, SEAL_HEIGHT)
        val icon = layer.whistle?.let(Emotes::find)?.let { emote ->
            val h = area.h * 0.3
            artwork(emote, area.copy(y = area.y + (area.h - h) / 2, h = h), SEAL_ICON_DISTANCE, id = "seal:icon")
        }
        return listOfNotNull(artwork(Emotes.get("advancement_special_completed"), area, SEAL_DISTANCE, id = "seal"), icon) +
            column(area.x, area.y + area.h, area.w, small(config.seal), center = true)
    }
}
