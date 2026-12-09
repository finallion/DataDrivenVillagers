package com.lion.datadrivenvillagers.platform;

import dev.architectury.injectables.annotations.ExpectPlatform;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/// Client to server. Separate from {@link Network} so the dedicated server never loads a client-only
/// call.
public class ClientNetwork {

    @ExpectPlatform
    public static void send(CustomPacketPayload payload) {
        throw new AssertionError();
    }
}
