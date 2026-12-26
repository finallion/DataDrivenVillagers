package com.lion.datadrivenvillagers.client;

import com.lion.datadrivenvillagers.ConfigFiles;
import com.lion.datadrivenvillagers.DataDrivenVillagers;
import com.lion.datadrivenvillagers.PngHeader;
import com.lion.datadrivenvillagers.TexturedDefinition;
import com.lion.datadrivenvillagers.network.SyncedLooks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/// Registers textures that are not in a resource pack (a png next to the json, or bytes a server
/// sent) in the texture manager under the id vanilla derives from the registry id, which keeps our
/// namespace. Lazy, on the first lookup from the clothing renderer: a client initializer runs inside
/// the MinecraftClient constructor, before the texture manager exists.
public final class RuntimeTextures {

    /// Result per id, so an unreadable file is logged once and not retried every frame.
    private static final Map<Identifier, Boolean> HANDLED = new HashMap<>();

    /// Every id registered here, so leaving a world can hand the images back to the GPU.
    private static final Set<Identifier> REGISTERED = new HashSet<>();

    private static final Set<Identifier> SYNCED = new HashSet<>();

    /// Compared only on the render thread; the server thread's reload never touches this field, so no lock is needed.
    private static int generation = -1;
    private static int syncedGeneration = -1;

    private RuntimeTextures() {}

    /// Empty means no file was named or it could not be read; the caller then falls back to vanilla.
    public static Optional<Identifier> fromFile(TexturedDefinition definition, Path folder, String entityType) {
        Optional<String> file = definition.textureFileFor(entityType);

        if (file.isEmpty()) {
            return Optional.empty();
        }

        Identifier id = definition.vanillaTextureId(entityType);

        return ensure(id, () -> {
            Optional<Path> png = ConfigFiles.resolveInside(folder, file.get());

            if (png.isEmpty()) {
                throw new IOException("\"" + file.get() + "\" is not a file name inside " + folder);
            }

            if (!Files.isRegularFile(png.get())) {
                throw new IOException("no such file");
            }

            return Files.newInputStream(png.get());
        }, () -> ConfigFiles.resolveInside(folder, file.get()).map(Path::toString).orElse(file.get()) + " for " + definition.id(), false) ? Optional.of(id) : Optional.empty();
    }

    /// Bytes a server sent, for one entity type.
    public static Optional<Identifier> fromBytes(SyncedLooks.Look look, String entityType) {
        Optional<byte[]> png = look.pngFor(entityType);

        if (png.isEmpty()) {
            return Optional.empty();
        }

        Identifier id = look.textureId(entityType);
        return ensure(id, () -> new ByteArrayInputStream(png.get()), () -> "the image the server sent for " + look.definition(), true) ? Optional.of(id) : Optional.empty();
    }

    /// Queued to the render thread, since the texture manager only lives there.
    public static void destroyAll() {
        MinecraftClient client = MinecraftClient.getInstance();
        client.execute(() -> {
            TextureManager textures = client.getTextureManager();
            for (Identifier id : REGISTERED) {
                textures.destroyTexture(id);
            }
            REGISTERED.clear();
            SYNCED.clear();
            HANDLED.clear();
        });
    }

    private interface Source {
        InputStream open() throws IOException;
    }

    private static boolean ensure(Identifier id, Source source, Supplier<String> what, boolean synced) {
        if (generation != DataDrivenVillagers.generation() || syncedGeneration != SyncedLooks.generation()) {
            generation = DataDrivenVillagers.generation();
            syncedGeneration = SyncedLooks.generation();
            HANDLED.clear();
            destroySynced();
        }

        Boolean known = HANDLED.get(id);
        if (known != null) {
            return known;
        }

        boolean registered = register(id, source, what, synced);
        HANDLED.put(id, registered);
        return registered;
    }

    /// Frees every id the previous sync registered; a fresh definition id on each sync would else leak them.
    private static void destroySynced() {
        if (SYNCED.isEmpty()) {
            return;
        }
        TextureManager textures = MinecraftClient.getInstance().getTextureManager();
        for (Identifier id : SYNCED) {
            textures.destroyTexture(id);
            REGISTERED.remove(id);
        }
        SYNCED.clear();
    }

    private static boolean register(Identifier id, Source source, Supplier<String> what, boolean synced) {
        try (InputStream in = new BufferedInputStream(source.open())) {
            // Header first: server images are untrusted, and the decoder allocates width times height blindly.
            in.mark(PngHeader.LENGTH * 2);
            byte[] head = in.readNBytes(PngHeader.LENGTH);
            in.reset();
            Optional<String> rejected = PngHeader.rejection(head);
            if (rejected.isPresent()) {
                DataDrivenVillagers.LOGGER.error("Refusing texture {}: {}", what.get(), rejected.get());
                return false;
            }

            NativeImage image = NativeImage.read(in);
            TextureManager textures = MinecraftClient.getInstance().getTextureManager();
            // Registering over an existing id would leak the old image on the GPU after every reload.
            textures.destroyTexture(id);
            textures.registerTexture(id, new NativeImageBackedTexture(id::toString, image));
            REGISTERED.add(id);
            if (synced) {
                SYNCED.add(id);
            }
            return true;
        } catch (IOException e) {
            DataDrivenVillagers.LOGGER.error("Could not read texture {}: {}", what.get(), e.getMessage());
            return false;
        }
    }
}
