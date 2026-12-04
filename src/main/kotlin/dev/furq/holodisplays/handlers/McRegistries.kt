package dev.furq.holodisplays.handlers

import net.minecraft.core.Registry
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.entity.EntityType
import net.minecraft.world.item.Item
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.state.BlockState
import java.util.concurrent.ConcurrentHashMap
import net.minecraft.resources.ResourceLocation

typealias McId = ResourceLocation

internal object McRegistries {

    private val itemCache = ConcurrentHashMap<String, Item>()
    private val blockCache = ConcurrentHashMap<String, Block>()
    private val entityTypeCache = ConcurrentHashMap<String, EntityType<*>>()

    fun parseId(raw: String?): McId? =
        raw?.let { ResourceLocation.tryParse(it) }

    fun itemExists(id: McId?) = exists(BuiltInRegistries.ITEM, id)
    fun blockExists(id: McId?) = exists(BuiltInRegistries.BLOCK, id)
    fun entityTypeExists(id: McId?) = exists(BuiltInRegistries.ENTITY_TYPE, id)

    private fun <T : Any> exists(registry: Registry<T>, id: McId?): Boolean {
        if (id == null) return false
        return registry.containsKey(id)
    }

    fun getItemOrThrow(id: String): Item = itemCache.getOrPut(id) { getOrThrow(BuiltInRegistries.ITEM, id, "item") }
    fun getBlockOrThrow(id: String): Block = blockCache.getOrPut(id) { getOrThrow(BuiltInRegistries.BLOCK, id, "block") }
    fun getEntityTypeOrThrow(id: String): EntityType<*> = entityTypeCache.getOrPut(id) { getOrThrow(BuiltInRegistries.ENTITY_TYPE, id, "entity") }

    private fun <T : Any> getOrThrow(registry: Registry<T>, displayId: String, typeName: String): T {
        val id = parseId(displayId) ?: throw DisplayException("Invalid $typeName identifier: $displayId")

        return if (registry.containsKey(id)) registry.get(id)!! else throw DisplayException("Unknown $typeName: $displayId")
    }

    fun defaultBlockState(block: Block): BlockState = block.defaultBlockState()
    fun stateDefinition(block: Block) = block.getStateDefinition()
}