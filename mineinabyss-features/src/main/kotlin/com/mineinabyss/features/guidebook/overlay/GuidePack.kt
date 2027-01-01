package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.idofront.plugin.Plugins
import com.mineinabyss.packy.config.packy
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.div
import kotlin.io.path.exists
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.bukkit.plugin.Plugin

private const val MAIN = "minecraft:main"
private const val ASSETS = "assets/mineinabyss"

/** A uniform block lists its values in the order the shader in feat_uis declares them */
class GuidePack(private val style: GuideStyle, private val images: GuideImages, plugin: Plugin) {
    private val file = plugin.dataPath / "guidebook" / "pack.zip"
    private val layout = images.layout
    private val l = style.layout

    /** @return Whether Packy got a changed pack */
    fun publish(): Boolean {
        val pack = zip()
        val changed = !file.exists() || !file.readBytes().contentEquals(pack)
        if (changed) file.writeBytes(pack)
        if (!Plugins.isEnabled("Packy")) return false
        val template = packy.templates.find { it.path.toAbsolutePath().normalize() == file.toAbsolutePath().normalize() }
            ?: error("Packy has no template for $file, add one to its templates.yml")
        if (changed) with(template.loadTrigger) { template.refreshTemplate() }
        return changed
    }

    private fun zip(): ByteArray {
        val shown = images.images.values + images.backgrounds.values
        val chains = mapOf(GuideAssets.PAGE to chain(), GuideAssets.MAP to chain(map = true), GuideAssets.GALLERY to chain(gallery = true)) +
            shown.associate { it.texture.name to chain(it) }
        val textures = shown.map { it.texture } + images.page + images.map
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.setLevel(Deflater.NO_COMPRESSION)
            fun entry(path: String, content: ByteArray) {
                // A fixed time keeps an unchanged pack byte for byte the same
                zip.putNextEntry(ZipEntry(path).apply { time = 0 })
                zip.write(content)
                zip.closeEntry()
            }
            chains.forEach { (name, chain) -> entry("$ASSETS/post_effect/overlay/guidebook/$name.json", chain.toString().toByteArray()) }
            textures.forEach { entry("$ASSETS/textures/effect/guidebook/${it.name}.png", it.file.readBytes()) }
        }
        return bytes.toByteArray()
    }

    private fun chain(image: GuideImage? = null, map: Boolean = false, gallery: Boolean = false) = buildJsonObject {
        putJsonObject("targets") {
            putJsonObject("swap") {}
            putJsonObject("blurred") {}
            putJsonObject("scroll") { size(2) }
            if (map) putJsonObject("fog") { size(GuideMap.BANDS + 1) }
        }
        putJsonArray("passes") {
            scan()
            if (map) fogScan()
            blur()
            fill()
            page(image, gallery)
            if (map) map()
            pass("minecraft:post/blit", listOf(target("In", if (map) "blurred" else "swap")), MAIN, "BlitConfig", "ColorModulate" to listOf(1.0, 1.0, 1.0, 1.0))
        }
    }

    private fun JsonArrayBuilder.scan() = pass(
        "mineinabyss:post/guidebook_scan", listOf(target("In", MAIN), depth()), "scroll", "ScanConfig",
        "Scale" to layout.scale,
        "ScanY" to GuideAssets.MARKER_Y,
        "Near" to GuideAssets.CAMERA_NEAR,
        "Cutoff" to GuideAssets.SHADER_CUTOFF,
        "ScanRange" to listOf(GuideAssets.MARKER_X - GuideAssets.MARKER_REACH - GuideAssets.SCAN_MARGIN, GuideAssets.MARKER_X + GuideAssets.SCAN_MARGIN),
        "PageAspect" to layout.aspect,
        "MarkerDistance" to GuideAssets.MARKER_DISTANCE,
    )

    private fun JsonArrayBuilder.fogScan() = pass(
        "mineinabyss:post/guidebook_fogscan", listOf(target("In", MAIN), depth(), target("Scroll", "scroll")), "fog", "FogScanConfig",
        "Scale" to layout.scale,
        "PageAspect" to layout.aspect,
        "Near" to GuideAssets.CAMERA_NEAR,
        "MarkerDistance" to GuideAssets.MARKER_DISTANCE,
        "RowY" to GuideMap.Fog.ROW_Y,
        "RefX" to GuideMap.Fog.REFERENCE_X,
        "SlotX" to GuideMap.Fog.START_X,
        "SlotWidth" to GuideMap.Fog.SLOT_W,
        "HighlightY" to GuideMap.Highlight.TOP,
        "HighlightX" to GuideMap.Highlight.X,
        "HighlightStep" to GuideMap.Highlight.STEP,
        "FogDepthSpan" to GuideMap.Fog.DEPTH_SPAN,
    )

    private fun JsonArrayBuilder.blur() = pass(
        "mineinabyss:post/guidebook_blur", listOf(target("In", MAIN, bilinear = true), depth(), target("Scroll", "scroll")), "swap", "BlurConfig",
        "BlurDir" to listOf(1.0, 0.0),
        "Radius" to GuideAssets.BLUR_RADIUS,
        "Near" to GuideAssets.CAMERA_NEAR,
        "Cutoff" to GuideAssets.SHADER_CUTOFF,
        "ContentNear" to GuideAssets.CONTENT_NEAR,
    )

    private fun JsonArrayBuilder.fill() = pass(
        "mineinabyss:post/guidebook_fill", listOf(target("In", "swap"), target("Main", MAIN), depth(), target("Scroll", "scroll")), "blurred", "FillConfig",
        "Radius" to GuideAssets.BLUR_RADIUS,
        "Near" to GuideAssets.CAMERA_NEAR,
        "Cutoff" to GuideAssets.SHADER_CUTOFF,
    )

    private fun JsonArrayBuilder.page(image: GuideImage?, gallery: Boolean) {
        val animation = image?.animation
        val painted = image?.painted == true
        val rightClip = when {
            painted -> l.profile.gallery.run { listOf(y, y + h) }
            gallery -> l.bestiary.gallery.run { listOf(y, y + h) }
            else -> listOf(l.clipTop, l.clipBottom)
        }
        val inputs = listOf(
            target("In", MAIN), depth(), target("Blur", "blurred"), target("Scroll", "scroll"),
            texture("Page", images.page),
            texture("Image", image?.texture ?: images.page, bilinear = !painted),
        )
        pass(
            "mineinabyss:post/guidebook_page", inputs, "swap", "OverlayConfig",
            "Scale" to layout.scale,
            "Near" to GuideAssets.CAMERA_NEAR,
            "Cutoff" to GuideAssets.SHADER_CUTOFF,
            "NearCutoff" to GuideAssets.UNCLIPPED_NEAR,
            "Clip" to listOf(l.clipTop, l.clipBottom),
            "RightClip" to rightClip,
            "MarkerWidth" to GuideAssets.markerWidth(layout),
            "MarkerRate" to GuideAssets.MARKER_RATE,
            "Rect" to (image?.rect ?: Box(0.0, 0.0, 0.0, 0.0)).run { listOf(x, y, w, h) },
            "Grid" to listOf(animation?.columns ?: 1, animation?.rows ?: 1),
            "Frames" to (animation?.frames ?: if (image == null) 0 else 1),
            "Fps" to (animation?.fps ?: 0.0),
            "MarkerDistance" to GuideAssets.MARKER_DISTANCE,
            "ScanSpan" to GuideAssets.MARKER_REACH + 2 * GuideAssets.SCAN_MARGIN,
            "ContentNear" to GuideAssets.CONTENT_NEAR,
            "FogDepthSpan" to GuideMap.Fog.DEPTH_SPAN,
            "BehindPage" to GuideAssets.BEHIND_PAGE_FROM,
            "CoverWidth" to l.coverWidth,
            "Painted" to if (painted) 1 else 0,
            "ClipFade" to 0.0,
            "BlurredFrom" to GuideAssets.BLURRED_FROM,
            "ContentBlur" to if (gallery) l.bestiary.blur else 0.0,
            "InkTo" to GuideAssets.INK_TO,
            "Ink" to if (gallery) l.bestiary.ink else 0.0,
        )
    }

    private fun JsonArrayBuilder.map() {
        val m = style.map
        val inputs = listOf(target("In", "swap"), depth(), target("Scroll", "scroll"), target("Fog", "fog"), texture("Map", images.map))
        pass(
            "mineinabyss:post/guidebook_map", inputs, "blurred", "MapConfig",
            "Scale" to layout.scale,
            "PageAspect" to layout.aspect,
            "Near" to GuideAssets.CAMERA_NEAR,
            "NearCutoff" to GuideAssets.UNCLIPPED_NEAR,
            "Rect" to listOf(m.x, m.y, m.w, m.h),
            "EdgesA" to m.edges.take(4),
            "EdgesB" to m.edges.drop(4),
            "MarkerDistance" to GuideAssets.MARKER_DISTANCE,
            "ContentNear" to GuideAssets.CONTENT_NEAR,
            "FogDepthSpan" to GuideMap.Fog.DEPTH_SPAN,
        )
    }

    private fun JsonObjectBuilder.size(width: Int) {
        put("width", width)
        put("height", 1)
    }

    private fun target(sampler: String, target: String, bilinear: Boolean = false) = buildJsonObject {
        put("sampler_name", sampler)
        put("target", target)
        if (bilinear) put("bilinear", true)
    }

    private fun depth() = buildJsonObject {
        put("sampler_name", "Depth")
        put("target", MAIN)
        put("use_depth_buffer", true)
    }

    private fun texture(sampler: String, texture: Texture, bilinear: Boolean = true) = buildJsonObject {
        put("sampler_name", sampler)
        put("location", "mineinabyss:guidebook/${texture.name}")
        put("width", texture.width)
        put("height", texture.height)
        put("bilinear", bilinear)
    }

    private fun JsonArrayBuilder.pass(shader: String, inputs: List<JsonObject>, output: String, block: String, vararg uniforms: Pair<String, Any>) = addJsonObject {
        put("vertex_shader", "minecraft:core/screenquad")
        put("fragment_shader", shader)
        putJsonArray("inputs") { inputs.forEach(::add) }
        put("output", output)
        putJsonObject("uniforms") {
            putJsonArray(block) {
                uniforms.forEach { (name, value) ->
                    addJsonObject {
                        put("name", name)
                        if (value is List<*>) {
                            put("type", "vec${value.size}")
                            putJsonArray("value") { value.forEach { add((it as Number).toDouble()) } }
                        } else {
                            put("type", "float")
                            put("value", (value as Number).toDouble())
                        }
                    }
                }
            }
        }
    }
}
