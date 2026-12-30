package com.mineinabyss.features.guidebook.config

import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.overlay.GuideMap
import com.mineinabyss.idofront.textcomponents.miniMsg
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.EncodeDefault.Mode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import net.kyori.adventure.text.format.NamedTextColor

/** @property ownColor Replaces the one the layer config gives the layer's name */
@Serializable
class GuideLayer(
    val id: String,
    val name: String,
    @EncodeDefault(Mode.NEVER) @SerialName("color") private val ownColor: String? = null,
    @EncodeDefault(Mode.NEVER) @SerialName("label") private val shortLabel: String? = null,
    @EncodeDefault(Mode.NEVER) val whistle: String? = null,
    @EncodeDefault(Mode.NEVER) val secret: Boolean = false,
) {
    val label get() = shortLabel ?: name
    val color by lazy { ownColor ?: (configColor() ?: NamedTextColor.DARK_GRAY).asHexString() }

    init {
        ownColor?.let { requireColors(it) }
    }

    private fun configColor() = abyss.layers.worldManager.layers.values.firstOrNull { it.id == id }?.name?.miniMsg()?.color()
}

/** @property layers Top to bottom, the index is the map band the layer covers */
@Serializable
class LayersGuideConfig(
    val title: String = "Locations",
    val layers: List<GuideLayer> = emptyList(),
    val unknownLayer: String = "???",
    val emptyLayer: String = "<i>Nothing recorded here yet.",
    val noDescription: String = "<i>Nothing written yet.",
    val mark: String = "◇ Mark on locator bar",
    val unmark: String = "◆ Remove from locator bar",
    val markedPrefix: String = "◆ ",
    val tooFar: String = "That place is too far from here to mark, get closer first.",
    val stationDescription: String = "Okibo line station.",
) {
    init {
        require(layers.size <= GuideMap.BANDS) { "The layer map has ${GuideMap.BANDS} bands, got ${layers.size} layers" }
    }
}
