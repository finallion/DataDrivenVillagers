package com.lion.datadrivenvillagers.command;

import com.lion.datadrivenvillagers.ConfigFiles;
import com.lion.datadrivenvillagers.DataDrivenVillagers;
import com.lion.datadrivenvillagers.DefinitionParseException;
import com.lion.datadrivenvillagers.JsonDepth;
import com.lion.datadrivenvillagers.ReloadOutcome;
import com.lion.datadrivenvillagers.network.EditorOpenPayload;
import com.lion.datadrivenvillagers.network.EditorResultPayload;
import com.lion.datadrivenvillagers.network.EditorResultPayload.Note;
import com.lion.datadrivenvillagers.network.EditorSavePayload;
import com.lion.datadrivenvillagers.network.EditorTradesPayload;
import com.lion.datadrivenvillagers.network.LookSync;
import com.lion.datadrivenvillagers.platform.Network;
import com.lion.datadrivenvillagers.platform.PlatformInfo;
import com.lion.datadrivenvillagers.profession.ProfessionDefinition;
import com.lion.datadrivenvillagers.profession.ProfessionLoader;
import com.lion.datadrivenvillagers.profession.ProfessionParser;
import com.lion.datadrivenvillagers.profession.ProfessionRegistry;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.storage.LevelResource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/// Opens the editor, and takes back what it sends.
///
/// The command half only opens what an author could edit by hand; the editor knows the field names
/// and allowed values, saving a reload to find out. Both halves live here so what open sends and
/// what save expects cannot drift apart.
public final class EditCommand {

    private static final String EXTENSION = ".json";

    /// A profession id is the lower-cased file name; a case sensitive disk could then save two files under one id.
    private static final Pattern FILE_NAME = Pattern.compile("[a-z0-9_-]{1,64}");

    private static final Map<UUID, Long> LAST_SAVE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_TRADES = new ConcurrentHashMap<>();
    private static final long SAVE_COOLDOWN_MILLIS = 2000L;

    private static final String TEMPLATE = """
            {
              "_comment": "Made with /ddv edit. Only the workstation is required - pick one from the list under the box, it holds the blocks no other job site has claimed."
            }
            """;

    /// The files in the folder, not the professions that loaded.
    private static final SuggestionProvider<CommandSourceStack> FILES =
            (context, builder) -> SharedSuggestionProvider.suggest(names(), builder);

