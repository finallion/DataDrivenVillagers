package com.lion.datadrivenvillagers.structure;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// Checks the plot against the shape a structure block saves and against the two jigsaw blocks a village needs.
/// A jigsaw that does not attach is silently never placed.
class PlotGeneratorTest {

    private static final Identifier CAMPFIRE = Identifier.fromNamespaceAndPath("minecraft", "campfire");

    private static List<CompoundTag> blocks(CompoundTag plot) {
        List<CompoundTag> result = new ArrayList<>();
        ListTag list = plot.getListOrEmpty("blocks");
        for (int i = 0; i < list.size(); i++) {
            result.add(list.getCompoundOrEmpty(i));
        }
        return result;
    }

    private static String nameOf(CompoundTag plot, CompoundTag block) {
        int state = block.getIntOr("state", -1);
        return plot.getListOrEmpty("palette").getCompoundOrEmpty(state).getStringOr("Name", "");
    }

    private static List<CompoundTag> jigsaws(CompoundTag plot) {
        return blocks(plot).stream().filter(block -> nameOf(plot, block).equals("minecraft:jigsaw")).toList();
    }

    @Test
    void hasTheShapeOfAStructureFile() {
        CompoundTag plot = PlotGenerator.plot(CAMPFIRE, "plains", 4440);

        assertEquals(4440, plot.getIntOr("DataVersion", 0));
        assertEquals(3, plot.getListOrEmpty("size").size());
        assertEquals(5, plot.getListOrEmpty("size").getIntOr(0, 0));
        assertTrue(plot.contains("entities"));
        int palette = plot.getListOrEmpty("palette").size();
        for (CompoundTag block : blocks(plot)) {
            int state = block.getIntOr("state", -1);
            assertTrue(state >= 0 && state < palette, "state index " + state + " points into the palette");
            assertEquals(3, block.getListOrEmpty("pos").size());
        }
    }

    @Test
    void standsOnTheStreetAndBringsItsOwnVillager() {
        CompoundTag plot = PlotGenerator.plot(CAMPFIRE, "desert", 4440);
        List<CompoundTag> jigsaws = jigsaws(plot);
        assertEquals(2, jigsaws.size());

        CompoundTag entrance = jigsaws.stream()
                .filter(j -> j.getCompoundOrEmpty("nbt").getStringOr("name", "").equals("minecraft:building_entrance"))
                .findFirst().orElseThrow();
        CompoundTag entranceNbt = entrance.getCompoundOrEmpty("nbt");
        assertEquals("minecraft:village/desert/streets", entranceNbt.getStringOr("pool", ""));
        assertEquals("minecraft:building_entrance", entranceNbt.getStringOr("target", ""));
        assertEquals("aligned", entranceNbt.getStringOr("joint", ""));
        assertEquals(0, entrance.getListOrEmpty("pos").getIntOr(0, -1), "on the west edge");
        assertEquals(0, entrance.getListOrEmpty("pos").getIntOr(1, -1), "at street level");
        assertEquals("west_up", plot.getListOrEmpty("palette")
                .getCompoundOrEmpty(entrance.getIntOr("state", -1))
                .getCompoundOrEmpty("Properties").getStringOr("orientation", ""));

        CompoundTag resident = jigsaws.stream()
                .filter(j -> j.getCompoundOrEmpty("nbt").getStringOr("pool", "").endsWith("/villagers"))
                .findFirst().orElseThrow();
        assertEquals("minecraft:village/desert/villagers", resident.getCompoundOrEmpty("nbt").getStringOr("pool", ""));
        assertEquals("minecraft:bottom", resident.getCompoundOrEmpty("nbt").getStringOr("name", ""));
        assertEquals(0, resident.getListOrEmpty("pos").getIntOr(1, -1), "in the floor");
    }

    @Test
    void putsTheWorkstationUnderTheRoof() {
        CompoundTag plot = PlotGenerator.plot(CAMPFIRE, "taiga", 4440);
        List<CompoundTag> stations = blocks(plot).stream()
                .filter(block -> nameOf(plot, block).equals("minecraft:campfire")).toList();
        assertEquals(1, stations.size());
        assertEquals(1, stations.get(0).getListOrEmpty("pos").getIntOr(1, -1), "standing on the floor");
    }

    @Test
    void buildsInTheMaterialsOfTheVillage() {
        assertTrue(plot("desert").contains("minecraft:sandstone"));
        assertTrue(plot("savanna").contains("minecraft:acacia_planks"));
        assertTrue(plot("snowy").contains("minecraft:snow_block"));
        assertTrue(plot("plains").contains("minecraft:oak_log"));
        assertTrue(plot("somebody_elses_pool").contains("minecraft:oak_log"), "unknown villages build like plains");
    }

    private static List<String> plot(String village) {
        CompoundTag plot = PlotGenerator.plot(CAMPFIRE, village, 4440);
        List<String> names = new ArrayList<>();
        ListTag palette = plot.getListOrEmpty("palette");
        for (int i = 0; i < palette.size(); i++) {
            names.add(palette.getCompoundOrEmpty(i).getStringOr("Name", ""));
        }
        return names;
    }

    @Test
    void readsTheVillageOffThePoolId() {
        assertEquals("desert", PlotGenerator.villageOf(Identifier.fromNamespaceAndPath("minecraft", "village/desert/houses")));
        assertEquals("snowy", PlotGenerator.villageOf(Identifier.fromNamespaceAndPath("minecraft", "village/snowy/decor")));
        assertEquals("plains", PlotGenerator.villageOf(Identifier.fromNamespaceAndPath("othermod", "market/stalls")));
    }
}
