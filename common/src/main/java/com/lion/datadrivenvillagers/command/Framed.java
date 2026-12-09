package com.lion.datadrivenvillagers.command;

import com.mojang.brigadier.Command;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;

/// Prints the typed command as a divider above its own output.
final class Framed {

    private static final String RULE = "────────────";

    private Framed() {
    }

    static Command<CommandSourceStack> framed(Command<CommandSourceStack> command) {
        return context -> {
            String typed = "/" + context.getInput();
            context.getSource().sendSuccess(() -> Component.literal(RULE + " ")
                    .append(Component.literal(typed).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" " + RULE))
                    .withStyle(ChatFormatting.DARK_GRAY), false);
            return command.run(context);
        };
    }
}
