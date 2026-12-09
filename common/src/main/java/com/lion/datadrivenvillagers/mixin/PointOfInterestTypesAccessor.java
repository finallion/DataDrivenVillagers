package com.lion.datadrivenvillagers.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Map;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/// Lets the loader read and fill the block-state-to-type map vanilla keeps for its own types only.
@Mixin(PoiTypes.class)
public interface PointOfInterestTypesAccessor {

    @Accessor("TYPE_BY_STATE")
    static Map<BlockState, Holder<PoiType>> ddv$poiStatesToType() {
        throw new AssertionError();
    }

    @Invoker("getBlockStates")
    static Set<BlockState> ddv$getStatesOfBlock(Block block) {
        throw new AssertionError();
    }
}
