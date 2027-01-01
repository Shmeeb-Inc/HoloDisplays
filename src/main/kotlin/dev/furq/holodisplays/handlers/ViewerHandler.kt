package dev.furq.holodisplays.handlers

import dev.furq.holodisplays.HoloDisplays
import dev.furq.holodisplays.config.DisplayConfig
import dev.furq.holodisplays.config.HologramConfig
import dev.furq.holodisplays.data.DisplayData
import dev.furq.holodisplays.data.HologramData
import dev.furq.holodisplays.data.display.TextDisplay
import dev.furq.holodisplays.handlers.ErrorHandler.safeCall
import dev.furq.holodisplays.utils.ConditionEvaluator
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientGamePacketListener
import net.minecraft.network.protocol.game.ClientboundBundlePacket
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.ChunkPos
import java.util.*
import java.util.concurrent.ConcurrentHashMap

object ViewerHandler {
    private val observers = ConcurrentHashMap<String, MutableSet<UUID>>()
    private val hologramChunkMap = ConcurrentHashMap<Long, MutableSet<String>>()
    private val visibilityCache = ConcurrentHashMap<UUID, VisibilityCacheEntry>()
    private val playerManager get() = HoloDisplays.SERVER?.playerList

    private data class VisibilityCacheEntry(
        val chunkLong: Long,
        val world: String,
        // the holograms around the player plus the ones they were viewing when the entry was made
        val candidates: Set<String>
    )

    private fun getPlayer(uuid: UUID): ServerPlayer? = playerManager?.getPlayer(uuid)
    fun isViewing(player: ServerPlayer, name: String): Boolean = observers[name]?.contains(player.uuid) == true
    fun createTracker(name: String): MutableSet<UUID> = observers.computeIfAbsent(name) { ConcurrentHashMap.newKeySet() }
    fun removeTracker(name: String) = observers.remove(name)
    fun clearTrackers() {
        observers.clear()
        visibilityCache.clear()
    }
    fun getObserverCount(name: String): Int = observers[name]?.size ?: 0

    fun resetAllObservers() {
        observers.keys.forEach { name ->
            removeHologramFromAllViewers(name)
        }
        hologramChunkMap.clear()
        visibilityCache.clear()
    }

    fun invalidateVisibilityCache() {
        visibilityCache.clear()
    }

    fun updateHologramIndex(name: String, position: HologramData.Position) {
        removeHologramIndex(name)
        val chunkLong = ChunkPos.asLong(
            position.x.toInt() shr 4,
            position.z.toInt() shr 4
        )
        hologramChunkMap.computeIfAbsent(chunkLong) { ConcurrentHashMap.newKeySet() }.add(name)
        visibilityCache.clear()
    }

    fun removeHologramIndex(name: String) {
        val iterator = hologramChunkMap.values.iterator()
        var removed = false
        while (iterator.hasNext()) {
            val set = iterator.next()
            if (set.remove(name)) removed = true
            if (set.isEmpty()) iterator.remove()
        }
        if (removed) visibilityCache.clear()
    }

    fun addViewer(player: ServerPlayer, name: String) = safeCall {
        val hologramData = HologramConfig.getHologramOrAPI(name) ?: return@safeCall
        val observerSet = createTracker(name)
        if (observerSet.add(player.uuid)) {
            visibilityCache.remove(player.uuid)
            showHologramToPlayer(player, name, hologramData)
        }
    }

    private fun removeViewer(player: ServerPlayer, name: String) {
        observers[name]?.let { observerSet ->
            if (observerSet.remove(player.uuid)) {
                PacketHandler.destroyDisplayEntity(player, name)
            }
        }
    }

    fun clearViewers(player: ServerPlayer) {
        observers.keys.forEach { name -> removeViewer(player, name) }
        visibilityCache.remove(player.uuid)
    }

    fun removeHologramFromAllViewers(name: String) {
        observers[name]?.toList()?.forEach { uuid ->
            getPlayer(uuid)?.let { player ->
                removeViewer(player, name)
            }
        }
    }

    fun respawnForAllObservers(name: String) {
        val hologramData = HologramConfig.getHologramOrAPI(name) ?: return
        observers[name]?.toList()?.forEach { uuid ->
            getPlayer(uuid)?.let { player ->
                PacketHandler.destroyDisplayEntity(player, name)
                showHologramToPlayer(player, name, hologramData)
            }
        }
    }

    fun respawnForPlayer(player: ServerPlayer, name: String) {
        val hologramData = HologramConfig.getHologramOrAPI(name) ?: return
        PacketHandler.destroyDisplayEntity(player, name)
        showHologramToPlayer(player, name, hologramData)
    }

    private fun needsDisplayRefresh(player: ServerPlayer, name: String, hologram: HologramData): Boolean {
        hologram.displays.forEachIndexed { index, line ->
            val display = DisplayConfig.getDisplayOrAPI(line.name)
            val expected = display != null && ConditionEvaluator.evaluate(display.type.conditionalPlaceholder, player)
            val tracked = PacketHandler.hasTrackedEntity(player, name, "${line.name}:$index")
            if (expected != tracked) return true
        }
        return false
    }

