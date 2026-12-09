package com.lion.datadrivenvillagers.mixin;

import com.lion.datadrivenvillagers.profession.PlannedBrain;
import com.lion.datadrivenvillagers.profession.ProfessionAttributes;
import com.lion.datadrivenvillagers.profession.VillagerSchedules;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/// Applies the profession's day plan, attack damage and max health at the tail of `registerBrainGoals`.
/// `refreshBrain` (job taken or lost, or a fresh load) calls it, so this also runs on every profession change.
@Mixin(Villager.class)
public abstract class VillagerEntityMixin {

    @Inject(method = "registerBrainGoals(Lnet/minecraft/world/entity/ai/Brain;)V", at = @At("TAIL"))
    private void datadrivenvillagers$applySchedule(Brain<Villager> brain, CallbackInfo ci) {
        Villager villager = (Villager) (Object) this;

        // The brain never ticks on the client.
        if (villager.level().isClientSide()) {
            return;
        }

        ((PlannedBrain) brain).datadrivenvillagers$setPlan(villager.isBaby() ? null
                : villager.getVillagerData().profession().unwrapKey()
                        .map(ResourceKey::identifier)
                        .flatMap(VillagerSchedules::of)
                        .orElse(null));

        ProfessionAttributes.apply(villager);
    }

    /// LivingEntity clamps `Health` before the profession is known; this sets it again against the final maximum.
    @Inject(method = "readAdditionalSaveData(Lnet/minecraft/world/level/storage/ValueInput;)V", at = @At("TAIL"))
    private void datadrivenvillagers$restoreHealth(ValueInput view, CallbackInfo ci) {
        Villager villager = (Villager) (Object) this;
        ProfessionAttributes.apply(villager);
        villager.setHealth(view.getFloatOr("Health", villager.getHealth()));
    }
}
