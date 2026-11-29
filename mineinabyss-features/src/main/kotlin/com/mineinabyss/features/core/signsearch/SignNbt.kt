package com.mineinabyss.features.core.signsearch

import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag

object SignNbt {
    private val SIGN_IDS = setOf("minecraft:sign", "minecraft:hanging_sign")

    fun signsIn(chunk: CompoundTag): List<SignText> = chunk.getListOrEmpty("block_entities")
        .filterIsInstance<CompoundTag>()
        .filter { it.getStringOr("id", "") in SIGN_IDS }
        .map { entity ->
            SignText(
                entity.getIntOr("x", 0), entity.getIntOr("y", 0), entity.getIntOr("z", 0),
                lines(entity.getCompoundOrEmpty("front_text")),
                lines(entity.getCompoundOrEmpty("back_text")),
            )
        }

    private fun lines(side: CompoundTag) = side.getListOrEmpty("messages").map(::textOf)

    private fun textOf(tag: Tag?): String = when (tag) {
        is StringTag -> tag.value
        is CompoundTag -> buildString {
            append(tag.getStringOr("text", ""))
            // Mixed-type NBT lists wrap plain strings as {"": value}
            append(tag.getStringOr("", ""))
            tag.get("extra")?.let { append(textOf(it)) }
        }
        is ListTag -> tag.joinToString("") { textOf(it) }
        else -> ""
    }
}
