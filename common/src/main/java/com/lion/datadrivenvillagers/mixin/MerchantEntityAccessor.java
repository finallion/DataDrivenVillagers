package com.lion.datadrivenvillagers.mixin;

import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/// Reads the offer list without creating it. `getOffers()` builds and caches the list on first call,
/// so calling it from a report would freeze an empty list on a villager whose trades are not in yet.
@Mixin(AbstractVillager.class)
public interface MerchantEntityAccessor {

    @Accessor("offers")
    MerchantOffers ddv$offersOrNull();
}
