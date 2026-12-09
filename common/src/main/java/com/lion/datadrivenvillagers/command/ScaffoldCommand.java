package com.lion.datadrivenvillagers.command;

import com.lion.datadrivenvillagers.ConfigFiles;
import com.lion.datadrivenvillagers.DataDrivenVillagers;
import com.lion.datadrivenvillagers.DefinitionParseException;
import com.lion.datadrivenvillagers.profession.ProfessionDefinition;
import com.lion.datadrivenvillagers.profession.ProfessionRegistry;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/// `/ddv scaffold <name>`: writes trades, gift, language file and a village stall into
/// `professions/scaffold/<name>/`, with a readme naming each file's place in a pack. Existing files
/// are never overwritten; kept and written files are both reported.
public final class ScaffoldCommand {

    private static final String README = "README.txt";
    private static final String STRUCTURES = "config/" + DataDrivenVillagers.MOD_ID + "/structures/";

    private static final SuggestionProvider<CommandSourceStack> LOADED =
            (context, builder) -> SharedSuggestionProvider.suggest(
                    ProfessionRegistry.ordered().stream().map(ProfessionDefinition::name).toList(), builder);

    private ScaffoldCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("scaffold")
                .requires(WriteAccess::allowed)
                .then(Commands.argument("profession", StringArgumentType.word())
                        .suggests(LOADED)
                        .executes(Framed.framed(ScaffoldCommand::scaffold)));
    }

    private static int scaffold(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String name = StringArgumentType.getString(context, "profession");

        Optional<ProfessionDefinition> found = find(name);
        if (found.isEmpty()) {
            source.sendFailure(Component.literal("No profession called \"" + name + "\" is loaded. /ddv list "
                    + "shows what is, /ddv errors which files were rejected."));
            return 0;
        }
        ProfessionDefinition definition = found.get();

        Optional<Path> resolved = Scaffold.folderFor(definition);
        if (resolved.isEmpty()) {
            source.sendFailure(Component.literal("\"" + definition.name() + "\" is not a name /ddv scaffold "
                    + "can use for a folder."));
            return 0;
        }
        Path folder = resolved.get();
        List<Scaffold.Piece> pieces;
        try {
            pieces = Scaffold.pieces(definition);
        } catch (DefinitionParseException e) {
            source.sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            DataDrivenVillagers.LOGGER.error("Could not create {}", folder, e);
            source.sendFailure(Component.literal("Could not create " + ConfigFiles.relative(folder)
                    + " - see the server log."));
            return 0;
        }

        int written = 0;
        for (Scaffold.Piece piece : pieces) {
            Path target = folder.resolve(piece.file());
            if (Files.exists(target)) {
                source.sendSuccess(() -> Component.literal("kept  ").withStyle(ChatFormatting.DARK_GRAY)
                        .append(Component.literal(piece.file()).withStyle(ChatFormatting.WHITE))
                        .append(Component.literal("  yours, left alone").withStyle(ChatFormatting.GRAY)), false);
                continue;
            }
            if (!write(source, target, piece.content())) {
                return written;
            }
            written++;
            source.sendSuccess(() -> Component.literal("wrote ").withStyle(ChatFormatting.GREEN)
                    .append(Component.literal(piece.file()).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal("  -> " + piece.destination()).withStyle(ChatFormatting.GRAY)), false);
        }

        written += building(source, definition, folder);

        // The readme is rewritten every run.
        if (!write(source, folder.resolve(README), readme(definition))) {
            return written;
        }

        source.sendSuccess(() -> Component.literal(ConfigFiles.relative(folder)).withStyle(ChatFormatting.YELLOW)
                .append(Component.literal("  edit these, then /ddv export " + definition.name()
                        + " puts them into one zip.").withStyle(ChatFormatting.GRAY)), false);
        return written;
    }

    /// The stall as nbt plus the json that places it; binary, so not a {@link Scaffold.Piece}.
    private static int building(CommandSourceStack source, ProfessionDefinition definition, Path folder) {
        Optional<CompoundTag> plot = Scaffold.plot(definition);
        if (plot.isEmpty()) {
            source.sendSuccess(() -> Component.literal("none  ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.literal(Scaffold.structureFile(definition)).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal("  " + definition.target() + " has no job site, so there is no "
                            + "block to build a stall around").withStyle(ChatFormatting.GRAY)), false);
            return 0;
        }

        int written = 0;
        Path nbt = folder.resolve(Scaffold.structureFile(definition));
        if (Files.exists(nbt)) {
            kept(source, nbt);
        } else {
            try {
                ConfigFiles.writeAtomically(nbt, stream -> NbtIo.writeCompressed(plot.get(), stream));
            } catch (IOException e) {
                DataDrivenVillagers.LOGGER.error("Could not write {}", nbt, e);
                source.sendFailure(Component.literal("Could not write " + ConfigFiles.relative(nbt)
                        + " - see the server log."));
                return written;
            }
            written++;
            wrote(source, nbt, STRUCTURES + Scaffold.structureFile(definition));
        }

        Path json = folder.resolve(definition.name() + Scaffold.STRUCTURE_SUFFIX + ".json");
        if (Files.exists(json)) {
            kept(source, json);
        } else if (write(source, json, Scaffold.structureJson(definition))) {
            written++;
            wrote(source, json, STRUCTURES + json.getFileName());
        }
        return written;
    }

    private static void kept(CommandSourceStack source, Path file) {
        source.sendSuccess(() -> Component.literal("kept  ").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.literal(file.getFileName().toString()).withStyle(ChatFormatting.WHITE))
                .append(Component.literal("  yours, left alone").withStyle(ChatFormatting.GRAY)), false);
    }

    private static void wrote(CommandSourceStack source, Path file, String destination) {
        source.sendSuccess(() -> Component.literal("wrote ").withStyle(ChatFormatting.GREEN)
                .append(Component.literal(file.getFileName().toString()).withStyle(ChatFormatting.WHITE))
                .append(Component.literal("  -> " + destination).withStyle(ChatFormatting.GRAY)), false);
    }

    /// By file name first, then target id: an override registers under the vanilla id, not its file name.
    static Optional<ProfessionDefinition> find(String name) {
        List<ProfessionDefinition> loaded = ProfessionRegistry.ordered();
        return loaded.stream().filter(definition -> definition.name().equalsIgnoreCase(name)).findFirst()
                .or(() -> loaded.stream()
                        .filter(definition -> definition.target().toString().equalsIgnoreCase(name)
                                || definition.target().getPath().equalsIgnoreCase(name))
                        .findFirst());
    }

    private static boolean write(CommandSourceStack source, Path target, String content) {
        try {
            ConfigFiles.writeAtomically(target, content);
            return true;
        } catch (IOException e) {
            DataDrivenVillagers.LOGGER.error("Could not write {}", target, e);
            source.sendFailure(Component.literal("Could not write " + ConfigFiles.relative(target)
                    + " - see the server log."));
            return false;
        }
    }

    private static String readme(ProfessionDefinition definition) {
        StringBuilder out = new StringBuilder();
        out.append("Scaffold for ").append(definition.target()).append("\n");
        out.append("Written by /ddv scaffold ").append(definition.name())
                .append(", and rewritten on every run. Edit the json files, not this one.\n\n");
        out.append("The mod reads none of these three. They are the parts that belong to a datapack, a\n");
        out.append("resource pack and to VillagersTradingPlus, and each of them is a format you would\n");
        out.append("otherwise have to look up somewhere else first.\n\n");

        for (Scaffold.Piece piece : Scaffold.pieces(definition)) {
            out.append(piece.file()).append("\n    -> ").append(piece.destination()).append("\n");
        }

        out.append("\nThe two folder names above say which pack each file belongs to. /ddv export ")
                .append(definition.name()).append("\nbuilds both packs and this profession into a single "
                        + "zip, using whatever is in this folder.\n");

        Scaffold.plotBlock(definition).ifPresent(block -> {
            String nbt = Scaffold.structureFile(definition);
            String json = definition.name() + Scaffold.STRUCTURE_SUFFIX + ".json";
            out.append("\n").append(nbt).append(" and ").append(json).append("\n    -> ")
                    .append(STRUCTURES).append("\n\n");
            out.append("A village building: the stall the mod would draw around ").append(block)
                    .append(",\nsaved the way a structure block saves. Copy both into the structures folder "
                            + "and it turns\nup in villages as it is. To build something better, copy the nbt "
                            + "into\n<world>/generated/minecraft/structures/, load it in a structure block "
                            + "under the name\nminecraft:").append(definition.name())
                    .append(", build over it, keep the two jigsaw blocks where they are, save it, and\n"
                            + "copy the result back over the nbt. The jigsaw blocks are the part that "
                            + "fails silently\nwhen done from scratch; here they are already right.\n");
        });

        if (definition.gift().isEmpty()) {
            out.append("\nThis profession has no \"gift\" field yet, so the gift table above would never be\n");
            out.append("found. Add this line to ").append(definition.name()).append(".json:\n\n");
            out.append("    \"gift\": \"").append(Scaffold.giftId(definition)).append("\"\n");
        }
        return out.toString();
    }
}