    private EditCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("edit")
                .requires(WriteAccess::allowed)
                .executes(context -> open(context, ""))
                .then(Commands.argument("profession", StringArgumentType.word())
                        .suggests(FILES)
                        .executes(context -> open(context, StringArgumentType.getString(context, "profession"))));
    }

    private static List<String> names() {
        try (Stream<Path> stream = Files.list(ProfessionLoader.directory())) {
            return stream.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(EXTENSION))
                    .map(name -> name.substring(0, name.length() - EXTENSION.length()))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            DataDrivenVillagers.LOGGER.debug("Could not list {}", ProfessionLoader.directory(), e);
            return List.of();
        }
    }

    /// An unknown name is not an error here: editing a profession with no file yet is how a new one starts.
    private static int open(CommandContext<CommandSourceStack> context, String typed) {
        try {
            return openFile(context, typed);
        } catch (RuntimeException | Error e) {
            // Vanilla shows only the message in chat and logs the trace only in debug mode.
            DataDrivenVillagers.LOGGER.error("/ddv edit {} failed", typed, e);
            throw e;
        }
    }

    private static int openFile(CommandContext<CommandSourceStack> context, String typed) {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("The editor is a screen, so it needs a player to open it on. "
                    + "From a console, edit the file in " + ConfigFiles.relative(ProfessionLoader.directory())
                    + " instead."));
            return 0;
        }

        String name = typed.toLowerCase(Locale.ROOT);
        if (!name.isEmpty() && (!FILE_NAME.matcher(name).matches() || ConfigFiles.isWindowsDeviceName(name))) {
            source.sendFailure(Component.literal("That cannot be a file name. Lower case letters, digits, "
                    + "underscore and dash only."));
            return 0;
        }

        String json = TEMPLATE;
        Optional<Path> existing = name.isEmpty() ? Optional.empty() : find(name);
        if (existing.isPresent()) {
            try {
                json = Files.readString(existing.get(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                DataDrivenVillagers.LOGGER.error("Could not read {}", existing.get(), e);
                source.sendFailure(Component.literal("Could not read " + existing.get().getFileName()
                        + " - see the server log."));
                return 0;
            }
        }

        if (json.length() > EditorOpenPayload.MAX_JSON) {
            source.sendFailure(Component.literal(name + EXTENSION + " is too long for the editor ("
                    + json.length() + " characters, " + EditorOpenPayload.MAX_JSON
                    + " max). Edit it in a text editor instead."));
            return 0;
        }

        Network.send(player, new EditorOpenPayload(name, json, state(name, existing.isPresent())));
        return 1;
    }

    /// On disk, valid, but not yet a profession: registration happens only at startup.
    private static Note state(String name, boolean onDisk) {
        if (!onDisk) {
            return EditorResultPayload.warn("New file. It exists nowhere until you save, and the "
                    + "profession itself only after the next restart.");
        }
        Identifier id = DataDrivenVillagers.id(name);
        if (ProfessionRegistry.get(id).isPresent()) {
            return EditorResultPayload.ok("This profession is loaded. Changes to the fields marked "
                    + "with * still need a restart.");
        }
        return ProfessionRegistry.errors().stream()
                .filter(error -> error.file().equalsIgnoreCase(name + EXTENSION))
                .findFirst()
                .map(error -> EditorResultPayload.bad("Rejected: " + error.reason()))
                .orElseGet(() -> EditorResultPayload.warn("Saved on disk, but NOT in the game: a new "
                        + "profession is only created while the game starts. Restart to bring it in."));
    }

    private static Optional<Path> find(String name) {
        Path exact = ProfessionLoader.directory().resolve(name + EXTENSION);
        return Files.isRegularFile(exact) ? Optional.of(exact) : Optional.empty();
    }

    /// Parses before writing, so a file the loader would reject never replaces a working profession on disk.
    public static void save(ServerPlayer player, EditorSavePayload payload) {
        if (!WriteAccess.allowed(player)) {
            reply(player, false, List.of(EditorResultPayload.bad(
                    "You are not allowed to edit professions on this server.")));
            return;
        }
        if (throttled(LAST_SAVE, player)) {
            reply(player, false, List.of(EditorResultPayload.bad(
                    "Saving too fast, wait a moment and try again.")));
            return;
        }

        String name = payload.fileName().toLowerCase(Locale.ROOT);
        if (!FILE_NAME.matcher(name).matches() || ConfigFiles.isWindowsDeviceName(name)) {
            reply(player, false, List.of(EditorResultPayload.bad("That cannot be a file name. Lower case "
                    + "letters, digits, underscore and dash only.")));
            return;
        }

        Path folder = ProfessionLoader.directory().toAbsolutePath().normalize();
        // An existing file keeps its on-disk spelling; saving never leaves a second copy on a case sensitive disk.
        Path file = find(name).map(found -> found.toAbsolutePath().normalize())
                .orElseGet(() -> folder.resolve(name + EXTENSION).normalize());
        if (!file.getParent().equals(folder)) {
            reply(player, false, List.of(EditorResultPayload.bad(
                    "That name does not stay inside the professions folder.")));
            return;
        }

        JsonObject root;
        try {
            root = JsonParser.parseString(payload.json()).getAsJsonObject();
        } catch (JsonSyntaxException | IllegalStateException e) {
            reply(player, false, List.of(EditorResultPayload.bad("Not readable as json: "
                    + DefinitionParseException.readableReason(e))));
            return;
        }
        if (JsonDepth.exceeds(root, JsonDepth.MAX_DEPTH)) {
            reply(player, false, List.of(EditorResultPayload.bad(
                    "That json nests too deep, flatten it before saving.")));
            return;
        }

        ProfessionDefinition definition;
        try {
            definition = ProfessionParser.parse(name, root);
        } catch (DefinitionParseException e) {
            reply(player, false, List.of(EditorResultPayload.bad(DefinitionParseException.readableReason(e)),
                    EditorResultPayload.bad("Nothing was written, the file on disk is unchanged.")));
            return;
        }

        // The parser skips blocks. Reject here, before the write.
        Optional<String> blocks = ProfessionLoader.workstationRejection(definition);
        if (blocks.isPresent()) {
            reply(player, false, List.of(EditorResultPayload.bad(blocks.get()),
                    EditorResultPayload.bad("Nothing was written, the file on disk is unchanged.")));
            return;
        }

        boolean existed = Files.isRegularFile(file);
        try {
            Files.createDirectories(folder);
            // Through a temporary file, so a crash mid-write cannot leave a json that fails at the next start.
            ConfigFiles.writeAtomically(file, payload.json());
        } catch (IOException e) {
            DataDrivenVillagers.LOGGER.error("Could not write {}", file, e);
            reply(player, false, List.of(EditorResultPayload.bad(
                    "Could not write " + file.getFileName() + " - see the server log.")));
            return;
        }
        accepted(LAST_SAVE, player);

        List<Note> notes = reload(player.level().getServer(), name, file.getFileName().toString(), existed);
        tradeCount(player.level().registryAccess(), definition, notes);
        // Success is judged by the reload, not by the write: a save the reload rejects did not go well.
        reply(player, notes.stream().noneMatch(note -> note.level() == EditorResultPayload.Level.BAD), notes);
    }

    /// The same truth `/ddv list` prints, put where the author already is.
    private static void tradeCount(RegistryAccess registries, ProfessionDefinition definition, List<Note> notes) {
        int total = knownTrades(registries, definition);
        notes.add(total == 0
                ? EditorResultPayload.warn("No trades - the Trades button (Work page) starts a file.")
                : EditorResultPayload.ok("The game holds " + total + " trade(s) for "
                        + definition.target() + "."));
    }

    private static int knownTrades(RegistryAccess registries, ProfessionDefinition definition) {
        ResourceKey<VillagerProfession> key =
                ResourceKey.create(Registries.VILLAGER_PROFESSION, definition.target());
        return TradeCounts.total(registries, key);
    }

    /// The world datapack the trades button writes into; one pack shared by every profession, not one per use.
    private static final String TRADES_PACK = "ddv_trades";

    private static final String VTP_MOD_ID = "villagertradingplus";

    /// Writes the VillagerTradingPlus starting file for this profession into the world's own datapacks.
    public static void trades(ServerPlayer player, EditorTradesPayload payload) {
        if (!WriteAccess.allowed(player)) {
            reply(player, false, List.of(EditorResultPayload.bad(
                    "You are not allowed to edit professions on this server.")));
            return;
        }
        if (throttled(LAST_TRADES, player)) {
            reply(player, false, List.of(EditorResultPayload.bad(
                    "Saving too fast, wait a moment and try again.")));
            return;
        }

        String name = payload.fileName().toLowerCase(Locale.ROOT);
        if (!FILE_NAME.matcher(name).matches() || ConfigFiles.isWindowsDeviceName(name)) {
            reply(player, false, List.of(EditorResultPayload.bad("That cannot be a file name. Lower case "
                    + "letters, digits, underscore and dash only.")));
            return;
        }

        Optional<Path> file = find(name);
        if (file.isEmpty()) {
            reply(player, false, List.of(EditorResultPayload.bad("There is no " + name + EXTENSION
                    + " yet. Save the profession first - the trades are filled in from what it says.")));
            return;
        }

        // Built from the file on disk, not the packet, so the trades name the same profession the parser would.
        ProfessionDefinition definition;
        try {
            definition = ProfessionParser.parse(name, JsonParser.parseString(
                    Files.readString(file.get(), StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (IOException e) {
            DataDrivenVillagers.LOGGER.error("Could not read {}", file.get(), e);
            reply(player, false, List.of(
                    EditorResultPayload.bad("Cannot read " + file.get().getFileName() + " - see the server log."),
                    EditorResultPayload.bad("Fix the profession and save it, then try again.")));
            return;
        } catch (RuntimeException e) {
            reply(player, false, List.of(
                    EditorResultPayload.bad("Cannot build trades from " + file.get().getFileName() + ": "
                            + DefinitionParseException.readableReason(e)),
                    EditorResultPayload.bad("Fix the profession and save it, then try again.")));
            return;
        }

        MinecraftServer server = player.level().getServer();
        Path datapacks = server.getWorldPath(LevelResource.DATAPACK_DIR).toAbsolutePath().normalize();
        Scaffold.Piece piece = Scaffold.tradesPiece(definition);
        // Same real-path check as a definition's own files, so a symlinked ddv_trades cannot leave datapacks/.
        Optional<Path> safePack = ConfigFiles.resolveInside(datapacks, TRADES_PACK);
        if (safePack.isEmpty()) {
            reply(player, false, List.of(EditorResultPayload.bad(
                    "That name does not stay inside the world's datapacks folder.")));
            return;
        }
        Path pack = safePack.get();
        // The piece knows its place inside a datapack; the pack folder stands in for "datapack/".
        Path target = pack.resolve(piece.destination().substring("datapack/".length())).normalize();
        if (!target.startsWith(datapacks)) {
            reply(player, false, List.of(EditorResultPayload.bad(
                    "That name does not stay inside the world's datapacks folder.")));
            return;
        }

        if (Files.isRegularFile(target)) {
            List<Note> notes = new ArrayList<>();
            notes.add(EditorResultPayload.warn("A trades file for " + name + " is already in datapacks/"
                    + TRADES_PACK + " - nothing overwritten."));
            tradesNotes(player.level().registryAccess(), definition, notes);
            reply(player, true, notes);
            return;
        }

        try {
            Files.createDirectories(target.getParent());
            // toRealPath needs every segment to exist, so it catches a symlink only after createDirectories.
            if (!target.getParent().toRealPath().startsWith(datapacks.toRealPath())) {
                reply(player, false, List.of(EditorResultPayload.bad(
                        "That name does not stay inside the world's datapacks folder.")));
                return;
            }
            Path meta = pack.resolve("pack.mcmeta");
            if (!Files.isRegularFile(meta)) {
                ConfigFiles.writeAtomically(meta, Scaffold.tradesPackMeta());
            }
            ConfigFiles.writeAtomically(target, piece.content());
        } catch (IOException e) {
            DataDrivenVillagers.LOGGER.error("Could not write {}", target, e);
            reply(player, false, List.of(EditorResultPayload.bad(
                    "Could not write into the world's datapacks folder - see the server log.")));
            return;
        }
        accepted(LAST_TRADES, player);

        List<Note> notes = new ArrayList<>();
        notes.add(EditorResultPayload.ok("Wrote " + name + ".json into this world's datapacks/"
                + TRADES_PACK + "."));
        notes.add(EditorResultPayload.warn("Now type /reload in the chat."));
        tradesNotes(player.level().registryAccess(), definition, notes);
        reply(player, true, notes);
    }

    private static void tradesNotes(RegistryAccess registries, ProfessionDefinition definition, List<Note> notes) {
        if (!PlatformInfo.isLoaded(VTP_MOD_ID)) {
            notes.add(EditorResultPayload.warn("VillagersTradingPlus is not installed - nothing reads this file yet."));
        }

        int total = knownTrades(registries, definition);

        if (total > 0) {
            notes.add(EditorResultPayload.warn("The game already knows " + total + " trade(s) for "
                    + definition.target() + (definition.target().getNamespace().equals("minecraft")
                    ? "; this file replaces them when read."
                    : "; this file adds to them.")));
        }
    }

    private static List<Note> reload(MinecraftServer server, String name, String fileName, boolean existed) {
        List<Note> notes = new ArrayList<>();
        notes.add(EditorResultPayload.ok((existed ? "Saved " : "Created ") + fileName));

        if (server == null) {
            return notes;
        }

        boolean spoken = false;
        boolean saidRestart = false;
        for (ReloadOutcome outcome : ProfessionLoader.reload(server)) {
            if (!outcome.file().equalsIgnoreCase(name + EXTENSION)) {
                // Every file reloads, but this screen reports on one; a wall of "unchanged" lines would bury it.
                continue;
            }
            spoken = true;
            saidRestart |= outcome.kind() == ReloadOutcome.Kind.RESTART;
            notes.add(switch (outcome.kind()) {
                case UPDATED -> EditorResultPayload.ok("Applied to the running game: " + outcome.detail());
                case UNCHANGED -> EditorResultPayload.ok("Nothing in it had changed.");
                case RESTART -> EditorResultPayload.warn("NOT in the game yet: " + outcome.detail());
                case REJECTED -> EditorResultPayload.bad("Rejected when read back: " + outcome.detail());
            });
        }

        // A file the reload said nothing about changed nothing the running game can see.
        if (!spoken) {
            notes.add(EditorResultPayload.warn("The reload had nothing to say about this file."));
        }

        // Asked of the registry only when the outcome has not said it, to avoid a second restart line on screen.
        if (!saidRestart && ProfessionRegistry.get(DataDrivenVillagers.id(name)).isEmpty()) {
            notes.add(EditorResultPayload.warn("Restart the game to create this profession."));
        }

        // Broadcast has no note here; the screen has no room left for it.
        LookSync.broadcast(server);
        return notes;
    }

    /// True when this player's last accepted request of this kind was too recent; also drops stale entries.
    private static boolean throttled(Map<UUID, Long> lastAccepted, ServerPlayer player) {
        long now = System.currentTimeMillis();
        lastAccepted.entrySet().removeIf(entry -> now - entry.getValue() >= SAVE_COOLDOWN_MILLIS);
        Long last = lastAccepted.get(player.getUUID());
        return last != null && now - last < SAVE_COOLDOWN_MILLIS;
    }

    private static void accepted(Map<UUID, Long> lastAccepted, ServerPlayer player) {
        lastAccepted.put(player.getUUID(), System.currentTimeMillis());
    }

    private static void reply(ServerPlayer player, boolean ok, List<Note> notes) {
        Network.send(player, new EditorResultPayload(ok, notes));
        if (!ok) {
            // Also sent to chat so the reason survives closing the screen; the first red line, not the first line.
            Note reason = notes.stream().filter(note -> note.level() == EditorResultPayload.Level.BAD)
                    .findFirst().orElse(notes.get(0));
            player.sendSystemMessage(Component.literal(reason.text()).withStyle(ChatFormatting.RED));
        }
    }
}
