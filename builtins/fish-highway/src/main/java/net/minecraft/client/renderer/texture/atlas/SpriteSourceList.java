package net.minecraft.client.renderer.texture.atlas;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableList.Builder;
import com.google.gson.JsonElement;
import org.apache.logging.log4j.LogManager;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.Predicate;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.atlas.sources.DirectoryLister;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.StrictJsonParser;
import org.apache.logging.log4j.Logger;

public class SpriteSourceList {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final FileToIdConverter ATLAS_INFO_CONVERTER = new FileToIdConverter("atlases", ".json");
    private final List<SpriteSource> sources;

    private SpriteSourceList(List<SpriteSource> sources) {
        this.sources = sources;
    }

    /// @deprecated Neo: use [#list(ResourceManager, java.util.Set)] instead
    @Deprecated
    public List<SpriteSource.Loader> list(ResourceManager resourceManager) {
        return this.list(resourceManager, java.util.Set.of());
    }

    public List<SpriteSource.Loader> list(ResourceManager resourceManager, java.util.Set<net.minecraft.server.packs.metadata.MetadataSectionType<?>> additionalMetadata) {
        final Map<Identifier, SpriteSource.DiscardableLoader> sprites = new HashMap<>();
        SpriteSource.Output output = new SpriteSource.Output() {
            @Override
            public void add(Identifier id, SpriteSource.DiscardableLoader sprite) {
                SpriteSource.DiscardableLoader previous = sprites.put(id, sprite);
                if (previous != null) {
                    previous.discard();
                }
            }

            @Override
            public void removeAll(Predicate<Identifier> predicate) {
                Iterator<Entry<Identifier, SpriteSource.DiscardableLoader>> it = sprites.entrySet().iterator();

                while (it.hasNext()) {
                    Entry<Identifier, SpriteSource.DiscardableLoader> entry = it.next();
                    if (predicate.test(entry.getKey())) {
                        entry.getValue().discard();
                        it.remove();
                    }
                }
            }
        };
        // Neo: pass additional metadata types to the sprite sources
        try {
            this.sources.forEach(s -> s.run(resourceManager, output, additionalMetadata));
        } catch (Throwable failure) {
            sprites.values().forEach(SpriteSource.DiscardableLoader::discard);
            throw failure;
        }
        Builder<SpriteSource.Loader> result = ImmutableList.builder();
        result.add(loader -> MissingTextureAtlasSprite.create());
        result.addAll(sprites.values());
        return result.build();
    }

    public static SpriteSourceList load(ResourceManager resourceManager, Identifier atlasId) {
        Identifier resourceId = ATLAS_INFO_CONVERTER.idToFile(atlasId);
        List<SpriteSource> loaders = new ArrayList<>();

        // R196 has no generated vanilla atlas definitions. Run its supported defaults first.
        if (atlasId.equals(AtlasIds.PARTICLES)) loaders.add(new DirectoryLister("particle", ""));
        if (atlasId.equals(AtlasIds.BLOCKS)) loaders.add(new DirectoryLister("block", "block/"));
        if (atlasId.equals(AtlasIds.ITEMS)) loaders.add(new DirectoryLister("item", "item/"));

        for (Resource entry : resourceManager.getResourceStack(resourceId)) {
            try (BufferedReader reader = entry.openAsReader()) {
                Dynamic<JsonElement> contents = new Dynamic<>(JsonOps.INSTANCE, StrictJsonParser.parse(reader));
                loaders.addAll(SpriteSources.FILE_CODEC.parse(contents).getOrThrow());
            } catch (Exception e) {
                LOGGER.error("Failed to parse atlas definition {} in pack {}", resourceId, entry.sourcePackId(), e);
            }
        }

        return new SpriteSourceList(loaders);
    }
}
