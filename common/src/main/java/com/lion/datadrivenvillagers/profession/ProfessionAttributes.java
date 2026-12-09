package com.lion.datadrivenvillagers.profession;

import com.lion.datadrivenvillagers.DataDrivenVillagers;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.Villager;

/// Applies a profession's health and attack damage as transient attribute modifiers, never as the base value.
public final class ProfessionAttributes {

    public static final Identifier HEALTH_MODIFIER_ID = DataDrivenVillagers.id("profession_health");
    public static final Identifier ATTACK_MODIFIER_ID = DataDrivenVillagers.id("profession_attack");

    private ProfessionAttributes() {
    }

    /// Sets or drops both modifiers for the villager's current profession; keeps the health ratio if max health moves.
    public static void apply(Villager villager) {
        Optional<ProfessionDefinition> definition = ProfessionBehaviours.of(villager);
        applyAttack(villager, definition.flatMap(ProfessionDefinition::attack).map(Attack::damage).orElse(null));
        applyHealth(villager, definition.flatMap(ProfessionDefinition::health).orElse(null));
    }

    private static void applyAttack(Villager villager, Double damage) {
        AttributeInstance attribute = villager.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attribute == null) {
            return;
        }
        if (damage == null) {
            attribute.removeModifier(ATTACK_MODIFIER_ID);
            return;
        }
        attribute.addOrUpdateTransientModifier(new AttributeModifier(
                ATTACK_MODIFIER_ID, damage - Attack.DEFAULT_DAMAGE, AttributeModifier.Operation.ADD_VALUE));
    }

    /// A villager leaving a high-health job keeps its health share of the old max, not the raw points.
    private static void applyHealth(Villager villager, Double health) {
        AttributeInstance attribute = villager.getAttribute(Attributes.MAX_HEALTH);
        if (attribute == null) {
            return;
        }
        double oldMax = attribute.getValue();
        if (health == null) {
            attribute.removeModifier(HEALTH_MODIFIER_ID);
        } else {
            attribute.addOrUpdateTransientModifier(new AttributeModifier(HEALTH_MODIFIER_ID,
                    health - ProfessionDefinition.VANILLA_HEALTH, AttributeModifier.Operation.ADD_VALUE));
        }

        double newMax = attribute.getValue();
        if (newMax != oldMax && oldMax > 0 && villager.getHealth() > 0) {
            villager.setHealth((float) (villager.getHealth() * newMax / oldMax));
        }
    }
}
