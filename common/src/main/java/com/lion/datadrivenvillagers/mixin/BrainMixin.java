package com.lion.datadrivenvillagers.mixin;

import com.lion.datadrivenvillagers.profession.PlannedBrain;
import com.lion.datadrivenvillagers.profession.ScheduleDefinition;
import com.lion.datadrivenvillagers.profession.ScheduleParser;
import com.lion.datadrivenvillagers.profession.VillagerSchedules;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.phys.Vec3;

@Mixin(Brain.class)
public abstract class BrainMixin<E extends LivingEntity> implements PlannedBrain {

    @Shadow
    private long lastScheduleUpdate;

    @Shadow
    @Final
    private Set<Activity> activeActivities;

    @Unique
    private ScheduleDefinition datadrivenvillagers$plan;

    @Unique
    private int datadrivenvillagers$timeOfDay;

    @Shadow
    public abstract void setActiveActivityIfPossible(Activity activity);

    @Override
    public void datadrivenvillagers$setPlan(ScheduleDefinition plan) {
        datadrivenvillagers$plan = plan;
    }

    @Override
    public ScheduleDefinition datadrivenvillagers$plan() {
        return datadrivenvillagers$plan;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void datadrivenvillagers$readClock(ServerLevel world, E entity, CallbackInfo ci) {
        if (datadrivenvillagers$plan == null) {
            return;
        }
        datadrivenvillagers$timeOfDay = (int) (world.getOverworldClockTime() % ScheduleParser.DAY_LENGTH);
    }

    @Inject(method = "updateActivityFromSchedule", at = @At("HEAD"), cancellable = true)
    private void datadrivenvillagers$refreshFromPlan(EnvironmentAttributeSystem attributes, long time,
                                                     Vec3 pos, CallbackInfo ci) {
        if (datadrivenvillagers$plan == null) {
            return;
        }
        ci.cancel();
        if (time - lastScheduleUpdate <= 20) {
            return;
        }
        lastScheduleUpdate = time;
        Activity planned = VillagerSchedules.activityAt(datadrivenvillagers$plan, datadrivenvillagers$timeOfDay);
        if (!activeActivities.contains(planned)) {
            setActiveActivityIfPossible(planned);
        }
    }
}
