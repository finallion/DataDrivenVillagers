package com.lion.datadrivenvillagers.mixin;

import com.lion.datadrivenvillagers.profession.ProfessionBehaviours;
import com.lion.datadrivenvillagers.profession.ProfessionRegistry;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.datafixers.util.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.AcquirePoi;
import net.minecraft.world.entity.ai.behavior.declarative.MemoryAccessor;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.Villager;

/// Filters job sites a profession reserves for `villages` out of the POI search for villagers of the wrong type.
/// Filtering at the search, not at the taking: refusing in `AssignProfessionFromJobSite` makes the villager find, forget and re-find the block every tick.
/// The lambda `lambda$create$3` is the one place the search knows the entity. Beds and bells pass through.
@Mixin(AcquirePoi.class)
public abstract class FindPointOfInterestTaskMixin {

    @WrapOperation(method = "lambda$create$3(ZLorg/apache/commons/lang3/mutable/MutableLong;Lit/unimi/dsi/fastutil/longs/Long2ObjectMap;Ljava/util/function/Predicate;Ljava/util/function/BiPredicate;Lnet/minecraft/world/entity/ai/behavior/declarative/MemoryAccessor;Ljava/util/Optional;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/PathfinderMob;J)Z",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/ai/village/poi/PoiManager;findAllClosestFirstWithType(Ljava/util/function/Predicate;Ljava/util/function/Predicate;Lnet/minecraft/core/BlockPos;ILnet/minecraft/world/entity/ai/village/poi/PoiManager$Occupancy;)Ljava/util/stream/Stream;"))
    private static Stream<Pair<Holder<PoiType>, BlockPos>> datadrivenvillagers$skipReservedJobs(
            PoiManager storage, Predicate<Holder<PoiType>> typePredicate,
            Predicate<BlockPos> positionPredicate, BlockPos center, int radius,
            PoiManager.Occupancy status,
            Operation<Stream<Pair<Holder<PoiType>, BlockPos>>> original,
            boolean onlyRunIfChild, org.apache.commons.lang3.mutable.MutableLong nextUpdate,
            it.unimi.dsi.fastutil.longs.Long2ObjectMap<?> positions, Predicate<?> unused,
            java.util.function.BiPredicate<?, ?> unusedToo, MemoryAccessor<?, ?> memory, java.util.Optional<?> entityStatus,
            ServerLevel world, PathfinderMob entity, long time) {
        Stream<Pair<Holder<PoiType>, BlockPos>> found =
                original.call(storage, typePredicate, positionPredicate, center, radius, status);
        if (!ProfessionRegistry.anyVillageRestrictions() || !(entity instanceof Villager villager)) {
            return found;
        }
        return found.filter(pair -> ProfessionBehaviours.refusal(villager, pair.getFirst()).isEmpty());
    }
}
