package com.lion.datadrivenvillagers.mixin.client;

import com.lion.datadrivenvillagers.TexturedDefinition;
import com.lion.datadrivenvillagers.client.RuntimeTextures;
import com.lion.datadrivenvillagers.network.SyncedLooks;
import com.lion.datadrivenvillagers.profession.HatKind;
import com.lion.datadrivenvillagers.profession.ProfessionLoader;
import com.lion.datadrivenvillagers.profession.ProfessionRegistry;
import com.lion.datadrivenvillagers.type.TypeLoader;
import com.lion.datadrivenvillagers.type.TypeRegistry;

import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer;
import net.minecraft.client.resources.metadata.animation.VillagerMetadataSection;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/// Texture hook: serves an explicit identifier or a runtime-registered png (server sync first, the
/// client's own folder second). Hat hook: vanilla reads the hat type from a `.png.mcmeta` beside the
/// texture, and a runtime texture has none.
@Mixin(VillagerProfessionLayer.class)
public abstract class VillagerClothingFeatureRendererMixin {

    @Unique
    private static final String DATADRIVENVILLAGERS$PROFESSION = "profession";
    @Unique
    private static final String DATADRIVENVILLAGERS$TYPE = "type";

    /// "villager" or "zombie_villager", set at construction.
    @Shadow
    @Final
    private String path;

    /// Matches vanilla's `textures/entity/<entity>/<layer>/<name>.png` path for both layers.
    @Inject(method = "getIdentifier(Ljava/lang/String;Lnet/minecraft/resources/Identifier;)Lnet/minecraft/resources/Identifier;",
            at = @At("HEAD"), cancellable = true)
    private void datadrivenvillagers$overrideTexture(String layer, Identifier id,
                                                     CallbackInfoReturnable<Identifier> cir) {
        Optional<Identifier> served;
        if (DATADRIVENVILLAGERS$PROFESSION.equals(layer)) {
            Optional<SyncedLooks.Look> look = SyncedLooks.profession(id);
            served = datadrivenvillagers$synced(look)
                    .or(() -> datadrivenvillagers$folderMayAnswer(look)
                            ? ProfessionRegistry.get(id).flatMap(definition ->
                                    datadrivenvillagers$local(definition, ProfessionLoader.directory()))
                            : Optional.empty());
        } else if (DATADRIVENVILLAGERS$TYPE.equals(layer)) {
            Optional<SyncedLooks.Look> look = SyncedLooks.type(id);
            served = datadrivenvillagers$synced(look)
                    .or(() -> datadrivenvillagers$folderMayAnswer(look)
                            ? TypeRegistry.get(id).flatMap(definition ->
                                    datadrivenvillagers$local(definition, TypeLoader.directory()))
                            : Optional.empty());
        } else {
            return;
        }
        served.ifPresent(cir::setReturnValue);
    }

    @Unique
    private Optional<Identifier> datadrivenvillagers$synced(Optional<SyncedLooks.Look> look) {
        if (look.isEmpty()) {
            return Optional.empty();
        }
        Optional<Identifier> explicit = look.get().textureFor(path);
        if (explicit.isPresent()) {
            return explicit;
        }
        return RuntimeTextures.fromBytes(look.get(), path);
    }

    /// True for a synced definition with no image too, since a png too large to send leaves it absent.
    @Unique
    private static boolean datadrivenvillagers$folderMayAnswer(Optional<SyncedLooks.Look> look) {
        return look.isPresent() || !SyncedLooks.active();
    }

    /// The id comes from the definition, not vanilla's derivation, so an override's image stays in our namespace.
    @Unique
    private Optional<Identifier> datadrivenvillagers$local(TexturedDefinition definition, Path folder) {
        Optional<Identifier> explicit = definition.textureFor(path);
        if (explicit.isPresent()) {
            return explicit;
        }
        return RuntimeTextures.fromFile(definition, folder, path);
    }

    @Inject(method = "getHatData", at = @At("HEAD"), cancellable = true)
    private <K> void datadrivenvillagers$overrideHat(Object2ObjectMap<ResourceKey<K>, VillagerMetadataSection.Hat> map,
                                                     String type, Holder<K> entry,
                                                     CallbackInfoReturnable<VillagerMetadataSection.Hat> cir) {
        if (!DATADRIVENVILLAGERS$PROFESSION.equals(type)) {
            return;
        }
        Optional<ResourceKey<K>> key = entry.unwrapKey();
        if (key.isEmpty()) {
            return;
        }
        Identifier id = key.get().identifier();
        Optional<HatKind> hat = SyncedLooks.profession(id).map(SyncedLooks.Look::hat);
        if (hat.isEmpty() && !SyncedLooks.active()) {
            hat = ProfessionRegistry.get(id).map(definition -> definition.hat());
        }
        hat.map(VillagerClothingFeatureRendererMixin::datadrivenvillagers$toHatType).ifPresent(cir::setReturnValue);
    }

    /// No switch here: a switch on an enum compiles to a synthetic class that Mixin cannot load in production.
    @Unique
    private static VillagerMetadataSection.Hat datadrivenvillagers$toHatType(HatKind kind) {
        return VillagerMetadataSection.Hat.valueOf(kind.name());
    }
}
