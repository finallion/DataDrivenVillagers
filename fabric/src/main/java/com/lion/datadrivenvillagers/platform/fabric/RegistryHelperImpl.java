package com.lion.datadrivenvillagers.platform.fabric;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;

public class RegistryHelperImpl {

    public static PoiType registerPointOfInterestType(Identifier id, PoiType type) {
        return Registry.register(BuiltInRegistries.POINT_OF_INTEREST_TYPE, id, type);
    }

    public static VillagerProfession registerVillagerProfession(Identifier id, VillagerProfession profession) {
        return Registry.register(BuiltInRegistries.VILLAGER_PROFESSION, id, profession);
    }

    public static VillagerType registerVillagerType(Identifier id, VillagerType type) {
        return Registry.register(BuiltInRegistries.VILLAGER_TYPE, id, type);
    }
}
