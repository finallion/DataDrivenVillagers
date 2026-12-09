package com.lion.datadrivenvillagers.mixin;

import com.lion.datadrivenvillagers.profession.Attack;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/// Adds an attack damage attribute to every villager. Attributes are fixed at entity creation.
/// {@link VillagerEntityMixin} sets the damage value per villager.
@Mixin(Villager.class)
public abstract class VillagerEntityAttackMixin {

    @ModifyReturnValue(method = "createAttributes", at = @At("RETURN"))
    private static AttributeSupplier.Builder datadrivenvillagers$attackDamage(
            AttributeSupplier.Builder original) {
        return original.add(Attributes.ATTACK_DAMAGE, Attack.DEFAULT_DAMAGE);
    }
}
