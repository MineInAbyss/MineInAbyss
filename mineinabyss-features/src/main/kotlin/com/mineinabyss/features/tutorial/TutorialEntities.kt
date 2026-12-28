package com.mineinabyss.features.tutorial

import com.mineinabyss.deeperworld.datastructures.Region
import com.mineinabyss.features.helpers.ClientEntities
import com.mineinabyss.idofront.serialization.ColorSerializer
import com.mineinabyss.idofront.serialization.LocationAltSerializer
import com.mineinabyss.idofront.serialization.QuaternionfAltSerializer
import com.mineinabyss.idofront.serialization.Vector3fAltSerializer
import com.mineinabyss.idofront.textcomponents.miniMsg
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.EncodeDefault.Mode.NEVER
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f

interface TutorialContext {
    val firstJoinLocation: Location?
    val tutorialEntities: Long2ObjectOpenHashMap<ObjectArrayList<TutorialEntity>>
    val entry: TutorialRegion
    val exit: TutorialRegion
    val instances: TutorialInstances?

    fun enter(player: Player) {
        instances?.enter(player, entry.target) ?: player.teleportAsync(entry.target.toLocation(player.world))
    }
}

@Serializable
data class Tutorial(
    @EncodeDefault(NEVER) val firstJoinLocation: @Serializable(LocationAltSerializer::class) Location? = null,
    val tutorialEntities: List<TutorialEntity> = listOf(),
    val start: TutorialRegion = TutorialRegion(),
    val end: TutorialRegion = TutorialRegion(),
    @EncodeDefault(NEVER) val instances: TutorialInstancesConfig? = null,
)

@Serializable
data class TutorialRegion(
    val region: Region = Region(0,0,0,0,0,0),
    @SerialName("target") private val _target: String = "0,0,0",
    private val targetYaw: Float = 0f,
) {

    @Transient val target = _target.toLocation(Bukkit.getWorlds().first()).apply { yaw = targetYaw }

    private fun String.toLocation(world: World): Location {
        val (x,y,z) = this.replace(" ", "").split(",", limit = 3).map { it.toDoubleOrNull() ?: 0.0 }
        return Location(world, x, y, z)
    }
}

@Serializable
@SerialName("mineinabyss:tutorial_entity")
data class TutorialEntity(
    val location: @Serializable(LocationAltSerializer::class) Location,
    val text: String,
    @EncodeDefault(NEVER) val textOpacity: Byte = (-1).toByte(),
    @EncodeDefault(NEVER) val lineWidth: Int = 200,
    @EncodeDefault(NEVER) val backgroundColor: @Serializable(ColorSerializer::class) Color = Color.fromARGB(0, 0, 0, 0),
    @EncodeDefault(NEVER) val shadow: Boolean = true,
    @EncodeDefault(NEVER) val alignment: TextDisplay.TextAlignment = TextDisplay.TextAlignment.CENTER,
    @EncodeDefault(NEVER) val billboard: Display.Billboard = Display.Billboard.VERTICAL,
    @EncodeDefault(NEVER) val scale: @Serializable(Vector3fAltSerializer::class) Vector3f = Vector3f(1f, 1f, 1f),
    @EncodeDefault(NEVER) val leftRotation: @Serializable(QuaternionfAltSerializer::class) Quaternionf = Quaternionf(),
    @EncodeDefault(NEVER) val rightRotation: @Serializable(QuaternionfAltSerializer::class) Quaternionf = Quaternionf(),
    @EncodeDefault(NEVER) val seeThrough: Boolean = false,
) {
    @Transient
    private val entity = ClientEntities.textDisplay(location.world).also { nms ->
        nms.setPos(location.x, location.y, location.z)
        nms.setRot(location.yaw, location.pitch)
        val display = nms.bukkitEntity as TextDisplay
        display.text(text.miniMsg())
        display.textOpacity = textOpacity
        display.lineWidth = lineWidth
        display.backgroundColor = backgroundColor
        display.isShadowed = shadow
        display.isSeeThrough = seeThrough
        display.alignment = alignment
        display.billboard = billboard
        display.transformation = Transformation(Vector3f(), leftRotation, scale, rightRotation)
    }
    @Transient
    internal val id = entity.id
    @Transient
    private val packets = ClientEntities.spawn(entity)

    fun send(player: Player) = ClientEntities.send(player, packets)
}
