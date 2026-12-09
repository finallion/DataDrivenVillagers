package com.lion.datadrivenvillagers.command;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.lion.datadrivenvillagers.profession.ProfessionBehaviours;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/// Who holds the places on a job site block: villagers working there or on the way.
/// A place this misses is not proof the holder is gone: it may be out of range or unloaded.
final class Holders {

    /// Wider than the 48-block station list, but still finite: a distant holder is not found here.
    private static final double REACH = 96;

    private final Map<BlockPos, Integer> working = new HashMap<>();
    private final Map<BlockPos, Integer> coming = new HashMap<>();
    private int unaccountedFor;

    private Holders() {
    }

    static Holders around(ServerLevel world, BlockPos centre) {
        Holders holders = new Holders();
        AABB box = AABB.ofSize(Vec3.atCenterOf(centre), REACH * 2, REACH * 2, REACH * 2);
        for (Villager villager : world.getEntitiesOfClass(Villager.class, box, any -> true)) {
            Brain<Villager> brain = villager.getBrain();
            count(brain, MemoryModuleType.JOB_SITE, world, holders.working);
            count(brain, MemoryModuleType.POTENTIAL_JOB_SITE, world, holders.coming);
        }
        return holders;
    }

    private static void count(Brain<Villager> brain, MemoryModuleType<GlobalPos> memory,
                              ServerLevel world, Map<BlockPos, Integer> into) {
        ProfessionBehaviours.memory(brain, memory)
                .filter(pos -> pos.dimension().equals(world.dimension()))
                .ifPresent(pos -> into.merge(pos.pos(), 1, Integer::sum));
    }

    /// "1/3 free, 1 working there, 1 not accounted for". Also counts towards {@link #unaccountedNote}.
    String describe(PoiRecord station) {
        int free = station.getFreeTickets();
        int total = station.getPoiType().value().maxTickets();
        int taken = total - free;
        if (taken <= 0) {
            return free + "/" + total + " free";
        }
        int workers = working.getOrDefault(station.getPos(), 0);
        int walking = coming.getOrDefault(station.getPos(), 0);
        int unaccounted = taken - workers - walking;
        List<String> who = new ArrayList<>();
        if (workers > 0) {
            who.add(workers + " working there");
        }
        if (walking > 0) {
            who.add(walking + " on the way");
        }
        if (unaccounted > 0) {
            who.add(unaccounted + " not accounted for");
            unaccountedFor += unaccounted;
        }
        return free + "/" + total + " free, " + String.join(", ", who);
    }

    /// Summary suffix for places this scan could not account for; call after every {@link #describe}.
    String unaccountedNote() {
        if (unaccountedFor == 0) {
            return "";
        }
        return "; " + unaccountedFor + " place(s) not accounted for within " + (int) REACH
                + " blocks: the holder may be further away or its chunk may not be loaded";
    }
}
