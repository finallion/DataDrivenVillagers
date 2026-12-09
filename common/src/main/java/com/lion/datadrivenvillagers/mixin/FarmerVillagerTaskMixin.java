package com.lion.datadrivenvillagers.mixin;

import com.lion.datadrivenvillagers.hook.OptionalHooks;
import com.lion.datadrivenvillagers.profession.ProfessionBehaviours;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.HarvestFarmland;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/// Second half of `work_behaviour: farm`. The vanilla harvest task checks the farmer profession again.
@Mixin(HarvestFarmland.class)
public abstract class FarmerVillagerTaskMixin {

    @ModifyExpressionValue(method = "checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/npc/villager/Villager;)Z",
            require = 0,
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/core/Holder;is(Lnet/minecraft/resources/ResourceKey;)Z"))
    private boolean datadrivenvillagers$countsAsFarmer(boolean original, ServerLevel world, Villager villager) {
        OptionalHooks.confirmFarmerWorkBehaviour();
        return original || ProfessionBehaviours.countsAsFarmer(villager.getVillagerData().profession());
    }
}