    private fun hasConditionalDisplays(hologram: HologramData): Boolean {
        return hologram.displays.any { line ->
            DisplayConfig.getDisplayOrAPI(line.name)?.type?.conditionalPlaceholder != null
        }
    }

    fun updateForAllObservers(name: String) = safeCall {
        val hologramData = HologramConfig.getHologramOrAPI(name) ?: return@safeCall
        observers[name]?.mapNotNull { getPlayer(it) }?.forEach { player ->
            updateHologramForPlayer(player, name, hologramData)
        }
    }

    private fun showHologramToPlayer(player: ServerPlayer, name: String, hologram: HologramData) = safeCall {
        if (!ConditionEvaluator.evaluate(hologram.conditionalPlaceholder, player)) return@safeCall

        val packets = mutableListOf<Packet<in ClientGamePacketListener>>()
        val packetConsumer: (Packet<*>) -> Unit = {
            @Suppress("UNCHECKED_CAST")
            packets.add(it as Packet<in ClientGamePacketListener>)
        }

        hologram.displays.forEachIndexed { index, entity ->
            val display = DisplayConfig.getDisplayOrAPI(entity.name) ?: return@forEachIndexed
            if (!ConditionEvaluator.evaluate(display.type.conditionalPlaceholder, player)) return@forEachIndexed

            PacketHandler.spawnDisplayEntity(player, name, entity, processDisplayForPlayer(display), hologram.position.toVec3f(), index, hologram, packetConsumer)
        }

        if (packets.isNotEmpty()) {
             player.connection.send(ClientboundBundlePacket(packets))
        }
    }

    private fun processDisplayForPlayer(display: DisplayData): DisplayData = when (val displayType = display.type) {
        is TextDisplay -> display.copy(type = displayType.copy(lines = mutableListOf(displayType.getText())))
        else -> display
    }

    private fun updateHologramForPlayer(player: ServerPlayer, name: String, hologram: HologramData) {
        if (!ConditionEvaluator.evaluate(hologram.conditionalPlaceholder, player)) return

        hologram.displays.forEachIndexed { index, entity ->
            DisplayConfig.getDisplayOrAPI(entity.name)?.let { display ->
                if (!ConditionEvaluator.evaluate(display.type.conditionalPlaceholder, player)) return@let
                PacketHandler.updateDisplayMetadata(
                    player, name, entity.name, index,
                    processDisplayForPlayer(display), hologram
                )
            }
        }
    }

    fun updatePlayerVisibility(player: ServerPlayer) {
        val playerWorld = player.level().dimension().location().toString()
        val playerChunkX = player.chunkPosition().x
        val playerChunkZ = player.chunkPosition().z
        val playerChunkLong = ChunkPos.asLong(playerChunkX, playerChunkZ)

        val viewDistance = playerManager?.viewDistance ?: 10

        val cached = visibilityCache[player.uuid]
        val candidates: Set<String> = if (cached != null && cached.chunkLong == playerChunkLong && cached.world == playerWorld) {
            cached.candidates
        } else {
            // finding what a player views means going through every hologram's viewers, so only when something changed
            val nearby = observers.entries.filter { it.value.contains(player.uuid) }.mapTo(mutableSetOf()) { it.key }
            for (x in -viewDistance..viewDistance) {
                for (z in -viewDistance..viewDistance) {
                    val chunkLong = ChunkPos.asLong(playerChunkX + x, playerChunkZ + z)
                    hologramChunkMap[chunkLong]?.let { nearby.addAll(it) }
                }
            }
            visibilityCache[player.uuid] = VisibilityCacheEntry(playerChunkLong, playerWorld, nearby)
            nearby
        }

        candidates.forEach { name ->
            val hologram = HologramConfig.getHologramOrAPI(name) ?: return@forEach
            val isCurrentlyViewing = isViewing(player, name)

            if (hologram.world != playerWorld) {
                if (isCurrentlyViewing) {
                    removeViewer(player, name)
                }
                return@forEach
            }

            val shouldView = HologramHandler.isPlayerInRange(player, hologram.world, hologram.position.x, hologram.position.y, hologram.position.z, hologram.viewRange) &&
                    ConditionEvaluator.evaluate(hologram.conditionalPlaceholder, player)

            when {
                shouldView && !isCurrentlyViewing -> addViewer(player, name)
                !shouldView && isCurrentlyViewing -> removeViewer(player, name)
                shouldView && isCurrentlyViewing -> {
                    if (hasConditionalDisplays(hologram)) {
                        val rate = if (hologram.updateRate <= 0) 20 else hologram.updateRate
                        if (player.tickCount % rate == 0 && needsDisplayRefresh(player, name, hologram)) {
                            respawnForPlayer(player, name)
                        }
                    }
                }
            }
        }
    }
}