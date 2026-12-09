package com.lion.datadrivenvillagers.command;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/// A `/ddv why` answer under construction: steps, notes under them, a verdict, extras after it.
/// Lines are collected because the verdict is only known after every step; `/ddv doctor` takes the
/// same lines as plain text.
final class Report {

    private final List<Component> lines = new ArrayList<>();
    private String firstBreak;

    void header(Identifier id, String kind) {
        header(id.toString(), kind);
    }

    void header(String title, String kind) {
        lines.add(Component.literal(title).withStyle(ChatFormatting.GOLD)
                .append(Component.literal("  " + kind).withStyle(ChatFormatting.GRAY)));
    }

    void ok(String title, String detail) {
        step(ChatFormatting.GREEN, "[ok] ", title, detail);
    }

    void broken(String title, String detail, String fix) {
        step(ChatFormatting.RED, "[no] ", title, detail);
        lines.add(Component.literal("     -> " + fix).withStyle(ChatFormatting.YELLOW));
        if (firstBreak == null) {
            firstBreak = title;
        }
    }

    /// Does not count as broken, unlike `broken`.
    void warn(String title, String detail) {
        step(ChatFormatting.YELLOW, "[??] ", title, detail);
    }

    /// A step that could not be judged; printed so it does not read as passed.
    void skipped(String title, String detail) {
        step(ChatFormatting.DARK_GRAY, "[--] ", title, detail.isEmpty() ? "not checked" : detail);
    }

    void notes(List<Note> notes) {
        notes(notes, ChatFormatting.GRAY);
    }

    /// @param good colour for good notes; grey for plain listings, green when the note is the answer
    void notes(List<Note> notes, ChatFormatting good) {
        for (Note note : notes) {
            lines.add(Component.literal("       " + note.text())
                    .withStyle(note.good() ? good : ChatFormatting.RED));
        }
    }

    /// Followed by a blank line to separate it from the extras.
    void verdict(boolean good, String text) {
        lines.add(Component.literal(text).withStyle(good ? ChatFormatting.GREEN : ChatFormatting.RED));
        lines.add(Component.empty());
    }

    void extra(String label, Component text) {
        lines.add(Component.literal(label + "  ").withStyle(ChatFormatting.DARK_AQUA).append(text));
    }

    boolean isBroken() {
        return firstBreak != null;
    }

    String firstBreak() {
        return firstBreak;
    }

    int send(CommandSourceStack source) {
        for (Component line : lines) {
            source.sendSuccess(() -> line, false);
        }
        return isBroken() ? 0 : 1;
    }

    /// The same lines without colour; the `[ok]`/`[no]` marks survive.
    List<String> plain() {
        List<String> out = new ArrayList<>();
        for (Component line : lines) {
            out.add(line.getString());
        }
        return out;
    }

    private void step(ChatFormatting colour, String mark, String title, String detail) {
        MutableComponent line = Component.literal(mark).withStyle(colour)
                .append(Component.literal(title).withStyle(ChatFormatting.WHITE));
        if (!detail.isEmpty()) {
            line.append(Component.literal("  " + detail).withStyle(ChatFormatting.GRAY));
        }
        lines.add(line);
    }
}
