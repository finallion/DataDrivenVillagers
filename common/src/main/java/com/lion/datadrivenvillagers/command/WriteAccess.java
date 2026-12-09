package com.lion.datadrivenvillagers.command;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;

/// Level 3, and on an integrated server the host only. Gates every subcommand and payload that writes
/// to disk. A non-player source, console or rcon, passes once the level does.
final class WriteAccess {

    private static final Permission LEVEL = new Permission.HasCommandLevel(PermissionLevel.ADMINS);

    private WriteAccess() {
    }

    static boolean allowed(CommandSourceStack source) {
        if (!source.permissions().hasPermission(LEVEL)) {
            return false;
        }
        ServerPlayer player = source.getPlayer();
        return player == null || hostOrDedicated(source.getServer(), player);
    }

    static boolean allowed(ServerPlayer player) {
        return player.permissions().hasPermission(LEVEL) && hostOrDedicated(player.level().getServer(), player);
    }

    private static boolean hostOrDedicated(MinecraftServer server, ServerPlayer player) {
        return server.isDedicatedServer() || server.isSingleplayerOwner(player.nameAndId());
    }
}
