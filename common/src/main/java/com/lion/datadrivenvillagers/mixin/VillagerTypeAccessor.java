package com.lion.datadrivenvillagers.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.level.biome.Biome;

/// Lets the loader swap `BIOME_TO_TYPE` with one write, so a worldgen thread reading it during a
/// reload sees either the old map or the new one, never one half-built by many puts and removes.
@Mixin(VillagerType.class)
public interface VillagerTypeAccessor {

    @Accessor("BY_BIOME")
    static Map<ResourceKey<Biome>, ResourceKey<VillagerType>> ddv$biomeToType() {
        throw new AssertionError();
    }

    @Accessor("BY_BIOME")
    @Mutable
    static void ddv$setBiomeToType(Map<ResourceKey<Biome>, ResourceKey<VillagerType>> biomeToType) {
        throw new AssertionError();
    }
}
