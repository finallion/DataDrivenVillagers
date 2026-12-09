package com.lion.datadrivenvillagers.profession;

import com.lion.datadrivenvillagers.TexturedDefinition;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/// One parsed profession file. Pure data; identifiers are resolved against the registries in
/// {@link ProfessionLoader}. Fields marked "per villager" are looked up at runtime through the
/// profession id, so they follow a reload and apply to overrides; the others are frozen into the
/// `VillagerProfession`/`PoiType` record at registration.
public record ProfessionDefinition(
        Identifier id,
        Optional<Identifier> overrides,
        List<Identifier> workstations,
        List<Identifier> addWorkstations,
        boolean allowNaturalBlock,
        Optional<String> displayName,
        Optional<Identifier> texture,
        Optional<String> textureFile,
        Optional<Identifier> zombieTexture,
        Optional<String> zombieTextureFile,
        HatKind hat,
        Optional<Identifier> workSound,
        List<Identifier> gatherable,
        List<Identifier> secondarySites,
        Optional<Identifier> gift,
        Optional<ScheduleDefinition> schedule,
        WorkBehaviour workBehaviour,
        Fears fears,
        Optional<Attack> attack,
        Optional<Double> health,
        List<Identifier> villages,
        int ticketCount,
        int searchDistance
) implements TexturedDefinition {

    public static final double VANILLA_HEALTH = 20.0;

    public String name() {
        return id.getPath();
    }

    /// Runtime lookups (texture, hat, gift) key on this, not on {@link #id}.
    public Identifier target() {
        return overrides.orElse(id);
    }

    public boolean isOverride() {
        return overrides.isPresent();
    }

    /// An override's own additions, or the base profession's full list.
    public List<Identifier> ownBlocks() {
        return isOverride() ? addWorkstations : workstations;
    }

    /// Built from {@link #id}, not {@link #target()}, so an override's texture stays in our namespace.
    @Override
    public Identifier vanillaTextureId(String entityType) {
        return id.withPath(path -> "textures/entity/" + entityType + "/profession/" + path + ".png");
    }
}
