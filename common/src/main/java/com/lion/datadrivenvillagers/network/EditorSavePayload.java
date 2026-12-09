package com.lion.datadrivenvillagers.network;

import com.lion.datadrivenvillagers.DataDrivenVillagers;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/// Client to server: write a profession file. Untrusted: the server checks the name against a pattern
/// and runs the json through the same parser as a file from disk.
///
/// @param fileName file name without `.json`
/// @param json     the file to write, as the editor assembled it
public record EditorSavePayload(String fileName, String json) implements CustomPacketPayload {

    public static final Type<EditorSavePayload> ID = new Type<>(DataDrivenVillagers.id("editor_save"));

    public static final StreamCodec<RegistryFriendlyByteBuf, EditorSavePayload> CODEC =
            StreamCodec.ofMember(EditorSavePayload::write, EditorSavePayload::read);

    private static void write(EditorSavePayload payload, RegistryFriendlyByteBuf buf) {
        buf.writeUtf(payload.fileName());
        buf.writeUtf(payload.json(), EditorOpenPayload.MAX_JSON);
    }

    private static EditorSavePayload read(RegistryFriendlyByteBuf buf) {
        return new EditorSavePayload(buf.readUtf(), buf.readUtf(EditorOpenPayload.MAX_JSON));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
