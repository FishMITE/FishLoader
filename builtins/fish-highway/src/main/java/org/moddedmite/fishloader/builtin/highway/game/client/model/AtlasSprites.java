package org.moddedmite.fishloader.builtin.highway.game.client.model;

import java.nio.IntBuffer;
import java.util.*;
import net.minecraft.AnimationFrame;
import net.minecraft.AnimationMetadataSection;
import net.minecraft.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.atlas.*;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.ARGB;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;

/** R196 stitch boundary. Only the host sees physical names and int[] frames. */
public final class AtlasSprites {
    private final Map<String, TextureAtlasSprite> sprites = new HashMap<>();
    private final ResourceManager resources;
    private final boolean blocks;

    public AtlasSprites(ResourceManager resources, boolean blocks, Set<String> nativeNames) {
        this.resources = resources;
        this.blocks = blocks;
        load(blocks ? AtlasIds.BLOCKS : AtlasIds.ITEMS, nativeNames);
        if (blocks) load(AtlasIds.PARTICLES, nativeNames);
    }

    private void load(Identifier atlas, Set<String> nativeNames) {
        var loader = SpriteResourceLoader.create(Set.of());
        var sources = SpriteSourceList.load(resources, atlas).list(resources, Set.of());
        var pending = sources.iterator();
        try {
            while (pending.hasNext()) {
                try (var contents = pending.next().get(loader)) {
                    if (contents == null || contents.name().equals(MissingTextureAtlasSprite.getLocation())) continue;
                    String name = physicalName(atlas, contents.name());
                    if (!nativeNames.contains(name)) sprites.put(name, new Prepared(name, contents));
                }
            }
        } finally {
            pending.forEachRemaining(source -> {
                if (source instanceof SpriteSource.DiscardableLoader discardable) discardable.discard();
            });
        }
    }

    public static String physicalName(Identifier atlas, Identifier id) {
        String path = id.getPath();
        if (atlas.equals(AtlasIds.PARTICLES)) return id.getNamespace() + ":__fish_particle/" + path;
        String prefix = atlas.equals(AtlasIds.BLOCKS) ? "block/" : "item/";
        String local = path.startsWith(prefix) ? path.substring(prefix.length()) : null;
        if (local == null || local.startsWith("__fish_particle/") || local.startsWith("__fish_atlas/"))
            local = "__fish_atlas/" + path;
        return id.getNamespace() + ":" + local;
    }

    public Collection<TextureAtlasSprite> sprites() {
        return sprites.values();
    }

    public TextureAtlasSprite get(String name) {
        return sprites.get(name);
    }

    // Never let a filtered modern texture come back via R196's direct PNG lookup.
    public boolean managed(String name) {
        if (sprites.containsKey(name)) return true;
        var id = Identifier.tryParse(name);
        return id != null && resources.getResource(id.withPrefix(blocks ? "textures/block/" : "textures/item/").withSuffix(".png")).isPresent();
    }

    public interface FrameSequence {
        void highway$frames(java.util.function.BiConsumer<Integer, Integer> consumer);
    }

    private static final class Prepared extends TextureAtlasSprite {
        Prepared(String name, SpriteContents source) {
            super(name);
            width = source.width();
            height = source.height();
            var image = source.getOriginalImage();
            IntBuffer pixels = image.getPixelBytes().asIntBuffer();
            int columns = image.getWidth() / width;
            int count = source.isAnimated() ? columns * (image.getHeight() / height) : 1;
            List<int[]> frames = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                int x = i % columns * width;
                int y = i / columns * height;
                int[] frame = new int[width * height];
                for (int row = 0; row < height; row++)
                    pixels.get((y + row) * image.getWidth() + x, frame, row * width, width);
                for (int j = 0; j < frame.length; j++) frame[j] = ARGB.fromABGR(frame[j]);
                frames.add(frame);
            }
            if (source.isAnimated()) {
                List<AnimationFrame> sequence = new ArrayList<>();
                source.highway$frames((index, time) -> sequence.add(new AnimationFrame(index, time)));
                // R196 uploads index zero before ticking. Preserve the source's initial frame.
                int first = sequence.getFirst().getFrameIndex();
                if (first != 0) {
                    Collections.swap(frames, 0, first);
                    sequence.replaceAll(frame -> {
                        int index = frame.getFrameIndex();
                        return new AnimationFrame(index == first ? 0 : index == 0 ? first : index, frame.getFrameTime());
                    });
                }
                ((ClientModels.SpriteState)(Object)this).highway$animation(new AnimationMetadataSection(sequence, width, height, 1));
            }
            setFramesTextureData(frames);
        }
    }
}
