package dev.furq.holodisplays.commands

import com.mojang.brigadier.builder.ArgumentBuilder
import dev.furq.holodisplays.config.ConfigManager
import dev.furq.holodisplays.handlers.HologramHandler
import dev.furq.holodisplays.handlers.PacketHandler
import dev.furq.holodisplays.handlers.TickHandler
import dev.furq.holodisplays.handlers.ViewerHandler
import dev.furq.holodisplays.managers.FeedbackManager
import dev.furq.holodisplays.utils.FeedbackType
import dev.furq.holodisplays.utils.Permissions
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands

object ReloadCommand {
    fun register(): ArgumentBuilder<CommandSourceStack, *> = Commands.literal("reload")
        .requires(Permissions::isAdmin)
        .executes { context ->
            performReload(context.source)
            1
        }

    private fun performReload(source: CommandSourceStack) {
        ViewerHandler.resetAllObservers()
        PacketHandler.resetEntityTracking()
        ViewerHandler.clearTrackers()
        TickHandler.init()
        HologramHandler.clearWorldCache()
        ConfigManager.reload()
        HologramHandler.reinitialize()
        FeedbackManager.send(source, FeedbackType.RELOAD_SUCCESS)
    }
}