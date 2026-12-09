package com.lion.datadrivenvillagers.mixin;

import com.lion.datadrivenvillagers.profession.PlannedBrain;
import com.lion.datadrivenvillagers.profession.ScheduleDefinition;
import com.lion.datadrivenvillagers.profession.ScheduleParser;
import com.lion.datadrivenvillagers.profession.VillagerSchedules;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.brain.Activity;
import net.minecraft.entity.ai.brain.Brain;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.attribute.WorldEnvironmentAttributeAccess;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

@Mixin(Brain.class)
public abstract class BrainMixin<E extends LivingEntity> implements PlannedBrain {

    @Shadow
    private long activityStartTime;

    @Shadow
    @Final
    private Set<Activity> possibleActivities;

    @Unique
    private ScheduleDefinition datadrivenvillagers$plan;

    @Unique
    private int datadrivenvillagers$timeOfDay;

    @Shadow
    public abstract void doExclusively(Activity activity);

    @Override
    public void datadrivenvillagers$setPlan(ScheduleDefinition plan) {
        datadrivenvillagers$plan = plan;
    }

    @Override
    public ScheduleDefinition datadrivenvillagers$plan() {
        return datadrivenvillagers$plan;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void datadrivenvillagers$readClock(ServerWorld world, E entity, CallbackInfo ci) {
        if (datadrivenvillagers$plan == null) {
            return;
        }
        datadrivenvillagers$timeOfDay = (int) (world.getTimeOfDay() % ScheduleParser.DAY_LENGTH);
    }

    @Inject(method = "refreshActivities", at = @At("HEAD"), cancellable = true)
    private void datadrivenvillagers$refreshFromPlan(WorldEnvironmentAttributeAccess attributes, long time,
                                                     Vec3d pos, CallbackInfo ci) {
        if (datadrivenvillagers$plan == null) {
            return;
        }
        ci.cancel();
        if (time - activityStartTime <= 20) {
            return;
        }
        activityStartTime = time;
        Activity planned = VillagerSchedules.activityAt(datadrivenvillagers$plan, datadrivenvillagers$timeOfDay);
        if (!possibleActivities.contains(planned)) {
            doExclusively(planned);
        }
    }
}
