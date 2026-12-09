package com.lion.datadrivenvillagers.profession;

import java.util.Optional;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/// The per-villager questions the behaviour mixins and `/ddv why` ask. Everything here is looked
/// up through the profession id on every call, so it follows a reload and works for overrides.
public final class ProfessionBehaviours {

    private ProfessionBehaviours() {
    }

    public static Optional<ProfessionDefinition> of(Holder<VillagerProfession> profession) {
        return profession.unwrapKey().map(ResourceKey::identifier).flatMap(ProfessionRegistry::get);
    }

    public static Optional<ProfessionDefinition> of(Villager villager) {
        return of(villager.getVillagerData().profession());
    }

    /// Whether the vanilla `Holder.is(FARMER)` checks should also say yes for this profession.
    public static boolean countsAsFarmer(Holder<VillagerProfession> profession) {
        return of(profession).map(definition -> definition.workBehaviour() == WorkBehaviour.FARM).orElse(false);
    }

    /// `flees_only_from` has the last word, so an entity it does not name is a firm no, unlike `flees_from`.
    public static Optional<Boolean> fears(LivingEntity villager, LivingEntity other) {
        if (!(villager instanceof Villager entity)) {
            return Optional.empty();
        }
        Optional<ProfessionDefinition> definition = of(entity);
        if (definition.isEmpty()) {
            return Optional.empty();
        }
        Identifier type = BuiltInRegistries.ENTITY_TYPE.getKey(other.getType());
        // An attack target is never feared, or the panic task and the attack task fight over the same tick.
        if (definition.get().attack().map(attack -> attack.of(type).isPresent()).orElse(false)) {
            return Optional.of(false);
        }
        Fears fears = definition.get().fears();
        if (!fears.isSet()) {
            return Optional.empty();
        }
        Optional<EntityRange> fear = fears.of(type);
        if (fear.isPresent()) {
            double distance = fear.get().distance();
            boolean close = other.distanceToSqr(villager) <= distance * distance;
            // Out of range is "not yet"; only a replacing list turns that into a no.
            return close || fears.replacesVanilla() ? Optional.of(close) : Optional.empty();
        }
        return fears.replacesVanilla() ? Optional.of(false) : Optional.empty();
    }

    /// Vanilla's pick: the first registered profession whose `heldWorkstation` accepts the point of interest.
    public static Optional<Holder.Reference<VillagerProfession>> professionFor(
            Holder<PoiType> poi) {
        return BuiltInRegistries.VILLAGER_PROFESSION.listElements()
                .filter(entry -> entry.value().heldJobSite().test(poi))
                .findFirst();
    }

    /// Refuses only when the profession's file names villager types and this type is not among them.
    public static Optional<String> refusal(Villager villager, Holder<PoiType> poi) {
        Optional<Holder.Reference<VillagerProfession>> profession = professionFor(poi);
        if (profession.isEmpty()) {
            return Optional.empty();
        }
        Optional<ProfessionDefinition> definition = of(profession.get());
        if (definition.isEmpty() || definition.get().villages().isEmpty()) {
            return Optional.empty();
        }
        Identifier type = villager.getVillagerData().type().unwrapKey().map(ResourceKey::identifier).orElse(null);
        if (type != null && definition.get().villages().contains(type)) {
            return Optional.empty();
        }
        return Optional.of(profession.get().key().identifier() + " is for " + definition.get().villages()
                + " villagers, this one is " + type);
    }

    /// A memory that this brain does not register reads as empty.
    public static <T> Optional<T> memory(Brain<?> brain, MemoryModuleType<T> type) {
        return Optional.ofNullable(brain.getMemoryInternal(type)).flatMap(value -> value);
    }

    /// Whether what last hurt this villager is an attack target. The panic task asks before panicking.
    public static boolean hurtByATarget(LivingEntity entity) {
        if (!(entity instanceof Villager villager)) {
            return false;
        }
        Optional<Attack> attack = of(villager).flatMap(ProfessionDefinition::attack);
        if (attack.isEmpty()) {
            return false;
        }
        return memory(villager.getBrain(), MemoryModuleType.HURT_BY_ENTITY)
                .map(by -> attack.get().of(BuiltInRegistries.ENTITY_TYPE.getKey(by.getType())).isPresent())
                .orElse(false);
    }
    /// The nearest visible attack target, empty for a profession without `attacks`.
    public static Optional<LivingEntity> target(Villager villager) {
        Optional<Attack> attack = of(villager).flatMap(ProfessionDefinition::attack);
        if (attack.isEmpty() || villager.isBaby()) {
            return Optional.empty();
        }
        return memory(villager.getBrain(), MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES)
                .flatMap(visible -> visible.findClosest(other -> wanted(villager, attack.get(), other)));
    }

    private static boolean wanted(Villager villager, Attack attack, LivingEntity other) {
        if (!other.isAlive()) {
            return false;
        }
        Optional<EntityRange> target = attack.of(BuiltInRegistries.ENTITY_TYPE.getKey(other.getType()));
        if (target.isEmpty()) {
            return false;
        }
        double distance = target.get().distance();
        return other.distanceToSqr(villager) <= distance * distance;
    }
}
