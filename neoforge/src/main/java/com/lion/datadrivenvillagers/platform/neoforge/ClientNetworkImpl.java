package com.lion.datadrivenvillagers.platform.neoforge;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public class ClientNetworkImpl {

    /// `ClientPacketDistributor` is client-only; `PacketDistributor` cannot send to the server.
    public static void send(CustomPacketPayload payload) {
        ClientPacketDistributor.sendToServer(payload);
    }
}
