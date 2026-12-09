package com.lion.datadrivenvillagers.mixin;

import com.lion.datadrivenvillagers.profession.Attack;
import com.lion.datadrivenvillagers.profession.ProfessionBehaviours;
import com.lion.datadrivenvillagers.profession.ProfessionDefinition;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.MeleeAttack;
import net.minecraft.world.entity.ai.behavior.SetWalkTargetFromAttackTargetIfTargetOutOfReach;
import net.minecraft.world.entity.ai.behavior.StartAttacking;
import net.minecraft.world.entity.ai.behavior.StopAttackingIfTargetInvalid;
import net.minecraft.world.entity.ai.behavior.VillagerGoalPackages;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/// `work_behaviour: farm`: `getWorkPackage` checks `Holder.is(FARMER)` three times; every check is widened,
/// so a farming profession runs exactly the farmer's tasks.
/// `attacks`: the four piglin combat tasks are appended to the core list, which runs in every
/// activity, so a guard fights at night too.
@Mixin(VillagerGoalPackages.class)
public abstract class VillagerTaskListProviderMixin {

    private static final int ATTACK_TASK_PRIORITY = 10;

    @ModifyExpressionValue(method = "getWorkPackage",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/core/Holder;is(Lnet/minecraft/resources/ResourceKey;)Z"))
    private static boolean datadrivenvillagers$countsAsFarmer(boolean original,
                                                              Holder<VillagerProfession> profession,
                                                              float speed) {
        return original || ProfessionBehaviours.countsAsFarmer(profession);
    }

    @ModifyReturnValue(method = "getCorePackage", at = @At("RETURN"))
    private static ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> datadrivenvillagers$attackTasks(
            ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> original,
            Holder<VillagerProfession> profession, float speed) {
        Optional<Attack> attack = ProfessionBehaviours.of(profession).flatMap(ProfessionDefinition::attack);
        return attack.map(value -> ImmutableList.<Pair<Integer, ? extends BehaviorControl<? super Villager>>>builder()
                .addAll(original)
                .add(Pair.of(ATTACK_TASK_PRIORITY, StartAttacking.create((world, villager) -> ProfessionBehaviours.target(villager))))
                .add(Pair.of(ATTACK_TASK_PRIORITY, StopAttackingIfTargetInvalid.create()))
                .add(Pair.of(ATTACK_TASK_PRIORITY, SetWalkTargetFromAttackTargetIfTargetOutOfReach.create(speed)))
                .add(Pair.of(ATTACK_TASK_PRIORITY, MeleeAttack.create(value.cooldown())))
                .build()).orElse(original);
    }
}
