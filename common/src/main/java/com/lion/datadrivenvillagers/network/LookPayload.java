package com.lion.datadrivenvillagers.network;

import com.lion.datadrivenvillagers.DataDrivenVillagers;
import com.lion.datadrivenvillagers.profession.HatKind;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/// Server to client: how one profession or villager type looks. Sent on join and after `/ddv reload`,
/// one packet per definition since vanilla caps a custom payload at one megabyte. Only what the
/// renderer reads travels: hat (meaningless for a type) and image; a profession not registered on
/// the client cannot be created by a packet.
///
/// `target` is the renderer's lookup id, the vanilla id for an override; `definition` is the file's own id.
/// An absent `zombieTexture` or `zombiePng` means the zombie villager wears the matching villager one.
public record LookPayload(
        Kind kind,
        Identifier target,
        Identifier definition,
        HatKind hat,
        Optional<Identifier> texture,
        Optional<byte[]> png,
        Optional<Identifier> zombieTexture,
        Optional<byte[]> zombiePng
) implements CustomPacketPayload {

    public enum Kind {
        PROFESSION, TYPE;

        public String lower() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final Type<LookPayload> ID = new Type<>(DataDrivenVillagers.id("look"));

    public static final StreamCodec<RegistryFriendlyByteBuf, LookPayload> CODEC =
            StreamCodec.ofMember(LookPayload::write, LookPayload::read);

    private static void write(LookPayload payload, RegistryFriendlyByteBuf buf) {
        buf.writeEnum(payload.kind());
        buf.writeIdentifier(payload.target());
        buf.writeIdentifier(payload.definition());
        buf.writeEnum(payload.hat());
        buf.writeOptional(payload.texture(), FriendlyByteBuf::writeIdentifier);
        buf.writeOptional(payload.png(), (b, bytes) -> b.writeByteArray(bytes));
        buf.writeOptional(payload.zombieTexture(), FriendlyByteBuf::writeIdentifier);
        buf.writeOptional(payload.zombiePng(), (b, bytes) -> b.writeByteArray(bytes));
    }

    private static LookPayload read(RegistryFriendlyByteBuf buf) {
        return new LookPayload(
                buf.readEnum(Kind.class),
                buf.readIdentifier(),
                buf.readIdentifier(),
                buf.readEnum(HatKind.class),
                buf.readOptional(FriendlyByteBuf::readIdentifier),
                buf.readOptional(b -> b.readByteArray(LookSync.MAX_PNG_BYTES)),
                buf.readOptional(FriendlyByteBuf::readIdentifier),
                buf.readOptional(b -> b.readByteArray(LookSync.MAX_PNG_BYTES)));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
