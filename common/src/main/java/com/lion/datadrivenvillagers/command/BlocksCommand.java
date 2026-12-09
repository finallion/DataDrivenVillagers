package com.lion.datadrivenvillagers.command;

import com.lion.datadrivenvillagers.mixin.PointOfInterestTypesAccessor;
import com.lion.datadrivenvillagers.profession.ProfessionLoader;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/// `/ddv blocks [text]`: which blocks are already bound to a point of interest. A block state belongs
/// to exactly one POI, so the taken blocks (a few dozen) are listed and everything else is free.
public final class BlocksCommand {

    private static final int MAX_LINES = 30;

    /// Beds alone are sixteen blocks on one point of interest.
    private static final int MAX_BLOCKS_PER_POI = 6;

    private static final SuggestionProvider<CommandSourceStack> BLOCK_IDS = (context, builder) -> SharedSuggestionProvider.suggestResource(BuiltInRegistries.BLOCK.keySet(), builder);

    private BlocksCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("blocks")
                .executes(Framed.framed(BlocksCommand::taken))
                .then(Commands.argument("filter", StringArgumentType.greedyString())
                        .suggests(BLOCK_IDS)
                        .executes(Framed.framed(BlocksCommand::search)));
    }

    private static int taken(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        Map<String, Set<String>> byPoi = takenByPoi();

        int blocks = byPoi.values().stream().mapToInt(Set::size).sum();
        source.sendSuccess(() -> Component.literal(blocks + " block(s) already belong to "
                        + byPoi.size() + " point(s) of interest. Blocks that generate naturally are not listed and need "
                        + "\"allow_natural_block\": true.")
                .withStyle(ChatFormatting.WHITE), false);

        for (Map.Entry<String, Set<String>> entry : byPoi.entrySet()) {
            source.sendSuccess(() -> Component.literal(entry.getKey()).withStyle(ChatFormatting.RED)
                    .append(Component.literal("  " + shorten(entry.getValue())).withStyle(ChatFormatting.GRAY)), false);
        }

        source.sendSuccess(() -> Component.literal("/ddv blocks <text> checks a single block, or every "
                + "block whose id contains that text.").withStyle(ChatFormatting.DARK_GRAY), false);
        return blocks;
    }

    private static Map<String, Set<String>> takenByPoi() {
        Map<String, Set<String>> byPoi = new TreeMap<>();
        for (Map.Entry<BlockState, Holder<PoiType>> entry
                : PointOfInterestTypesAccessor.ddv$poiStatesToType().entrySet()) {
            String poi = entry.getValue().unwrapKey()
                    .map(key -> key.identifier().toString())
                    .orElse("an unnamed point of interest");
            Identifier block = BuiltInRegistries.BLOCK.getKey(entry.getKey().getBlock());
            byPoi.computeIfAbsent(poi, key -> new TreeSet<>()).add(block.toString());
        }
        return byPoi;
    }

    private static String shorten(Set<String> blocks) {
        if (blocks.size() <= MAX_BLOCKS_PER_POI) {
            return String.join(", ", blocks);
        }
        List<String> shown = new ArrayList<>(blocks).subList(0, MAX_BLOCKS_PER_POI);
        return String.join(", ", shown) + " and " + (blocks.size() - MAX_BLOCKS_PER_POI) + " more";
    }

    /// Free or taken for every block whose id contains the text.
    private static int search(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String filter = StringArgumentType.getString(context, "filter").trim().toLowerCase(Locale.ROOT);

        List<Identifier> matches = BuiltInRegistries.BLOCK.keySet().stream()
                .filter(id -> id.toString().contains(filter))
                .sorted(Comparator.comparing(Identifier::toString))
                .toList();

        if (matches.isEmpty()) {
            source.sendFailure(Component.literal("No block id contains \"" + filter + "\"."));
            return 0;
        }

        int free = 0;
        for (Identifier id : matches.subList(0, Math.min(matches.size(), MAX_LINES))) {
            Optional<String> owner = ownerOf(id);
            boolean natural = owner.isEmpty() && ProfessionLoader.isNaturalBlock(id);
            if (owner.isEmpty() && !natural) {
                free++;
            }
            ChatFormatting colour = owner.isPresent() ? ChatFormatting.RED : natural ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
            String suffix = owner.map(who -> "  taken by " + who)
                    .orElse(natural ? "  generates naturally, needs \"allow_natural_block\": true" : "  free");
            source.sendSuccess(() -> Component.literal(id.toString()).withStyle(colour)
                    .append(Component.literal(suffix).withStyle(ChatFormatting.GRAY)), false);
        }

        if (matches.size() > MAX_LINES) {
            source.sendSuccess(() -> Component.literal("and " + (matches.size() - MAX_LINES)
                    + " more, narrow the text down").withStyle(ChatFormatting.DARK_GRAY), false);
        }
        if (matches.size() == 1 && free == 1) {
            source.sendSuccess(() -> Component.literal("\"workstation\": \"" + matches.get(0) + "\"")
                    .withStyle(ChatFormatting.YELLOW), false);
        }
        return free;
    }

    private static Optional<String> ownerOf(Identifier id) {
        Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(id);
        if (block.isEmpty()) {
            return Optional.of("no such block");
        }
        return ProfessionLoader.existingOwner(PointOfInterestTypesAccessor.ddv$getStatesOfBlock(block.get()));
    }
}
