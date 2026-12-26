package com.lion.datadrivenvillagers.command;

import com.lion.datadrivenvillagers.platform.PlatformInfo;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

final class TradeCounts {
    static final int LEVELS = 5;
    private static final String VTP_MOD_ID = "villagertradingplus";

    private TradeCounts() {
    }

    static int atLevel(RegistryAccess registries, ResourceKey<VillagerProfession> profession, int level) {
        if (PlatformInfo.isLoaded(VTP_MOD_ID)) {
            return VtpTradeCounts.atLevel(registries, profession, level);
        }

        return vanillaAtLevel(registries, profession, level);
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
            if (atLevel(registries, profession, level) > 0) {
                tiers++;
            }
        }
        return tiers;
    }

    private static int vanillaAtLevel(
            RegistryAccess registries,
            ResourceKey<VillagerProfession> profession,
            int level
    ) {
        return registries.lookupOrThrow(Registries.VILLAGER_PROFESSION).get(profession)
                .map(Holder.Reference::value)
                .map(value -> value.getTrades(level))
                .flatMap(setKey -> registries.lookupOrThrow(Registries.TRADE_SET).get(setKey))
                .map(set -> {
                    int[] count = {0};
                    set.value().getTrades().forEach(trade -> count[0]++);
                    return count[0];
                })
                .orElse(0);
    }
}
