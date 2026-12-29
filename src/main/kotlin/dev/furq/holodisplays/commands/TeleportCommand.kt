package dev.furq.holodisplays.commands

import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import dev.furq.holodisplays.config.HologramConfig
import dev.furq.holodisplays.handlers.McRegistries
import dev.furq.holodisplays.managers.FeedbackManager
import dev.furq.holodisplays.utils.CommandUtils
import dev.furq.holodisplays.utils.CommandUtils.requirePlayer
import dev.furq.holodisplays.utils.FeedbackType
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.core.registries.Registries
import net.minecraft.resources.ResourceKey

object TeleportCommand {
    fun register(): ArgumentBuilder<CommandSourceStack, *> = Commands.literal("tp")
        .then(Commands.argument("name", StringArgumentType.word())
            .suggests { _, builder -> CommandUtils.suggestHolograms(builder) }
            .executes { context -> execute(context) })

    private fun execute(context: CommandContext<CommandSourceStack>): Int {
        val player = requirePlayer(context) ?: return 0
        val name = StringArgumentType.getString(context, "name")

        val position = HologramConfig.getHologram(name)?.position ?: run {
            FeedbackManager.send(context.source, FeedbackType.HOLOGRAM_NOT_FOUND, "name" to name)
            return 0
        }
        val level = McRegistries.parseId(position.world)
            ?.let { context.source.server.getLevel(ResourceKey.create(Registries.DIMENSION, it)) }
            ?: run {
                FeedbackManager.send(context.source, FeedbackType.WORLD_NOT_FOUND, "world" to position.world)
                return 0
            }

        player.teleportTo(level, position.x.toDouble(), position.y.toDouble(), position.z.toDouble(), player.yRot, player.xRot)
        FeedbackManager.send(context.source, FeedbackType.HOLOGRAM_TELEPORTED, "name" to name)
        return 1
    }
}
