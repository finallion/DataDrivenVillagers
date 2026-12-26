package com.lion.datadrivenvillagers.command;

import com.lion.villagertradingplus.api.TradeLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/// Uses VillagerTradingPlus classes. Call it only after PlatformInfo.isLoaded confirms the mod.
final class VtpTradeCounts {
    private VtpTradeCounts() {}

    static int atLevel(RegistryAccess registries, ResourceKey<VillagerProfession> profession, int level) {
        return TradeLookup.tradeCount(registries, profession, level);
    }
}
