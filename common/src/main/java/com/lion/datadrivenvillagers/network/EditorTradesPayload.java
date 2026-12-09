package com.lion.datadrivenvillagers.network;

import com.lion.datadrivenvillagers.DataDrivenVillagers;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/// Client to server: write the VillagerTradingPlus starting file for one profession into the world's
/// datapacks. Only the name travels; the content is built on the server as `/ddv scaffold` builds it.
///
/// @param fileName file name without `.json`
public record EditorTradesPayload(String fileName) implements CustomPacketPayload {

    public static final Type<EditorTradesPayload> ID = new Type<>(DataDrivenVillagers.id("editor_trades"));

    public static final StreamCodec<RegistryFriendlyByteBuf, EditorTradesPayload> CODEC =
            StreamCodec.ofMember(EditorTradesPayload::write, EditorTradesPayload::read);

    private static void write(EditorTradesPayload payload, RegistryFriendlyByteBuf buf) {
        buf.writeUtf(payload.fileName());
    }

    private static EditorTradesPayload read(RegistryFriendlyByteBuf buf) {
        return new EditorTradesPayload(buf.readUtf());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
