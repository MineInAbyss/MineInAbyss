package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.components.playerprofile.PlayerProfile
import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.config.BestiaryConfig
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.ProfileConfig
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.PlaneLayout
import java.io.DataInputStream
import java.nio.file.Path
import kotlin.io.path.div
import kotlin.io.path.inputStream
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.nameWithoutExtension
import org.bukkit.plugin.Plugin

class Texture(val name: String, val file: Path, val width: Int, val height: Int)

/** @property painted Drawn as paint on the paper, cut to the shape of its rect and never scrolled */
class GuideImage(val texture: Texture, val rect: Box, val animation: GuideStyle.Animation? = null, val painted: Boolean = false)

/** Everything in guidebook/textures, where page.png is the book, map.png the layer map and the rest are images a page can show */
class GuideImages(style: GuideStyle, bestiary: BestiaryConfig, profile: ProfileConfig, plugin: Plugin) {
    private val folder = plugin.dataPath / "guidebook" / "textures"
    private val textures = folder.takeIf { it.isDirectory() }?.listDirectoryEntries("*.png")?.sorted()
        ?.associate { it.nameWithoutExtension to read(it) }
        .orEmpty()

    val page = required(GuideAssets.PAGE)
    val map = required(GuideAssets.MAP)
    val layout = PlaneLayout(aspect = page.width.toDouble() / page.height, scale = style.layout.bookHeight)

    private val cards = bestiary.mobs.mapNotNullTo(mutableSetOf()) { it.card }
    val images = (textures - GuideAssets.PAGE - GuideAssets.MAP).mapValues { (id, texture) ->
        val l = style.layout
        val animation = style.animations[id]
        val frameW = texture.width.toDouble() / (animation?.columns ?: 1)
        val frameH = texture.height.toDouble() / (animation?.rows ?: 1)
        val (x, y, w) = if (id in cards) Triple(l.card.x, l.card.y, l.card.w) else Triple(l.rightX, l.top, l.rightW)
        GuideImage(texture, Box(x, y, w, w * layout.aspect * frameH / frameW), animation)
    }

    val backgrounds = profile.backgrounds.entries.mapNotNull { background ->
        val file = Emotes.find(background.id)?.let(Emotes::file)
            ?: return@mapNotNull null.also { abyss.logger.w("Guidebook background ${background.id} has no emote with a texture") }
        val texture = read(file.toPath(), GuideAssets.background(background.id))
        background.id to GuideImage(texture, style.layout.profile.picture.box, painted = true)
    }.toMap()

    fun backgroundOf(profile: PlayerProfile) = profile.background.takeIf { it in backgrounds } ?: backgrounds.keys.firstOrNull()

    fun height(id: String) = images[id]?.rect?.h

    private fun required(name: String) = textures[name] ?: error("The guidebook needs $name.png in $folder")

    private fun read(file: Path, name: String = file.nameWithoutExtension) = DataInputStream(file.inputStream()).use {
        // A PNG keeps its width and height as two ints after the 8 byte signature and the 8 byte IHDR chunk header
        it.skipBytes(16)
        Texture(name, file, it.readInt(), it.readInt())
    }
}
