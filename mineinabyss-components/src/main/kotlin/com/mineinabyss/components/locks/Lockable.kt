package com.mineinabyss.components.locks

import com.mineinabyss.idofront.serialization.Vector3dSerializer
import com.mineinabyss.idofront.serialization.Vector3fAltSerializer
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.EncodeDefault.Mode.NEVER
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.bukkit.entity.Display
import org.joml.Vector3d
import org.joml.Vector3f

@Serializable
enum class LockMode { ACCESS, BREAK_ONLY }

/**
 * Nexo furniture and custom blocks are only lockable with this on their prefab.
 * Offsets are in blocks from the furniture's or block's origin, written like Nexo hitbox offsets and turned with the furniture the same way
 *
 * @property padlock null to place the padlock the same way as for other blocks without a front
 * @property hitbox null to use the furniture's own hitboxes, or the block
 * @property infoOffset null to show the lock info just above the hitbox
 */
@Serializable
@SerialName("mineinabyss:lockable")
class Lockable(
    @EncodeDefault(NEVER) val mode: LockMode = LockMode.ACCESS,
    @EncodeDefault(NEVER) val padlock: Padlock? = null,
    @EncodeDefault(NEVER) val hitbox: Hitbox? = null,
    @EncodeDefault(NEVER) val infoOffset: @Serializable(Vector3dSerializer::class) Vector3d? = null,
) {
    @Serializable
    class Padlock(
        val offset: @Serializable(Vector3fAltSerializer::class) Vector3f,
        @EncodeDefault(NEVER) val billboard: Display.Billboard = Display.Billboard.FIXED,
        @EncodeDefault(NEVER) val yaw: Float = 0f,
        @EncodeDefault(NEVER) val scale: Float? = null,
    )

    @Serializable
    class Hitbox(
        val size: @Serializable(Vector3fAltSerializer::class) Vector3f,
        @EncodeDefault(NEVER) val offset: @Serializable(Vector3fAltSerializer::class) Vector3f = Vector3f(),
    )
}
