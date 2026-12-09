package com.lion.datadrivenvillagers.platform;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.resources.Identifier;

class PlatformInfoTest {

    @Test
    void keyHasNoNamespace() {
        assertEquals("entity.minecraft.villager.baker",
                PlatformInfo.villagerNameKey(Identifier.fromNamespaceAndPath("datadrivenvillagers", "baker")));
        assertEquals("entity.minecraft.villager.farmer",
                PlatformInfo.villagerNameKey(Identifier.withDefaultNamespace("farmer")));
    }
}
