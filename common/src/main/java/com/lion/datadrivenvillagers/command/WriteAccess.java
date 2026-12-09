package com.lion.datadrivenvillagers.command;

import net.minecraft.command.permission.Permission;
import net.minecraft.command.permission.PermissionLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;

/// Level 3, and on an integrated server the host only. Gates every subcommand and payload that writes
/// to disk. A non-player source, console or rcon, passes once the level does.
final class WriteAccess {

    private static final Permission LEVEL = new Permission.Level(PermissionLevel.ADMINS);

    private WriteAccess() {
    }

    static boolean allowed(ServerCommandSource source) {
        if (!source.getPermissions().hasPermission(LEVEL)) {
            return false;
        }
        ServerPlayerEntity player = source.getPlayer();
        return player == null || hostOrDedicated(source.getServer(), player);
    }

    static boolean allowed(ServerPlayerEntity player) {
        return player.getPermissions().hasPermission(LEVEL) && hostOrDedicated(player.getEntityWorld().getServer(), player);
    }

    private static boolean hostOrDedicated(MinecraftServer server, ServerPlayerEntity player) {
        return server.isDedicated() || server.isHost(player.getPlayerConfigEntry());
    }
}
