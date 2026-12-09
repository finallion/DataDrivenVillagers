package com.lion.datadrivenvillagers.network;

import com.lion.datadrivenvillagers.DataDrivenVillagers;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/// Server to client: the outcome of a save or trades request, one level per line.
///
/// @param ok    whether the request succeeded; false means the file on disk is untouched
/// @param notes phrased for a pack author, the reason first
public record EditorResultPayload(boolean ok, List<Note> notes) implements CustomPacketPayload {

    /// `WARN`: the save worked but the profession is not in the game yet (restart needed).
    public enum Level {
        OK, WARN, BAD
    }

    public record Note(Level level, String text) {
    }

    public static final Type<EditorResultPayload> ID = new Type<>(DataDrivenVillagers.id("editor_result"));

    public static final StreamCodec<RegistryFriendlyByteBuf, EditorResultPayload> CODEC =
            StreamCodec.ofMember(EditorResultPayload::write, EditorResultPayload::read);

    public static Note ok(String text) {
        return new Note(Level.OK, text);
    }

    public static Note warn(String text) {
        return new Note(Level.WARN, text);
    }

    public static Note bad(String text) {
        return new Note(Level.BAD, text);
    }

    private static void write(EditorResultPayload payload, RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(payload.ok());
        buf.writeCollection(payload.notes(), (target, note) -> {
            target.writeEnum(note.level());
            target.writeUtf(note.text());
        });
    }

    private static EditorResultPayload read(RegistryFriendlyByteBuf buf) {
        return new EditorResultPayload(buf.readBoolean(),
                buf.readList(source -> new Note(source.readEnum(Level.class), source.readUtf())));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
