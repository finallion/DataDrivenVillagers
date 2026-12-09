package com.lion.datadrivenvillagers.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.TemplateSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/// Runs vanilla's data fixers on a structure nbt and builds the template.
@Mixin(TemplateSource.class)
public interface TemplateSourceInvoker {

    @Invoker("readStructure")
    StructureTemplate ddv$readStructure(CompoundTag nbt);
}
