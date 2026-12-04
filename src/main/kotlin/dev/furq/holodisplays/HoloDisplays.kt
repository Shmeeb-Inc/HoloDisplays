package dev.furq.holodisplays

import dev.furq.holodisplays.api.HoloDisplaysAPIInternal
import dev.furq.holodisplays.commands.MainCommand
import dev.furq.holodisplays.config.ConfigManager
import dev.furq.holodisplays.config.HologramConfig
import dev.furq.holodisplays.handlers.ErrorHandler.safeCall
import dev.furq.holodisplays.handlers.HologramHandler
import dev.furq.holodisplays.handlers.PacketHandler
import dev.furq.holodisplays.handlers.TickHandler
import dev.furq.holodisplays.handlers.ViewerHandler
import dev.furq.holodisplays.utils.Permissions
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.neoforged.fml.common.Mod
import net.neoforged.fml.loading.FMLPaths
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.RegisterCommandsEvent
import net.neoforged.neoforge.event.entity.player.PlayerEvent
import net.neoforged.neoforge.event.server.ServerStartingEvent
import net.neoforged.neoforge.event.server.ServerStoppingEvent
import net.neoforged.neoforge.event.tick.ServerTickEvent
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent
import org.slf4j.Logger
import org.slf4j.LoggerFactory

@Mod("holodisplays")
class HoloDisplays {
    companion object {
        const val MOD_ID = "HoloDisplays"
        const val VERSION = "0.4.8"
        val LOGGER: Logger = LoggerFactory.getLogger(MOD_ID)

        var SERVER: MinecraftServer? = null
            private set
    }

    init {
        registerServerEvents()
        initializeHandlers()
        registerCommands()
        LOGGER.info("Initialized $MOD_ID v$VERSION")
    }

    private fun handleServerTick(server: MinecraftServer) {
        val players = server.playerList.players
        if (players.isNotEmpty() && (HologramConfig.getHolograms().isNotEmpty() || HoloDisplaysAPIInternal.hasApiHologramsUnchecked())) {
            TickHandler.tick(players)
            players.forEach { player ->
                ViewerHandler.updatePlayerVisibility(player)
            }
        }
    }

    private fun registerServerEvents() = safeCall {
        NeoForge.EVENT_BUS.addListener(ServerStartingEvent::class.java) { SERVER = it.server }
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post::class.java) { event ->
            handleServerTick(event.server)
        }

        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent::class.java) { event ->
            (event.entity as? ServerPlayer)?.let(ViewerHandler::updatePlayerVisibility)
        }
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent::class.java) { event ->
            (event.entity as? ServerPlayer)?.let(ViewerHandler::clearViewers)
        }
        NeoForge.EVENT_BUS.addListener(PermissionGatherEvent.Nodes::class.java) { it.addNodes(Permissions.ADMIN) }

        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent::class.java) {
            HoloDisplaysAPIInternal.clearAll()
            HologramHandler.clearWorldCache()
            TickHandler.init()
            PacketHandler.resetEntityTracking()
        }
    }

    private fun initializeHandlers() = safeCall {
        val configDir = FMLPaths.CONFIGDIR.get().resolve(MOD_ID)
        ConfigManager.init(configDir)
        HologramHandler.init()
        TickHandler.init()
    }

    private fun registerCommands() = safeCall {
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent::class.java) { event ->
            MainCommand.register(event.dispatcher)
        }
    }
}
