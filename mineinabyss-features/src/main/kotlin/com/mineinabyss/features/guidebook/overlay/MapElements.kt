package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.PlaneLayout
import com.mineinabyss.features.overlay.PlaneView
import com.mineinabyss.features.overlay.shownTo
import com.mineinabyss.idofront.spawning.spawn
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay

object GuideMap {
    val EFFECT = GuideAssets.effect(GuideAssets.MAP)

    /** The map shaders take the band edges as two vec4 and keep one fog slot per band */
    const val BANDS = 7

    /**
     * How far a band's marker stands in front of the reference marker is how much of its fog is left.
     * Encoded in depth because a position in the slot would give a reveal only a few dozen steps
     * @property REFERENCE_X Markers in the far left of the row were not picked up in game
     * @property DEPTH_SPAN The server only sends moves of more than about 0.003 blocks, a reveal has to beat that every tick
     */
    object Fog {
        const val ROW_Y = 0.95
        const val REFERENCE_X = 0.3
        const val START_X = 0.34
        const val SLOT_W = 0.075
        const val SLOT_INSET = 0.004
        const val DEPTH_SPAN = 0.4

        fun x(band: Int) = START_X + band * SLOT_W + SLOT_INSET
        fun depth(value: Double) = GuideAssets.MARKER_DISTANCE - (1 - value.coerceIn(0.0, 1.0)) * DEPTH_SPAN
    }

    /** The lit band is whichever slot holds the marker */
    object Highlight {
        const val X = 0.5
        const val TOP = 0.16
        const val STEP = 0.06

        fun y(band: Int) = TOP + band * STEP
    }
}

/**
 * A glyph whose position or depth the map shaders read.
 * Has to sit over the opaque book, over the blurred world it would show through the blur
 * @property flat A billboard off the screen center turns towards the eye, which tilts its depth across the glyph
 */
abstract class MapSignal(override val key: String, layout: PlaneLayout, private val flat: Boolean, private val moveTicks: Int = 0) : PlaneElement {
    private val emote = GuideAssets.marker
    override val width = GuideAssets.markerWidth(layout)
    override val height = GuideAssets.markerHeight(layout)
    protected open val depth get() = GuideAssets.MARKER_DISTANCE

    private var display: TextDisplay? = null
    private var view: PlaneView? = null

    private fun origin(view: PlaneView): Location {
        val baseline = view.layout.glyphRow(emote.ascent, emote.height, GuideAssets.MARKER_SCALE)
        return view.at(x + width / 2, y + height + baseline, depth).apply {
            if (flat) direction = view.eye.direction.multiply(-1)
        }
    }

    override fun spawn(player: Player, view: PlaneView) {
        this.view = view
        display = origin(view).spawn<TextDisplay> {
            text(Emotes.component(emote))
            isShadowed = false
            isSeeThrough = false
            isDefaultBackground = false
            backgroundColor = Color.fromARGB(0, 0, 0, 0)
            billboard = if (flat) Display.Billboard.FIXED else Display.Billboard.CENTER
            brightness = Display.Brightness(15, 15)
            teleportDuration = moveTicks
            isPersistent = false
            isVisibleByDefault = false
            transformation = transformation.apply { scale.set(view.scale(GuideAssets.MARKER_SCALE)) }
        }.shownTo(player)
    }

    override fun adopt(old: PlaneElement, view: PlaneView): Boolean {
        val previous = old as? MapSignal ?: return false
        this.view = view
        display = previous.display?.takeIf { it.isValid }?.apply { teleport(origin(view)) } ?: return false
        previous.display = null
        return true
    }

    protected fun moved() {
        view?.let { display?.teleport(origin(it)) }
    }

    override fun remove() {
        display?.remove()
        display = null
    }
}

class FogSignal(layout: PlaneLayout, val band: Int, private var progress: Double) : MapSignal("signal:fog:$band", layout, flat = true, moveTicks = 1) {
    override val x = GuideMap.Fog.x(band)
    override val y = GuideMap.Fog.ROW_Y - height / 2
    override val depth get() = GuideMap.Fog.depth(progress)

    fun set(progress: Double) {
        if (progress == this.progress) return
        this.progress = progress
        moved()
    }
}

class FogReference(layout: PlaneLayout) : MapSignal("signal:reference", layout, flat = true) {
    override val x = GuideMap.Fog.REFERENCE_X
    override val y = GuideMap.Fog.ROW_Y - height / 2
}

/** Moves at once, sliding would light every band it passes */
class BandHighlight(layout: PlaneLayout, private var band: Int) : MapSignal("signal:highlight", layout, flat = false) {
    override val x = GuideMap.Highlight.X - width / 2
    override val y get() = GuideMap.Highlight.y(band) - height / 2

    fun select(band: Int) {
        if (band == this.band) return
        this.band = band
        moved()
    }
}

class MapBandElement(
    band: Int,
    override val hitBox: Box,
    override val label: String,
    private val onHover: (Boolean) -> Unit,
    override val onClick: () -> Unit,
) : PlaneElement {
    override val key = "band:$band"
    override val x get() = hitBox.x
    override val y get() = hitBox.y
    override val width get() = hitBox.w
    override val height get() = hitBox.h

    override fun spawn(player: Player, view: PlaneView) {}
    override fun adopt(old: PlaneElement, view: PlaneView) = false
    override fun hover(on: Boolean) = onHover(on)
    override fun remove() {}
}
