package com.lion.datadrivenvillagers.profession;

import net.minecraft.entity.ai.brain.Activity;
import net.minecraft.util.Identifier;

import java.util.Optional;

public final class VillagerSchedules {

    private VillagerSchedules() {
    }

    /// `profession` is the vanilla id for an override; returns the plan it asks for, absent when vanilla decides.
    public static Optional<ScheduleDefinition> of(Identifier profession) {
        return ProfessionRegistry.get(profession).flatMap(ProfessionDefinition::schedule);
    }

    public static Activity activityAt(ScheduleDefinition plan, int timeOfDay) {
        return switch (plan.activityAt(timeOfDay)) {
            case IDLE -> Activity.IDLE;
            case WORK -> Activity.WORK;
            case MEET -> Activity.MEET;
            case REST -> Activity.REST;
        };
    }
}
