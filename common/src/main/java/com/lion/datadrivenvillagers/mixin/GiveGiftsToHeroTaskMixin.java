package com.lion.datadrivenvillagers.mixin;

import com.lion.datadrivenvillagers.hook.OptionalHooks;
import com.lion.datadrivenvillagers.profession.ProfessionDefinition;
import com.lion.datadrivenvillagers.profession.ProfessionRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.ai.behavior.GiveGiftToHero;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.storage.loot.LootTable;

/// Answers `getLootTableToThrow` with the profession's `gift`. Vanilla keeps a private static map of
/// profession to loot table and falls back to the unemployed gift for anything not in it.
@Mixin(GiveGiftToHero.class)
public abstract class GiveGiftsToHeroTaskMixin {

    @Inject(method = "getLootTableToThrow(Lnet/minecraft/world/entity/npc/villager/Villager;)Lnet/minecraft/resources/ResourceKey;",
            require = 0, at = @At("HEAD"), cancellable = true)
    private static void datadrivenvillagers$overrideGift(Villager villager,
                                                         CallbackInfoReturnable<ResourceKey<LootTable>> cir) {
        OptionalHooks.confirmGift();
        // Vanilla answers babies before looking at the profession.
        if (villager.isBaby()) {
            return;
        }

        Optional<Identifier> gift = villager.getVillagerData().profession().unwrapKey()
                .map(ResourceKey::identifier)
                .flatMap(ProfessionRegistry::get)
                .flatMap(ProfessionDefinition::gift);

        gift.ifPresent(id -> cir.setReturnValue(ResourceKey.create(Registries.LOOT_TABLE, id)));
    }
}
