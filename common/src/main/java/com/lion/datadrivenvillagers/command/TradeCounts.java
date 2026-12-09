package com.lion.datadrivenvillagers.command;

import com.lion.villagertradingplus.api.TradeLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/// Trade counts per profession, read from the VillagerTradingPlus API.
final class TradeCounts {
    static final int LEVELS = 5;

    private TradeCounts() {
    }

    static int atLevel(RegistryAccess registries, ResourceKey<VillagerProfession> profession, int level) {
        return TradeLookup.tradeCount(registries, profession, level);
    }

    static int total(RegistryAccess registries, ResourceKey<VillagerProfession> profession) {
        int total = 0;
        for (int level = 1; level <= LEVELS; level++) {
            total += atLevel(registries, profession, level);
        }
        return total;
    }

    static int tiers(RegistryAccess registries, ResourceKey<VillagerProfession> profession) {
        int tiers = 0;
        for (int level = 1; level <= LEVELS; level++) {
            if (TradeLookup.hasTrades(registries, profession, level)) {
                tiers++;
            }
        }
        return tiers;
    }
}
