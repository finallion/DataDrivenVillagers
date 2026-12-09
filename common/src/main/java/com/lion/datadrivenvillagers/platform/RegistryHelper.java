package com.lion.datadrivenvillagers.platform;

import dev.architectury.injectables.annotations.ExpectPlatform;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;

public class RegistryHelper {

    @ExpectPlatform
    public static PoiType registerPointOfInterestType(Identifier id, PoiType type) {
        throw new AssertionError();
    }

    @ExpectPlatform
    public static VillagerProfession registerVillagerProfession(Identifier id, VillagerProfession profession) {
        throw new AssertionError();
    }

    @ExpectPlatform
    public static VillagerType registerVillagerType(Identifier id, VillagerType type) {
        throw new AssertionError();
    }
}
