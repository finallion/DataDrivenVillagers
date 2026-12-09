package com.lion.datadrivenvillagers.command;

import com.lion.datadrivenvillagers.ConfigFiles;
import com.lion.datadrivenvillagers.LoadError;
import com.lion.datadrivenvillagers.profession.ProfessionDefinition;
import com.lion.datadrivenvillagers.profession.ProfessionLoader;
import com.lion.datadrivenvillagers.profession.ProfessionRegistry;
import com.lion.datadrivenvillagers.structure.StructureDefinition;
import com.lion.datadrivenvillagers.structure.StructureRegistry;
import com.lion.datadrivenvillagers.type.TypeDefinition;
import com.lion.datadrivenvillagers.type.TypeRegistry;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/// Answers the two questions a pack author actually has: what loaded, and why did my file not.
public final class DataDrivenVillagersCommand {

    private DataDrivenVillagersCommand() { }

    private static final List<String[]> HELP = List.of(
            new String[] {"/ddv list", "what is loaded: professions, villager types, buildings"},
            new String[] {"/ddv errors", "which files were rejected, and why"},
            new String[] {"/ddv why <name>", "the chain behind one profession, type or building, and where it breaks"},
            new String[] {"/ddv why villager", "the same for the villager next to you: job, station, bed, plan, what it does"},
            new String[] {"/ddv blocks [text]", "which blocks are still free to be a workstation"},
            new String[] {"/ddv reload", "reads the folder again, and says what needs a restart instead"},
            new String[] {"/ddv edit [name]", "a screen for one profession file, saved back into the folder"},
            new String[] {"/ddv scaffold <name>", "writes the trades, gift, language and house files to edit"},
            new String[] {"/ddv export <name>", "zips a profession with everything it needs, to hand to other players"},
            new String[] {"/ddv doctor", "every report into doctor.txt, to paste into an issue"},
            new String[] {"/ddv help", "this list"});

    private static final Permission READ_PERMISSION = new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS);

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("ddv")
                .requires(source -> source.permissions().hasPermission(READ_PERMISSION))
                .executes(Framed.framed(DataDrivenVillagersCommand::help))
                .then(Commands.literal("help").executes(Framed.framed(DataDrivenVillagersCommand::help)))
                .then(Commands.literal("list").executes(Framed.framed(DataDrivenVillagersCommand::list)))
                .then(Commands.literal("errors").executes(Framed.framed(DataDrivenVillagersCommand::errors)))
                .then(WhyCommand.node())
                .then(BlocksCommand.node())
                .then(ReloadCommand.node())
                .then(ScaffoldCommand.node())
                .then(ExportCommand.node())
                .then(DoctorCommand.node())
                .then(EditCommand.node()));
    }

    private static int help(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        for (String[] line : HELP) {
            source.sendSuccess(() -> Component.literal(line[0]).withStyle(ChatFormatting.WHITE)
                    .append(Component.literal("  " + line[1]).withStyle(ChatFormatting.GRAY)), false);
        }
        return HELP.size();
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        if (ProfessionRegistry.isEmpty() && TypeRegistry.isEmpty() && StructureRegistry.isEmpty()) {
            source.sendSuccess(() -> Component.literal("Nothing loaded. Files go into ")
                    .append(Component.literal(ConfigFiles.relative(ProfessionLoader.directory().getParent()))
                            .withStyle(ChatFormatting.YELLOW)), false);
            return 0;
        }

        for (ProfessionDefinition definition : ProfessionRegistry.ordered()) {
            source.sendSuccess(() -> Component.literal(definition.id().toString()).withStyle(ChatFormatting.GREEN)
                    .append(Component.literal("  station: " + definition.workstations()).withStyle(ChatFormatting.GRAY))
                    .append(Component.literal("  texture: " + textureSource(definition)).withStyle(ChatFormatting.GRAY))
                    .append(scheduleNote(definition))
                    .append(tradeStatus(source.registryAccess(), definition)), false);
        }

        for (TypeDefinition definition : TypeRegistry.ordered()) {
            source.sendSuccess(() -> Component.literal(definition.id().toString()).withStyle(ChatFormatting.AQUA)
                    .append(Component.literal("  villager type  biomes: " + definition.biomes().size() + " named, " + definition.biomeTags().size() + " tag(s)")
                            .withStyle(ChatFormatting.GRAY)), false);
        }
        for (StructureDefinition definition : StructureRegistry.ordered()) {
            source.sendSuccess(() -> Component.literal(definition.id().toString()).withStyle(ChatFormatting.GOLD)
                    .append(Component.literal("  " + (definition.generated()
                                    ? "plot around " + definition.workstation().get()
                                    : "structure  " + definition.file().get())
                                    + "  weight " + definition.weight()
                                    + "  " + definition.targetPools().size() + " pool(s)")
                            .withStyle(ChatFormatting.GRAY)), false);
        }

        return ProfessionRegistry.ordered().size() + TypeRegistry.ordered().size()
                + StructureRegistry.ordered().size();
    }

    /// Only shown when a file asked for one; every villager already has a "vanilla plan" by default.
    private static Component scheduleNote(ProfessionDefinition definition) {
        return definition.schedule()
                .map(plan -> Component.literal("  schedule: " + plan.name()).withStyle(ChatFormatting.GRAY))
                .orElse(Component.empty());
    }

    private static String textureSource(ProfessionDefinition definition) {
        if (definition.texture().isPresent()) {
            return definition.texture().get().toString();
        }
        return definition.textureFile().orElse("vanilla lookup");
    }

    static Component tradeStatus(RegistryAccess registries, ProfessionDefinition definition) {
        ResourceKey<VillagerProfession> key = ResourceKey.create(Registries.VILLAGER_PROFESSION, definition.id());
        int total = TradeCounts.total(registries, key);
        if (total == 0) {
            return Component.literal("  no trades").withStyle(ChatFormatting.RED);
        }
        return Component.literal("  " + total + " trade(s) over " + TradeCounts.tiers(registries, key) + " tier(s)")
                .withStyle(ChatFormatting.AQUA);
    }

    /// All three folders: the reader of this command has one config folder, not three.
    private static int errors(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();

        int shown = 0;
        for (LoadError error : ProfessionRegistry.errors()) {
            shown += report(source, "professions", error.file(), error.reason());
        }
        for (LoadError error : TypeRegistry.errors()) {
            shown += report(source, "types", error.file(), error.reason());
        }
        for (LoadError error : StructureRegistry.errors()) {
            shown += report(source, "structures", error.file(), error.reason());
        }

        if (shown == 0) {
            source.sendSuccess(() -> Component.literal("No files were rejected.").withStyle(ChatFormatting.GREEN), false);
        }
        return shown;
    }

    private static int report(CommandSourceStack source, String folder, String file, String reason) {
        source.sendSuccess(() -> Component.literal(folder + "/").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.literal(file).withStyle(ChatFormatting.RED))
                .append(Component.literal("  " + reason).withStyle(ChatFormatting.GRAY)), false);
        return 1;
    }
}
