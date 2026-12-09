package com.lion.datadrivenvillagers.mixin;

import com.lion.datadrivenvillagers.profession.JobSiteTickets;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.behavior.PoiCompetitorScan;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/// Lets a station with more than one ticket hold more than one villager. `competesForSameJobsite` is
/// the filter that decides whether a visible villager is a rival for this block; answering false for
/// a shared station of ours means the competition finds nobody and strips nobody of the job. See
/// `JobSiteTickets`. Other job sites compete as before.
@Mixin(PoiCompetitorScan.class)
public abstract class WorkStationCompetitionTaskMixin {

    @Inject(method = "competesForSameJobsite", at = @At("HEAD"), cancellable = true)
    private static void datadrivenvillagers$shareTheStation(
            GlobalPos site,
            Holder<PoiType> poi,
            Villager other,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (JobSiteTickets.isShared(poi)) {
            cir.setReturnValue(false);
        }
    }
}
