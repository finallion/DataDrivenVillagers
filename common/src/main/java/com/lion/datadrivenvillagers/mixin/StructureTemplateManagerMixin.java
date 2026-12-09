package com.lion.datadrivenvillagers.mixin;

import com.lion.datadrivenvillagers.DataDrivenVillagers;
import com.lion.datadrivenvillagers.structure.PlotGenerator;
import com.lion.datadrivenvillagers.structure.StructureDefinition;
import com.lion.datadrivenvillagers.structure.StructureLoader;
import com.lion.datadrivenvillagers.structure.StructureRegistry;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.ResourceManagerTemplateSource;

/// Serves structure templates from the config folder (an author's nbt) or from {@link PlotGenerator}
/// (a generated plot) by answering `tryLoad`. Hooking the loading method rather than the lookup
/// keeps the pool element a plain identifier and lets vanilla's template cache wrap the result.
@Mixin(StructureTemplateManager.class)
public abstract class StructureTemplateManagerMixin {

    @Shadow
    @Final
    private ResourceManagerTemplateSource resourceManagerSource;

    @Inject(method = "tryLoad(Lnet/minecraft/resources/Identifier;)Ljava/util/Optional;",
            at = @At("HEAD"), cancellable = true)
    private void datadrivenvillagers$loadFromConfigFolder(Identifier id,
                                                          CallbackInfoReturnable<Optional<StructureTemplate>> cir) {
        try {
            Optional<StructureRegistry.GeneratedTemplate> generated = StructureRegistry.generated(id);
            if (generated.isPresent()) {
                Identifier workstation = generated.get().definition().workstation().orElseThrow();
                CompoundTag plot = PlotGenerator.plot(workstation, generated.get().village());
                cir.setReturnValue(Optional.of(readStructure(plot)));
                return;
            }

            Optional<StructureDefinition> definition = StructureRegistry.get(id);
            if (definition.isEmpty() || definition.get().generated()) {
                return;
            }

            Path file = StructureLoader.fileOf(definition.get());
            if (!Files.isRegularFile(file)) {
                // The loader rejects a definition without its nbt, so the file vanished at runtime.
                DataDrivenVillagers.LOGGER.error("{} points at structure {}, which does not exist", id, file);
                return;
            }

            try (InputStream in = Files.newInputStream(file)) {
                CompoundTag nbt = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
                cir.setReturnValue(Optional.of(readStructure(nbt)));
            }
        } catch (IOException | RuntimeException e) {
            // Vanilla's own loader catches Throwable here; a bad nbt must not crash chunk generation.
            DataDrivenVillagers.LOGGER.error("Could not read structure {}", id, e);
        }
    }

    @Unique
    private StructureTemplate readStructure(CompoundTag nbt) {
        return ((TemplateSourceInvoker) (Object) resourceManagerSource).ddv$readStructure(nbt);
    }
}
