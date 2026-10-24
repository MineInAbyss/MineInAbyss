package com.mineinabyss.features.locks.display

import com.mineinabyss.features.helpers.ClientEntities
import com.mineinabyss.features.helpers.ClientPacket
import com.mojang.math.Transformation
import io.netty.buffer.Unpooled
import io.papermc.paper.adventure.PaperAdventure
import net.kyori.adventure.text.Component
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.Interaction
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.item.ItemStack
import org.bukkit.Color
import org.bukkit.World
import org.bukkit.util.BoundingBox
import org.joml.Quaternionf
import org.joml.Vector3d
import org.joml.Vector3f

internal object PadlockPackets {
    fun padlock(world: World, spot: PadlockSpot, item: ItemStack, scale: Float): Display.ItemDisplay =
        ClientEntities.itemDisplay(world).apply {
            setPos(spot.position.x, spot.position.y, spot.position.z)
            setRot(spot.rotation.x, spot.rotation.y)
            setTransformation(Transformation(spot.translation, spot.roll, Vector3f(scale), Quaternionf()))
            billboardConstraints = Display.BillboardConstraints.valueOf(spot.billboard.name)
            itemStack = item
            itemTransform = ItemDisplayContext.FIXED
        }

    fun item(world: World, id: Int, item: ItemStack): ClientPacket =
        ClientEntities.data(ClientEntities.itemDisplay(world).apply { itemStack = item }, id)

    /** Interaction boxes are square and grow up from their position, so this covers [box] from its bottom centre */
    fun hitbox(world: World, box: BoundingBox): Interaction = ClientEntities.interaction(world).apply {
        setPos(box.centerX, box.minY, box.centerZ)
        width = maxOf(box.widthX, box.widthZ).toFloat()
        height = box.height.toFloat()
        response = true
    }

    fun text(world: World, at: Vector3d, text: Component): Display.TextDisplay = ClientEntities.textDisplay(world).apply {
        setPos(at.x, at.y, at.z)
        billboardConstraints = Display.BillboardConstraints.CENTER
        setText(PaperAdventure.asVanilla(text))
        entityData.set(Display.TextDisplay.DATA_BACKGROUND_COLOR_ID, Color.fromARGB(0, 0, 0, 0).asARGB())
    }

    /** The packet only has a constructor taking a real entity, so it is decoded from its wire format instead */
    fun mount(vehicle: Int, passengers: IntArray): ClientboundSetPassengersPacket {
        val buf = FriendlyByteBuf(Unpooled.buffer())
        try {
            buf.writeVarInt(vehicle)
            buf.writeVarIntArray(passengers)
            return ClientboundSetPassengersPacket.STREAM_CODEC.decode(buf)
        } finally {
            buf.release()
        }
    }
}
