package com.lion.datadrivenvillagers.platform;

import dev.architectury.injectables.annotations.ExpectPlatform;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/// Server to one player. Payload types and receivers are registered in each loader's initializer.
public class Network {

    /// Does nothing for a client that cannot receive the payload (on Fabric: a client without this mod).
    @ExpectPlatform
    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        throw new AssertionError();
    }
}
