package com.lion.datadrivenvillagers.network;

import com.lion.datadrivenvillagers.DataDrivenVillagers;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/// Server to client, sent before the first {@link LookPayload}. The server decides the looks.
///
/// @param count how many looks follow, for the log only
public record LooksBeginPayload(int count) implements CustomPacketPayload {

    public static final Type<LooksBeginPayload> ID = new Type<>(DataDrivenVillagers.id("looks_begin"));

    public static final StreamCodec<RegistryFriendlyByteBuf, LooksBeginPayload> CODEC = StreamCodec.ofMember(
            (payload, buf) -> buf.writeVarInt(payload.count()),
            buf -> new LooksBeginPayload(buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
