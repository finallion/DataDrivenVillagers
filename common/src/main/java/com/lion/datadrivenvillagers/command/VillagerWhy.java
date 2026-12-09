package com.lion.datadrivenvillagers.command;

import com.lion.datadrivenvillagers.mixin.MerchantEntityAccessor;
import com.lion.datadrivenvillagers.mixin.VillagerTypeAccessor;
import com.lion.datadrivenvillagers.profession.Attack;
import com.lion.datadrivenvillagers.profession.EntityRange;
import com.lion.datadrivenvillagers.profession.PlannedBrain;
import com.lion.datadrivenvillagers.profession.ProfessionBehaviours;
import com.lion.datadrivenvillagers.profession.ProfessionDefinition;
import com.lion.datadrivenvillagers.profession.ProfessionLoader;
import com.lion.datadrivenvillagers.profession.ScheduleDefinition;
import com.lion.datadrivenvillagers.profession.ScheduleParser;
import com.lion.datadrivenvillagers.profession.VillagerSchedules;
import com.lion.datadrivenvillagers.profession.WorkBehaviour;
import com.lion.datadrivenvillagers.type.TypeDefinition;
import com.lion.datadrivenvillagers.type.TypeRegistry;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/// `/ddv why villager [<target>]`: what one villager holds right now, mostly read out of its brain
/// memories: job, station, bed, plan versus current activity, sleep blockers, pickup state.
final class VillagerWhy {

    private static final double NEAREST_RADIUS = 16;
    private static final int STATION_RADIUS = 48;
    private static final int MAX_LISTED = 8;
    private static final double BED_REACH = 2.0;
    private static final int WAKE_COOLDOWN_TICKS = 100;
    private static final int TICKS_PER_MINUTE = 1200;

