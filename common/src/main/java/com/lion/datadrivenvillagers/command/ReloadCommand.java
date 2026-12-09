package com.lion.datadrivenvillagers.command;

import com.lion.datadrivenvillagers.ReloadOutcome;
import com.lion.datadrivenvillagers.network.LookSync;
import com.lion.datadrivenvillagers.profession.ProfessionLoader;
import com.lion.datadrivenvillagers.structure.StructureLoader;
import com.lion.datadrivenvillagers.type.TypeLoader;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;

/// `/ddv reload`: reads the config folder again without a restart. Professions and villager types
/// live in registries that freeze before any world exists, so added, removed or renumbered ones are
/// reported as needing a restart rather than silently skipped.
public final class ReloadCommand {

    private ReloadCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("reload")
                .requires(WriteAccess::allowed)
                .executes(Framed.framed(ReloadCommand::reload));
    }

    private static int reload(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();

        List<ReloadOutcome> outcomes = new ArrayList<>(ProfessionLoader.reload(source.getServer()));
        outcomes.addAll(TypeLoader.reload(source.getServer().registryAccess()
                .lookupOrThrow(Registries.BIOME)));
        // Structures reload whole: nbt is read on demand, pools are rebuilt per world.
        outcomes.addAll(StructureLoader.load(source.getServer()));

        if (outcomes.isEmpty()) {
            source.sendSuccess(() -> Component.literal("Nothing to read, the config folder is empty.")
                    .withStyle(ChatFormatting.GRAY), false);
            return 0;
        }

        // After all loaders: in single player this is how the integrated server's new png reaches the renderer.
        int players = LookSync.broadcast(source.getServer());
        outcomes.add(ReloadOutcome.updated("(looks)", "textures and hats sent to " + players + " player(s)"));

        for (ReloadOutcome outcome : outcomes) {
            source.sendSuccess(() -> line(outcome), false);
        }

        int applied = count(outcomes, ReloadOutcome.Kind.UPDATED);
        int restart = count(outcomes, ReloadOutcome.Kind.RESTART);
        int rejected = count(outcomes, ReloadOutcome.Kind.REJECTED);

        source.sendSuccess(() -> Component.literal(applied + " applied, "
                        + count(outcomes, ReloadOutcome.Kind.UNCHANGED) + " unchanged, "
                        + restart + " waiting for a restart, " + rejected + " rejected")
                .withStyle(restart + rejected == 0 ? ChatFormatting.GREEN : ChatFormatting.WHITE), false);

        if (restart > 0) {
            source.sendSuccess(() -> Component.literal("Professions, job sites and villager types are "
                            + "registered before any world exists. Nothing short of restarting the game "
                            + "can add, remove or renumber one.")
                    .withStyle(ChatFormatting.YELLOW), false);
        }
        return applied;
    }

    private static Component line(ReloadOutcome outcome) {
        String mark = switch (outcome.kind()) {
            case UPDATED -> "[ok] ";
            case UNCHANGED -> "[--] ";
            case RESTART -> "[!!] ";
            case REJECTED -> "[no] ";
        };
        ChatFormatting colour = switch (outcome.kind()) {
            case UPDATED -> ChatFormatting.GREEN;
            case UNCHANGED -> ChatFormatting.DARK_GRAY;
            case RESTART -> ChatFormatting.YELLOW;
            case REJECTED -> ChatFormatting.RED;
        };

        String detail = outcome.detail().isEmpty()
                ? (outcome.kind() == ReloadOutcome.Kind.UNCHANGED ? "unchanged" : "")
                : outcome.detail();
        return Component.literal(mark).withStyle(colour)
                .append(Component.literal(outcome.file()).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(detail.isEmpty() ? "" : "  " + detail).withStyle(ChatFormatting.GRAY));
    }

    private static int count(List<ReloadOutcome> outcomes, ReloadOutcome.Kind kind) {
        return (int) outcomes.stream().filter(outcome -> outcome.kind() == kind).count();
    }
}
