package com.lion.datadrivenvillagers.mixin;

import com.lion.datadrivenvillagers.DataDrivenVillagers;
import com.lion.datadrivenvillagers.profession.ProfessionRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.entity.ai.village.poi.PoiType;

/// Appends our points of interest to `minecraft:acquirable_job_site` while the tag is bound. The job
/// site sensor only considers POIs in that tag, and the ids do not exist before the config folder is
/// read, so a datapack tag file cannot carry them. The hook sits on `prepareTagReload`, which covers
/// server load, `/reload` and client sync.
@Mixin(MappedRegistry.class)
public abstract class SimpleRegistryMixin<T> {

    @Shadow
    public abstract ResourceKey<? extends Registry<T>> key();

    @ModifyVariable(method = "prepareTagReload", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private TagLoader.LoadResult<T> datadrivenvillagers$addJobSitesOnReload(
            TagLoader.LoadResult<T> registryTags) {
        if (!datadrivenvillagers$isPointOfInterestRegistry() || ProfessionRegistry.poiEntries().isEmpty()) {
            return registryTags;
        }

        Map<TagKey<T>, List<Holder<T>>> tags = new HashMap<>(registryTags.tags());
        TagKey<T> jobSites = datadrivenvillagers$acquirableJobSite();
        List<Holder<T>> merged = new ArrayList<>(tags.getOrDefault(jobSites, List.of()));
        if (datadrivenvillagers$append(merged) == 0) {
            return registryTags;
        }

        tags.put(jobSites, List.copyOf(merged));
        return new TagLoader.LoadResult<>(registryTags.key(), tags);
    }

    @Unique
    private boolean datadrivenvillagers$isPointOfInterestRegistry() {
        return Registries.POINT_OF_INTEREST_TYPE.equals(key());
    }

    @SuppressWarnings("unchecked")
    @Unique
    private TagKey<T> datadrivenvillagers$acquirableJobSite() {
        return (TagKey<T>) PoiTypeTags.ACQUIRABLE_JOB_SITE;
    }

    /// @return how many were new; a second pass over an already patched list adds nothing
    @SuppressWarnings("unchecked")
    @Unique
    private int datadrivenvillagers$append(List<Holder<T>> target) {
        int added = 0;
        for (Holder<PoiType> entry : ProfessionRegistry.poiEntries()) {
            Holder<T> cast = (Holder<T>) entry;
            if (!target.contains(cast)) {
                target.add(cast);
                added++;
            }
        }

        if (added > 0) {
            DataDrivenVillagers.LOGGER.info("Added {} job site(s) to {}", added,
                    PoiTypeTags.ACQUIRABLE_JOB_SITE.location());
        }
        return added;
    }
}
