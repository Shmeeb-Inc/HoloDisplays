package dev.furq.holodisplays.utils

import net.minecraft.commands.CommandSourceStack
import net.neoforged.neoforge.server.permission.PermissionAPI
import net.neoforged.neoforge.server.permission.nodes.PermissionNode
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes

// NeoForge PermissionAPI in place of fabric-permissions-api; Arclight forwards boolean nodes to Bukkit (LuckPerms)
object Permissions {
    val ADMIN = PermissionNode("holodisplays", "admin", PermissionTypes.BOOLEAN, { player, _, _ -> player != null && player.hasPermissions(2) })

    fun isAdmin(source: CommandSourceStack): Boolean =
        source.player?.let { PermissionAPI.getPermission(it, ADMIN) } ?: source.hasPermission(2)
}
