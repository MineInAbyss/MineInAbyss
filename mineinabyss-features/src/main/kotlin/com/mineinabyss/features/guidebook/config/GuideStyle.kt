package com.mineinabyss.features.guidebook.config

import com.mineinabyss.features.guidebook.overlay.GuideMap
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.OverlaySounds
import com.mineinabyss.idofront.serialization.DurationSerializer
import com.mineinabyss.idofront.serialization.KeySerializer
import com.mineinabyss.idofront.time.inWholeTicks
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.EncodeDefault.Mode
import kotlinx.serialization.Serializable
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.format.TextColor

private typealias SoundKey = @Serializable(KeySerializer::class) Key
private typealias SerialDuration = @Serializable(DurationSerializer::class) Duration

/**
 * Positions are page units over the spread, 0 to 1 across and down.
 * Scales are text display scales, relative to the page
 * @property animations Sprite sheets in guidebook/textures by file name
 */
@Serializable
class GuideStyle(
    val scales: Scales = Scales(),
    val colors: Colors = Colors(),
    val layout: Layout = Layout(),
    val input: Input = Input(),
    val sounds: Sounds = Sounds(),
    val reveal: Reveal = Reveal(),
    val text: Text = Text(),
    val map: MapArt = MapArt(),
    val animations: Map<String, Animation> = emptyMap(),
) {
    @Serializable
    class Scales(
        val heading: Float = 0.55f,
        val subheading: Float = 0.5f,
        val body: Float = 0.4f,
        val small: Float = 0.35f,
        val image: Float = 0.32f,
        val tab: Float = 0.2f,
        val backTag: Float = 0.2f,
        val whistleHover: Float = 1.6f,
        val compact: Float = 0.3f,
        val button: Float = 0.45f,
        val name: Float = 0.44f,
    )

    @Serializable
    class Colors(
        val ink: String = "#2a2a2a",
        val title: String = "#4a2a10",
        val link: String = "#1a3a8a",
        val muted: String = "#6a6a6a",
        val danger: String = "#8b1a1a",
        val starEmpty: String = "#c9b99a",
        val dimmed: String = "#a8a8a8",
        val marked: String = "#2a7a2a",
        val summary: String = "#3a3a3a",
        val smudge: String = "#221612",
        val stamp: String = "#9e221e",
        val scrollbar: String = "#b9804a",
    ) {
        init {
            requireColors(ink, title, link, muted, danger, starEmpty, dimmed, marked, summary, smudge, stamp, scrollbar)
        }
    }

    /**
     * @property bookHeight Share of the screen height
     * @property coverWidth Width of the book cover at the side edges of page.png
     * @property blockGap In lines of the block's scale, as is compactGap
     * @property headingGap Offset from top, as is placesTop
     */
    @Serializable
    class Layout(
        val bookHeight: Double = 0.68,
        val top: Double = 0.13,
        val leftX: Double = 0.075,
        val leftW: Double = 0.38,
        val rightX: Double = 0.535,
        val rightW: Double = 0.38,
        val clipTop: Double = 0.09,
        val clipBottom: Double = 0.94,
        val coverWidth: Double = 0.02,
        val blockGap: Double = 0.5,
        val compactGap: Double = 0.4,
        val headingGap: Double = 0.13,
        val imageGap: Double = 0.04,
        val layerColumnW: Double = 0.18,
        val columnGap: Double = 0.02,
        val tabSpacing: Double = 0.03,
        val tabOverlap: Double = 0.03,
        val slotGap: Double = 0.01,
        val placesTop: Double = 0.1,
        val scrollMargin: Double = 0.01,
        val profile: Profile = Profile(),
        val bestiary: Bestiary = Bestiary(),
        val mapIcons: MapIcons = MapIcons(),
        val backTag: BackTag = BackTag(),
    ) {
        init {
            require(bookHeight > 0 && bookHeight <= 1) { "Guidebook bookHeight must be above 0 and at most 1" }
            require(clipTop < clipBottom) { "Guidebook clipTop must be above clipBottom" }
        }
    }

    /**
     * @property whistleSize Height, the width follows the texture, as does rankSize
     * @property slot The first equipment slot, the others follow below it
     * @property bottom The purse starts at its left and the buttons end at its right
     */
    @Serializable
    class Profile(
        val picture: Slot = Slot(0.05, 0.055, 0.415, 0.885),
        val nameplate: Slot = Slot(0.069, 0.1, 0.377, 0.0855),
        val nameplatePadding: Double = 0.024,
        val whistleSize: Double = 0.058,
        val rankSize: Double = 0.038,
        val figure: Slot = Slot(0.1216, 0.265, 0.18, 0.515),
        val slot: Slot = Slot(0.389, 0.205, 0.045, 0.09),
        val slotGap: Double = 0.008,
        val itemFill: Double = 0.65,
        val bottom: Slot = Slot(0.081, 0.818, 0.353, 0.09),
        val cornerTop: Double = 0.085,
        val cornerSize: Double = 0.086,
        val titleTop: Double = 0.099,
        val contentTop: Double = 0.185,
        val rowHeight: Double = 0.05,
        val sectionGap: Double = 0.02,
        val gallery: Slot = Slot(0.535, 0.18, 0.38, 0.75),
        val galleryColumns: Int = 3,
        val galleryGap: Double = 0.011,
        val scrollbar: Slot = Slot(0.934, 0.122, 0.008, 0.756),
    ) {
        init {
            require(galleryColumns > 0) { "Guidebook galleryColumns must be positive" }
        }
    }

    /**
     * @property columnGap In page widths, rowGap is in page heights
     * @property stamp Height of the one on a recorded creature, the width follows the texture
     * @property ink How much of a creature and the paper the stamp covers, from 0 to 1
     * @property blur Of creatures without a name yet, in page heights
     */
    @Serializable
    class Bestiary(
        val gallery: Slot = Slot(0.535, 0.215, 0.38, 0.71),
        val columns: Int = 4,
        val rows: Int = 4,
        val columnGap: Double = 0.0104,
        val rowGap: Double = 0.033,
        val stamp: Double = 0.165,
        val ink: Double = 0.55,
        val blur: Double = 0.0055,
        val scrollbar: Slot = Slot(0.9295, 0.122, 0.008, 0.756),
    ) {
        init {
            require(columns > 0 && rows > 0) { "Guidebook bestiary columns and rows must be positive" }
        }
    }

    @Serializable
    class Slot(val x: Double, val y: Double, val w: Double, val h: Double) {
        val box get() = Box(x, y, w, h)
    }

    /** @property edges Where each band of the map starts and the last one ends, from 0 at the top of the texture to 1 at its bottom */
    @Serializable
    class MapArt(
        val x: Double = 0.0789,
        val y: Double = 0.13,
        val w: Double = 0.3721,
        val h: Double = 0.8,
        val edges: List<Double> = listOf(0.0, 0.0735, 0.1645, 0.252, 0.546, 0.8694, 0.9328, 1.0),
    ) {
        init {
            require(edges.size == GuideMap.BANDS + 1) { "The guidebook map has ${GuideMap.BANDS} bands and needs ${GuideMap.BANDS + 1} edges, got ${edges.size}" }
            require(edges == edges.sorted()) { "Guidebook map edges must run from top to bottom" }
        }

        fun top(band: Int) = y + edges[band] * h
        fun bottom(band: Int) = y + edges[band + 1] * h
    }

    /** @property columns Frames per row of the sheet, read left to right from the top */
    @Serializable
    class Animation(val frames: Int, val columns: Int, val fps: Double) {
        init {
            require(frames > 0 && columns > 0 && fps > 0) { "Guidebook animations need positive frames, columns and fps" }
        }

        val rows get() = (frames + columns - 1) / columns
    }

    @Serializable
    class MapIcons(val gap: Double = 0.008, val width: Double = 0.03, val hereWidth: Double = 0.027)

    /** Offsets from the bottom right corner of the book */
    @Serializable
    class BackTag(val x: Double = 0.03, val y: Double = 0.026)

    /**
     * @property figureDrag Figure degrees per degree of head turn
     * @property figureSpin Figure degrees per scroll notch
     * @property figureTurn Yaw the figure starts at
     */
    @Serializable
    class Input(
        val scrollStep: Double = 0.08,
        val figureDrag: Float = 2f,
        val figureSpin: Float = 15f,
        val figureTurn: Float = -20f,
    )

    @Serializable
    class Reveal(
        val duration: SerialDuration = 2.5.seconds,
        val hold: SerialDuration = 1.seconds,
        val stagger: SerialDuration = 1.5.seconds,
    ) {
        val durationTicks get() = duration.inWholeTicks.coerceAtLeast(1)
    }

    /**
     * @property hereMarker Empty to hide.
     *   Object glyphs like heads are tinted by the text colour
     */
    @Serializable
    class Text(
        val back: String = "Back",
        val close: String = "Close",
        val checked: String = "☑",
        val unchecked: String = "☐",
        val unknown: String = "☐",
        val hereMarker: String = "<white><head:{player}>",
    )

    @Serializable
    class Sounds(
        @EncodeDefault(Mode.NEVER) val open: SoundKey? = Key.key("item.book.page_turn"),
        @EncodeDefault(Mode.NEVER) val close: SoundKey? = Key.key("item.book.put"),
        @EncodeDefault(Mode.NEVER) val page: SoundKey? = Key.key("item.book.page_turn"),
        @EncodeDefault(Mode.NEVER) val click: SoundKey? = Key.key("ui.button.click"),
        val volume: Float = 0.6f,
    ) {
        val overlay get() = OverlaySounds(open, close, click, volume)
    }
}

internal fun requireColors(vararg colors: String) = colors.forEach {
    require(TextColor.fromHexString(it) != null) { "Colour must be #rrggbb, got $it" }
}

internal fun requireUniqueIds(kind: String, ids: List<String>) =
    require(ids.distinct().size == ids.size) { "Guidebook $kind ids must be unique" }
