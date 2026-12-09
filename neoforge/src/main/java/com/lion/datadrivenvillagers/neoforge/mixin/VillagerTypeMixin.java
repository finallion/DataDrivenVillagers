package com.lion.datadrivenvillagers.neoforge.mixin;

import com.lion.datadrivenvillagers.type.TypeLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.level.biome.Biome;

/// Answers before the `neoforge:villager_types` data map for a biome named in `biomes`.
/// A biome claimed only through a tag stays with the data map.
@Mixin(VillagerType.class)
public abstract class VillagerTypeMixin {

    @Inject(method = "byBiome", at = @At("HEAD"), cancellable = true)
    private static void datadrivenvillagers$ownClaimFirst(Holder<Biome> biomeEntry,
                                                           CallbackInfoReturnable<ResourceKey<VillagerType>> cir) {
        Optional<ResourceKey<Biome>> key = biomeEntry.unwrapKey();
        if (key.isEmpty()) {
            return;
        }
        Optional<ResourceKey<VillagerType>> claim = TypeLoader.ownClaim(key.get());
        if (claim.isPresent()) {
            cir.setReturnValue(claim.get());
        }
    }
}
