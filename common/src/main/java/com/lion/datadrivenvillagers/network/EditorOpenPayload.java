package com.lion.datadrivenvillagers.network;

import com.lion.datadrivenvillagers.DataDrivenVillagers;
import com.lion.datadrivenvillagers.network.EditorResultPayload.Level;
import com.lion.datadrivenvillagers.network.EditorResultPayload.Note;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/// Server to client: open the editor on a file. The raw file text travels, not a parsed definition,
/// so `_comment` and unknown fields survive a save.
///
/// @param fileName file name without `.json`, empty for a new file
/// @param json     the file as on disk, or a template when it does not exist yet
/// @param state    what the running game holds for this file, already phrased
public record EditorOpenPayload(String fileName, String json, Note state) implements CustomPacketPayload {

    public static final int MAX_JSON = 262144;

    public static final Type<EditorOpenPayload> ID = new Type<>(DataDrivenVillagers.id("editor_open"));

    public static final StreamCodec<RegistryFriendlyByteBuf, EditorOpenPayload> CODEC =
            StreamCodec.ofMember(EditorOpenPayload::write, EditorOpenPayload::read);

    private static void write(EditorOpenPayload payload, RegistryFriendlyByteBuf buf) {
        buf.writeUtf(payload.fileName());
        buf.writeUtf(payload.json(), MAX_JSON);
        buf.writeEnum(payload.state().level());
        buf.writeUtf(payload.state().text());
    }

    private static EditorOpenPayload read(RegistryFriendlyByteBuf buf) {
        return new EditorOpenPayload(buf.readUtf(), buf.readUtf(MAX_JSON),
                new Note(buf.readEnum(Level.class), buf.readUtf()));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