    private VillagerWhy() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("villager")
                .executes(Framed.framed(VillagerWhy::nearest))
                .then(Commands.argument("target", EntityArgument.entity())
                        .executes(Framed.framed(VillagerWhy::targeted)));
    }

    private static int nearest(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        Vec3 at = source.getPosition();
        AABB box = AABB.ofSize(at, NEAREST_RADIUS * 2, NEAREST_RADIUS * 2, NEAREST_RADIUS * 2);
        LivingEntity closest = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity candidate : source.getLevel().getEntitiesOfClass(LivingEntity.class, box,
                entity -> entity instanceof Villager || entity instanceof ZombieVillager)) {
            double distance = candidate.distanceToSqr(at);
            if (distance < best) {
                best = distance;
                closest = candidate;
            }
        }
        if (closest == null) {
            source.sendFailure(Component.literal("No villager within " + (int) NEAREST_RADIUS + " blocks. Stand next "
                    + "to one, or name it: /ddv why villager @e[type=villager,limit=1,sort=nearest]"));
            return 0;
        }
        return reportAny(source, closest).send(source);
    }

    private static int targeted(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Entity entity = EntityArgument.getEntity(context, "target");
        if (!(entity instanceof Villager) && !(entity instanceof ZombieVillager)) {
            source.sendFailure(Component.literal(entity.getType().getDescription().getString() + " is not a villager."));
            return 0;
        }
        return reportAny(source, (LivingEntity) entity).send(source);
    }

    private static Report reportAny(CommandSourceStack source, LivingEntity entity) {
        return entity instanceof Villager villager ? report(source, villager)
                : zombie(source, (ZombieVillager) entity);
    }

    /// `releaseAllTickets` runs only on death or witch conversion, so curing a zombie leaves the old blocks taken.
    static Report zombie(CommandSourceStack source, ZombieVillager zombie) {
        Report report = new Report();
        ServerLevel world = (ServerLevel) zombie.level();
        BlockPos here = zombie.blockPosition();
        Holder<VillagerProfession> profession = zombie.getVillagerData().profession();
        Optional<ProfessionDefinition> definition = ProfessionBehaviours.of(profession);
        Identifier typeId = zombie.getVillagerData().type().unwrapKey().map(ResourceKey::identifier).orElse(null);

        report.header("zombie villager " + zombie.getUUID().toString().substring(0, 8) + " at " + here.toShortString(),
                (zombie.isBaby() ? "baby, " : "") + typeId + ", level " + zombie.getVillagerData().level()
                        + ", " + zombie.getVillagerXp() + " xp, " + (int) zombie.getHealth() + "/" + (int) zombie.getMaxHealth() + " health");

        if (profession.is(VillagerProfession.NONE)) {
            report.skipped("profession", "none, it had no job when it was bitten");
        } else {
            report.ok("profession", idOf(profession) + definition.map(d -> "  from " + d.name() + ".json").orElse("  vanilla")
                    + ", kept through the bite and through a cure");
            workstation(report, profession);
        }
        report.warn("job site and bed", "not remembered: a zombie's brain has no module for them. The places on the "
                + "old blocks stay taken, and a cured villager starts with an empty brain and never finds them again "
                + "- break and replace those blocks");
        report.extra("curing", Component.literal(zombie.isConverting()
                ? "in progress, it becomes a villager in a few minutes"
                : "not started: weakness effect, then a golden apple").withStyle(ChatFormatting.GRAY));
        stationsNearbyOf(report, world, here, null);
        return report;
    }

    static Report report(CommandSourceStack source, Villager villager) {
        Report report = new Report();
        ServerLevel world = (ServerLevel) villager.level();
        Brain<Villager> brain = villager.getBrain();
        BlockPos here = villager.blockPosition();

        Holder<VillagerProfession> profession = villager.getVillagerData().profession();
        Identifier professionId = idOf(profession);
        Optional<ProfessionDefinition> definition = ProfessionBehaviours.of(profession);
        Identifier typeId = villager.getVillagerData().type().unwrapKey().map(ResourceKey::identifier).orElse(null);

        report.header("villager " + villager.getUUID().toString().substring(0, 8) + " at " + here.toShortString(),
                (villager.isBaby() ? "baby, " : "") + typeId + ", level " + villager.getVillagerData().level()
                        + ", " + villager.getVillagerXp() + " xp, " + (int) villager.getHealth() + "/" + (int) villager.getMaxHealth() + " health");

        if (villager.isBaby()) {
            report.skipped("profession", "a baby has none, and plays until it grows up");
        } else if (profession.is(VillagerProfession.NONE)) {
            report.warn("profession", "none  looking for a job site, or none within reach");
        } else if (profession.is(VillagerProfession.NITWIT)) {
            report.warn("profession", "nitwit  never takes a job, by vanilla's rule");
        } else {
            // Vanilla professions without a file of ours are reported too.
            report.ok("profession", professionId + definition.map(d -> "  from " + d.name() + ".json"
                    + (d.isOverride() ? " (override)" : "")).orElse("  vanilla, no file of ours"));
            workstation(report, profession);
        }
        type(report, world, villager, typeId);

        trades(report, villager, profession);

        place(report, world, brain, MemoryModuleType.JOB_SITE, "job site", here,
                villager.isBaby() ? "" : "none claimed. A villager without one cannot work; "
                        + "/ddv why <profession> checks whether the block can be found at all.");
        ProfessionBehaviours.memory(brain, MemoryModuleType.POTENTIAL_JOB_SITE).ifPresent(potential ->
                report.extra("eyeing", Component.literal(potential.pos().toShortString() + ", "
                        + distance(here, potential) + " blocks, will take it on arrival" + refusal(villager, world, potential))
                        .withStyle(ChatFormatting.GRAY)));
        place(report, world, brain, MemoryModuleType.HOME, "bed", here,
                "none claimed. Without a bed the rest activity only walks indoors, and it wakes at any noise.");
        place(report, world, brain, MemoryModuleType.MEETING_POINT, "bell", here, "");

        stationsNearby(report, world, villager);
        schedule(report, world, brain, definition, villager);
        activity(report, brain, villager);
        sleep(report, world, brain, villager);
        attack(report, villager, definition);
        gathers(report, world, villager, brain, definition);
        memories(report, world, brain);
        behaviour(report, definition);

        return report;
    }

    /// Set at birth from the birth biome, never remembered again, so the current biome is only a witness.
    private static void type(Report report, ServerLevel world, Villager villager, Identifier typeId) {
        Optional<TypeDefinition> definition = typeId == null ? Optional.empty() : TypeRegistry.get(typeId);
        if (definition.isEmpty()) {
            report.ok("type", typeId + "  vanilla, no file of ours");
            return;
        }
        TypeDefinition d = definition.get();
        String texture = d.texture().map(id -> id + " from a resource pack")
                .or(() -> d.textureFile().map(file -> file + " next to the json"))
                .orElse("none");
        report.ok("type", typeId + "  from " + d.name() + ".json, texture " + texture);

        Holder<Biome> biome = world.getBiome(villager.blockPosition());
        Optional<ResourceKey<Biome>> key = biome.unwrapKey();
        if (key.isEmpty()) {
            return;
        }
        Identifier biomeId = key.get().identifier();
        ResourceKey<VillagerType> holder = VillagerTypeAccessor.ddv$biomeToType().get(key.get());
        String how;
        if (holder != null && holder.identifier().equals(typeId)) {
            if (d.biomes().contains(biomeId)) {
                how = "held by this type, named outright in the file";
            } else {
                how = "held by this type through " + d.biomeTags().stream()
                        .filter(tag -> biome.is(TagKey.create(Registries.BIOME, tag)))
                        .map(tag -> "#" + tag).findFirst().orElse("a tag");
            }
        } else {
            how = "held by " + (holder == null ? "no type" : holder.identifier())
                    + ", so it was born elsewhere or given the type by hand";
        }
        report.notes(List.of(new Note(true, "biome here " + biomeId + "  " + how)));
    }

    /// Read via accessor: calling `getOffers()` directly would trigger and cache the very build being diagnosed.
    private static void trades(Report report, Villager villager,
                               Holder<VillagerProfession> profession) {
        if (villager.isBaby() || profession.is(VillagerProfession.NONE)
                || profession.is(VillagerProfession.NITWIT)) {
            return;
        }
        int level = villager.getVillagerData().level();
        RegistryAccess registries = villager.level().registryAccess();
        int total = profession.unwrapKey().map(key -> TradeCounts.total(registries, key)).orElse(0);
        int forLevel = profession.unwrapKey().map(key -> TradeCounts.atLevel(registries, key, level)).orElse(0);
        MerchantOffers held = ((MerchantEntityAccessor) villager).ddv$offersOrNull();

        if (held == null && total == 0) {
            report.warn("trades", "none for this profession, and none built yet. Careful: the "
                    + "first right click builds his list from that nothing and he keeps it - "
                    + "bring the trades in before anyone clicks him");
        } else if (held == null && forLevel == 0) {
            report.warn("trades", total + " trade(s) for this profession, but NONE for his level "
                    + level + " - the first right click hands him only his own level's tier and "
                    + "caches the nothing he gets. Fill that tier, or summon at level 1 with Xp:1 "
                    + "(the Xp keeps the job)");
        } else if (held == null) {
            report.ok("trades", forLevel + " trade(s) waiting for his level; he builds his list "
                    + "on the first right click");
        } else if (held.isEmpty()) {
            if (forLevel > 0) {
                report.warn("trades", "his offer list is cached EMPTY: it was built when his "
                        + "level's tier had nothing, and vanilla never asks again. His tier has "
                        + forLevel + " trade(s) by now, and the empty list is not saved: unload "
                        + "the chunk or re-enter the world, then click him again");
            } else {
                report.warn("trades", "his offer list is cached EMPTY, and his level " + level
                        + " tier is STILL empty" + (total > 0 ? " (" + total + " trade(s) sit on "
                        + "other levels)" : "") + " - re-entering the world only rebuilds the "
                        + "same nothing. Fill his tier, or summon at level 1 with Xp:1");
            }
        } else {
            report.ok("trades", held.size() + " offer(s) held"
                    + (total == 0 ? ", built before the profession's trades went away" : ""));
        }
    }

    private static void place(Report report, ServerLevel world, Brain<Villager> brain,
                              MemoryModuleType<GlobalPos> memory, String what, BlockPos here, String ifMissing) {
        Optional<GlobalPos> pos = ProfessionBehaviours.memory(brain, memory);
        if (pos.isEmpty()) {
            if (ifMissing.isEmpty()) {
                report.skipped(what, "none");
            } else {
                report.warn(what, ifMissing);
            }
            return;
        }
        String where = pos.get().pos().toShortString() + ", " + distance(here, pos.get()) + " blocks";
        if (!pos.get().dimension().equals(world.dimension())) {
            report.warn(what, where + ", in " + pos.get().dimension().identifier() + ", another dimension");
            return;
        }
        if (!world.hasChunkAt(pos.get().pos())) {
            report.warn(what, where + ", not loaded");
            return;
        }
        BlockState state = world.getBlockState(pos.get().pos());
        Identifier block = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        Optional<Holder<PoiType>> poi = world.getPoiManager().getType(pos.get().pos());
        if (poi.isEmpty()) {
            if (memory == MemoryModuleType.MEETING_POINT) {
                // Unlike job site or bed, vanilla never drops a stale meeting-point memory.
                report.warn(what, where + ", " + block + " is no bell any more, stale: vanilla never "
                        + "forgets a meeting point, the next meet finds the new bell");
                return;
            }
            report.broken(what, where + ", " + block + " is no point of interest any more",
                    "the block was removed or replaced. The villager notices within a few seconds and "
                            + "forgets it; a worker loses the job with it.");
            return;
        }
        report.ok(what, where + ", " + block + ", " + tickets(world, pos.get().pos(), poi.get()));
    }


    /// A villager removed without dying never returns its ticket; only breaking and replacing the block frees it.
    private static String tickets(ServerLevel world, BlockPos pos, Holder<PoiType> poi) {
        int free = world.getPoiManager().getDebugPoiInfo(pos).freeTicketCount();
        int total = poi.value().maxTickets();
        return free + "/" + total + " place(s) free";
    }

    /// A villager with a job cannot switch, so only its own block is listed and the rest are counted.
    private static void stationsNearby(Report report, ServerLevel world, Villager villager) {
        if (villager.isBaby()) {
            return;
        }
        stationsNearbyOf(report, world, villager.blockPosition(), villager);
    }

    /// @param villager the one asking, for the `villages` check and the job filter; null for a zombie villager
    private static void stationsNearbyOf(Report report, ServerLevel world, BlockPos here, Villager villager) {
        Optional<Holder<PoiType>> own = villager == null ? Optional.empty() : ownJobSite(villager);
        List<PoiRecord> all = world.getPoiManager()
                .getInRange(poi -> poi.is(PoiTypeTags.ACQUIRABLE_JOB_SITE), here,
                        STATION_RADIUS, PoiManager.Occupancy.ANY)
                .sorted(Comparator.comparingDouble(poi -> poi.getPos().distSqr(here)))
                .toList();
        long leftOut = own.map(site -> all.stream().filter(poi -> !sameType(poi, site)).count()).orElse(0L);
        List<PoiRecord> stations = all.stream()
                .filter(poi -> own.map(site -> sameType(poi, site)).orElse(true))
                .limit(MAX_LISTED)
                .toList();
        String others = leftOut == 0 ? "" : ", " + leftOut + " of other jobs left out";
        if (stations.isEmpty()) {
            report.extra("stations", Component.literal("no " + own.map(site -> site.getRegisteredName() + " ").orElse("")
                    + "job site block within " + STATION_RADIUS + " blocks" + others).withStyle(ChatFormatting.GRAY));
            return;
        }
        Holders holders = Holders.around(world, here);
        List<Note> notes = new ArrayList<>();
        int withSpace = 0;
        for (PoiRecord station : stations) {
            boolean space = station.hasSpace();
            if (space) {
                withSpace++;
            }
            Optional<String> refusal = villager == null ? Optional.empty() : ProfessionBehaviours.refusal(villager, station.getPoiType());
            notes.add(new Note(space, station.getPoiType().getRegisteredName() + " at " + station.getPos().toShortString()
                    + ", " + String.format(Locale.ROOT, "%.1f", Math.sqrt(station.getPos().distSqr(here)))
                    + " blocks, " + holders.describe(station)
                    + refusal.map(r -> "  not for this villager: " + r).orElse("")));
        }
        report.extra("stations", Component.literal(stations.size() + " within " + STATION_RADIUS + " blocks, " + withSpace + " with a free place"
                        + others + holders.unaccountedNote())
                .withStyle(withSpace == 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        report.notes(notes, ChatFormatting.GREEN);
    }
    private static String distance(BlockPos from, GlobalPos to) {
        return String.format(Locale.ROOT, "%.1f", Math.sqrt(from.distSqr(to.pos())));
    }

    private static String refusal(Villager villager, ServerLevel world, GlobalPos potential) {
        ServerLevel siteWorld = world.getServer().getLevel(potential.dimension());
        if (siteWorld == null) {
            return "";
        }
        if (!siteWorld.hasChunkAt(potential.pos())) {
            return " - not loaded";
        }
        return siteWorld.getPoiManager().getType(potential.pos())
                .flatMap(poi -> ProfessionBehaviours.refusal(villager, poi))
                .map(reason -> " - NO, it will be turned away: " + reason)
                .orElse("");
    }

    /// The schedule the brain holds and what it says for the current hour.
    private static void schedule(Report report, ServerLevel world, Brain<Villager> brain,
                                 Optional<ProfessionDefinition> definition, Villager villager) {
        int time = (int) (world.getOverworldClockTime() % ScheduleParser.DAY_LENGTH);
        Activity planned = plannedActivity(villager, brain);
        String name;
        if (villager.isBaby()) {
            name = "vanilla baby plan";
        } else {
            name = definition.flatMap(ProfessionDefinition::schedule).map(ScheduleDefinition::name)
                    .map(plan -> plan + " (from the file)")
                    .orElse("vanilla default");
        }
        report.extra("plan", Component.literal(name + "  at " + time + " it says " + activityName(planned))
                .withStyle(ChatFormatting.GRAY));
    }

    private static void activity(Report report, Brain<Villager> brain, Villager villager) {
        Optional<Activity> current = brain.getActiveNonCoreActivity();
        Activity planned = plannedActivity(villager, brain);
        String doing = current.map(VillagerWhy::activityName).orElse("nothing but core");
        boolean jobless = villager.getVillagerData().profession().is(VillagerProfession.NONE)
                || villager.getVillagerData().profession().is(VillagerProfession.NITWIT);
        if (current.isPresent() && current.get() != planned && jobless && activityName(planned).equals("work")) {
            // Vanilla idles a jobless villager during "work".
            report.extra("doing", Component.literal(doing + "  the plan says work, but there is no job to do").withStyle(ChatFormatting.GRAY));
        } else if (current.isPresent() && current.get() != planned) {
            String why = switch (activityName(current.get())) {
                case "panic" -> "something hurt it or a hostile is near, see below";
                case "raid", "pre_raid" -> "a raid is on, and that outranks the clock";
                case "hide" -> "the bell rang, it hides until the bell is quiet";
                default -> "the plan switches within a second, so this is about to change";
            };
            report.extra("doing", Component.literal(doing + "  not what the plan says: " + why).withStyle(ChatFormatting.YELLOW));
        } else {
            report.extra("doing", Component.literal(doing + (villager.isSleeping() ? ", asleep" : "")).withStyle(ChatFormatting.GRAY));
        }
    }

    /// Mirrors the vanilla sleep start conditions, each reported separately.
    private static void sleep(Report report, ServerLevel world, Brain<Villager> brain, Villager villager) {
        if (villager.isBaby()) {
            return;
        }
        List<String> blockers = new ArrayList<>();
        Optional<GlobalPos> home = ProfessionBehaviours.memory(brain, MemoryModuleType.HOME);
        if (home.isEmpty()) {
            blockers.add("no bed claimed");
        } else {
            if (!home.get().dimension().equals(world.dimension())) {
                blockers.add("bed is in another dimension");
            } else if (!world.hasChunkAt(home.get().pos())) {
                blockers.add("bed is not loaded");
            } else {
                BlockState state = world.getBlockState(home.get().pos());
                if (!state.is(BlockTags.BEDS)) {
                    blockers.add("the claimed bed is not a bed any more");
                } else if (state.getValue(BedBlock.OCCUPIED)) {
                    blockers.add("the bed is occupied");
                }
                if (!home.get().pos().closerToCenterThan(villager.position(), BED_REACH)) {
                    blockers.add("bed is " + distance(villager.blockPosition(), home.get())
                            + " blocks away, has to be within " + (int) BED_REACH);
                }
            }
        }
        ProfessionBehaviours.memory(brain, MemoryModuleType.LAST_WOKEN).ifPresent(woken -> {
            long since = world.getGameTime() - woken;
            if (since < WAKE_COOLDOWN_TICKS) {
                blockers.add("woke " + since + " ticks ago, will not lie down again for "
                        + (WAKE_COOLDOWN_TICKS - since));
            }
        });
        if (villager.isPassenger()) {
            blockers.add("riding something");
        }

        if (villager.isSleeping()) {
            report.extra("sleep", Component.literal("asleep now").withStyle(ChatFormatting.GRAY));
        } else if (blockers.isEmpty()) {
            report.extra("sleep", Component.literal("may lie down the moment the plan says rest").withStyle(ChatFormatting.GRAY));
        } else {
            // Yellow only while the plan says rest.
            boolean restNow = activityName(plannedActivity(villager, brain)).equals("rest");
            report.extra("sleep", Component.literal((restNow ? "cannot right now: " : "could not right now, but the plan says "
                    + activityName(plannedActivity(villager, brain)) + ": ") + String.join("; ", blockers))
                    .withStyle(restNow ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        }
    }


    /// Attack damage read off the entity attribute, set only when the brain is built, so it can lag behind the file.
    private static void attack(Report report, Villager villager, Optional<ProfessionDefinition> definition) {
        Optional<Attack> attack = definition.flatMap(ProfessionDefinition::attack);
        if (attack.isEmpty()) {
            return;
        }
        double damage = villager.getAttributeValue(Attributes.ATTACK_DAMAGE);
        boolean asSet = Math.abs(damage - attack.get().damage()) < 1.0E-6;
        String targets = attack.get().targets().stream().map(EntityRange::describe).collect(Collectors.joining(", "));
        report.extra("attack", Component.literal(damage + " damage every " + attack.get().cooldown() + " ticks, goes after "
                + targets + (asSet ? "" : "  the file says " + attack.get().damage() + ", the brain was not rebuilt since"))
                .withStyle(asSet ? ChatFormatting.GRAY : ChatFormatting.YELLOW));
    }
    /// Read off `VillagerProfession`, not the file; `gatherable_items` copies once at registration.
    private static void gathers(Report report, ServerLevel world, Villager villager,
                                Brain<Villager> brain, Optional<ProfessionDefinition> definition) {
        Set<Item> inGame = villager.getVillagerData().profession().value().requestedItems();
        List<Identifier> inFile = definition.map(ProfessionDefinition::gatherable).orElse(List.of());
        if (inGame.isEmpty() && inFile.isEmpty()) {
            return;
        }

        Set<Identifier> running = inGame.stream().map(BuiltInRegistries.ITEM::getKey)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        String names = running.isEmpty() ? "nothing"
                : running.stream().map(Identifier::toString).collect(Collectors.joining(", "));
        boolean same = running.equals(new LinkedHashSet<>(inFile));
        report.extra("picks up", Component.literal(names + (same ? "" : "  the file says " + inFile
                        + ", which only reaches the game after a restart"))
                .withStyle(same ? ChatFormatting.GRAY : ChatFormatting.YELLOW));

        int free = 0;
        for (int slot = 0; slot < villager.getInventory().getContainerSize(); slot++) {
            if (villager.getInventory().getItem(slot).isEmpty()) {
                free++;
            }
        }
        List<String> blocked = new ArrayList<>();
        // Reading nbt sets CanPickUpLoot to false and overwrites the constructor default.
        if (!villager.canPickUpLoot()) {
            blocked.add("its CanPickUpLoot flag is off, so it can never take anything - loading a "
                    + "villager from nbt sets that flag to false, which is what /summon does. Fix it "
                    + "with /data merge entity <target> {CanPickUpLoot:1b}");
        }
        // mob_griefing is checked after the item list, so the villager still walks to the item and stops.
        if (!world.getGameRules().get(GameRules.MOB_GRIEFING)) {
            blocked.add("the mob_griefing game rule is off, and while it is no mob picks up anything "
                    + "at all - it is checked after the item list, so wanting an item changes nothing");
        }
        if (free == 0) {
            blocked.add("its inventory is full, and a full villager picks up nothing at all");
        }
        ProfessionBehaviours.memory(brain, MemoryModuleType.ITEM_PICKUP_COOLDOWN_TICKS)
                .ifPresent(ticks -> blocked.add("it is on a pickup cooldown for another " + ticks + " ticks"));
        if (!blocked.isEmpty()) {
            report.extra("but", Component.literal(String.join("; ", blocked)).withStyle(ChatFormatting.YELLOW));
        }

        ProfessionBehaviours.memory(brain, MemoryModuleType.NEAREST_VISIBLE_WANTED_ITEM).ifPresent(item -> {
            // Vanilla's pickup box: the bounding box widened 1 block sideways and 0 upwards.
            boolean reachable = villager.getBoundingBox().inflate(1.0, 0.0, 1.0)
                    .intersects(item.getBoundingBox());
            double up = item.getY() - villager.getY();
            report.extra("wants", Component.literal(item.getItem().getCount() + "x "
                    + BuiltInRegistries.ITEM.getKey(item.getItem().getItem()) + ", "
                    + String.format(Locale.ROOT, "%.1f", item.distanceTo(villager)) + " blocks away, "
                    + String.format(Locale.ROOT, "%.1f", Math.abs(up))
                    + (up < 0 ? " below" : " above") + " its feet").withStyle(ChatFormatting.GRAY));

            if (!reachable) {
                report.extra("cannot reach", Component.literal("a villager only reaches into its own "
                        + "bounding box widened by one block sideways and none upwards, so this item "
                        + "is out of reach where it lies. Put it on the block it stands on.")
                        .withStyle(ChatFormatting.YELLOW));
            } else if (item.hasPickUpDelay()) {
                report.extra("cannot reach", Component.literal("the item still has a pickup delay running")
                        .withStyle(ChatFormatting.YELLOW));
            }
        });
    }

    private static void memories(Report report, ServerLevel world, Brain<Villager> brain) {
        long now = world.getGameTime();
        List<String> said = new ArrayList<>();
        ProfessionBehaviours.memory(brain, MemoryModuleType.LAST_SLEPT).ifPresent(t -> said.add("slept " + ago(now, t)));
        ProfessionBehaviours.memory(brain, MemoryModuleType.LAST_WOKEN).ifPresent(t -> said.add("woke " + ago(now, t)));
        ProfessionBehaviours.memory(brain, MemoryModuleType.LAST_WORKED_AT_POI).ifPresent(t -> said.add("worked " + ago(now, t)));
        ProfessionBehaviours.memory(brain, MemoryModuleType.HEARD_BELL_TIME).ifPresent(t -> said.add("heard the bell " + ago(now, t)));
        if (!said.isEmpty()) {
            report.extra("last", Component.literal(String.join(", ", said)).withStyle(ChatFormatting.GRAY));
        }

        List<String> danger = new ArrayList<>();
        ProfessionBehaviours.memory(brain, MemoryModuleType.HURT_BY).ifPresent(source -> danger.add("hurt by " + source.getMsgId()));
        ProfessionBehaviours.memory(brain, MemoryModuleType.HURT_BY_ENTITY).ifPresent(entity -> danger.add("hurt by " + describe(entity)));
        ProfessionBehaviours.memory(brain, MemoryModuleType.NEAREST_HOSTILE).ifPresent(entity -> danger.add("hostile near: " + describe(entity)));
        ProfessionBehaviours.memory(brain, MemoryModuleType.ATTACK_TARGET).ifPresent(entity -> danger.add("going after " + describe(entity)));
        if (ProfessionBehaviours.memory(brain, MemoryModuleType.GOLEM_DETECTED_RECENTLY).orElse(false)) {
            danger.add("saw a golem recently");
        }
        if (!danger.isEmpty()) {
            report.extra("danger", Component.literal(String.join(", ", danger)).withStyle(ChatFormatting.YELLOW));
        }
    }

    private static void behaviour(Report report, Optional<ProfessionDefinition> definition) {
        if (definition.isEmpty()) {
            return;
        }
        ProfessionDefinition d = definition.get();
        List<String> said = new ArrayList<>();
        if (d.workBehaviour() == WorkBehaviour.FARM) {
            said.add("farms");
        }
        if (d.fears().isSet()) {
            said.add("fears " + d.fears().describe());
        }
        d.attack().ifPresent(attack -> said.add("attacks " + attack.describe()));
        d.health().ifPresent(health -> said.add("health " + health));
        if (!d.villages().isEmpty()) {
            said.add("job only for " + d.villages());
        }
        if (!said.isEmpty()) {
            report.extra("file says", Component.literal(String.join(", ", said) + "  /ddv why " + d.name() + " has the detail")
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    private static String describe(LivingEntity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()) + " at " + entity.blockPosition().toShortString();
    }

    private static String ago(long now, long then) {
        long ticks = now - then;
        if (ticks < TICKS_PER_MINUTE) {
            return ticks + " ticks ago";
        }
        return String.format(Locale.ROOT, "%.1f min ago", ticks / (double) TICKS_PER_MINUTE);
    }

    private static Activity plannedActivity(Villager villager, Brain<Villager> brain) {
        Level world = villager.level();
        ScheduleDefinition plan = ((PlannedBrain) brain).datadrivenvillagers$plan();
        if (plan != null) {
            return VillagerSchedules.activityAt(plan, (int) (world.getOverworldClockTime() % ScheduleParser.DAY_LENGTH));
        }
        return world.environmentAttributes().getValue(villager.isBaby()
                ? EnvironmentAttributes.BABY_VILLAGER_ACTIVITY
                : EnvironmentAttributes.VILLAGER_ACTIVITY, villager.position());
    }

    private static String activityName(Activity activity) {
        return BuiltInRegistries.ACTIVITY.getKey(activity) == null ? activity.toString() : BuiltInRegistries.ACTIVITY.getKey(activity).getPath();
    }

    private static Identifier idOf(Holder<VillagerProfession> profession) {
        return profession.unwrapKey().map(ResourceKey::identifier).orElse(Identifier.withDefaultNamespace("unknown"));
    }

    /// The blocks the registered job site accepts, as the game holds them now.
    private static void workstation(Report report, Holder<VillagerProfession> profession) {
        String blocks = ProfessionLoader.jobSiteOf(profession.value())
                .map(poi -> poi.value().matchingStates().stream()
                        .map(state -> BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString())
                        .distinct().sorted().collect(Collectors.joining(", ")))
                .orElse("");
        if (blocks.isEmpty()) {
            report.warn("workstation", "no block registered for this job site");
        } else {
            report.ok("workstation", blocks);
        }
    }

    private static Optional<Holder<PoiType>> ownJobSite(Villager villager) {
        Holder<VillagerProfession> profession = villager.getVillagerData().profession();
        if (profession.is(VillagerProfession.NONE) || profession.is(VillagerProfession.NITWIT)) {
            return Optional.empty();
        }
        return ProfessionLoader.jobSiteOf(profession.value());
    }

    private static boolean sameType(PoiRecord poi, Holder<PoiType> site) {
        return poi.getPoiType().unwrapKey().equals(site.unwrapKey());
    }
}
