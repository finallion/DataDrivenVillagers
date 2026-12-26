package com.lion.datadrivenvillagers;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;

/// Vanilla datafixers do not change config files, so old ids need this map.
public final class RenamedIds {

    private static final Map<Identifier, Identifier> RENAMED = Map.of(
            Identifier.withDefaultNamespace("grass"), Identifier.withDefaultNamespace("short_grass"),
            Identifier.withDefaultNamespace("scute"), Identifier.withDefaultNamespace("turtle_scute"),
            Identifier.withDefaultNamespace("chain"), Identifier.withDefaultNamespace("iron_chain"));
    private static final Set<Identifier> LOGGED = ConcurrentHashMap.newKeySet();

    private RenamedIds() {}

    public static Identifier blockOrItem(Identifier id) {
        Identifier renamed = RENAMED.get(id);

        if (renamed == null) {
            return id;
        }

        if (LOGGED.add(id)) {
            DataDrivenVillagers.LOGGER.info("Old Minecraft id {} is now {}. Update the definition file.", id, renamed);
        }

        return renamed;
    }

    public static List<Identifier> blocksOrItems(List<Identifier> ids) {
        return ids.stream()
                .map(RenamedIds::blockOrItem)
                .toList();
    }
}
