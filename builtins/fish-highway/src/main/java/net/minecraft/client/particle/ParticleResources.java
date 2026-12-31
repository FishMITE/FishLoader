package net.minecraft.client.particle;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import org.apache.logging.log4j.LogManager;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.TextureAtlasSprite;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StrictJsonParser;
import org.apache.logging.log4j.Logger;

public class ParticleResources {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final FileToIdConverter PARTICLE_LISTER = FileToIdConverter.json("particles");
    private static final Map<ResourceKey<ParticleProvider<?>>, ParticleResources.MutableSpriteSet> SPRITE_SETS = new HashMap<>();
    private final Map<ParticleType<?>, ParticleProvider<?>> providers = buildProviderLookup();
    private Runnable onReload;

    @VisibleForTesting
    static Map<ParticleType<?>, ParticleProvider<?>> buildProviderLookup() {
        Map<ParticleType<?>, ParticleProvider<?>> result = new Reference2ObjectOpenHashMap<>();

        for (Holder.Reference<ParticleType<?>> type : BuiltInRegistries.PARTICLE_TYPE.holders()) {
            ResourceKey<ParticleProvider<?>> key = particleTypeKey(type.key());
            ParticleProvider<?> provider = Objects.requireNonNull(
                BuiltInClientRegistries.PARTICLE_PROVIDER.getValue(key), () -> "Particle type " + key + " missing corresponding provider registration"
            );
            result.put(type.value(), provider);
        }

        return result;
    }

    public void onReload(Runnable onReload) {
        this.onReload = onReload;
    }

    private static ResourceKey<ParticleProvider<?>> particleTypeKey(ResourceKey<ParticleType<?>> key) {
        return ResourceKey.create(ClientRegistries.PARTICLE_PROVIDER, key.identifier());
    }

    private static ResourceKey<ParticleProvider<?>> particleTypeKey(ParticleType<?> type) {
        return ResourceKey.create(
            ClientRegistries.PARTICLE_PROVIDER,
            Objects.requireNonNull(BuiltInRegistries.PARTICLE_TYPE.getKey(type), () -> "Unregistered particle type: " + type)
        );
    }

    // R196 prepares synchronously. Publish only after TextureMap has stitched and uploaded.
    public Runnable prepare(ResourceManager manager, Function<Identifier, TextureAtlasSprite> lookup,
                            TextureAtlasSprite missingSprite) {
        Map<ResourceKey<ParticleProvider<?>>, List<Identifier>> definitions = new HashMap<>();
        PARTICLE_LISTER.listMatchingResources(manager).forEach((resourceId, resource) -> {
            var key = ResourceKey.create(ClientRegistries.PARTICLE_PROVIDER, PARTICLE_LISTER.fileToId(resourceId));
            loadParticleDescription(key, resource).ifPresent(textures -> definitions.put(key, textures));
        });
        return () -> {
            if (this.onReload != null) this.onReload.run();
            Set<Identifier> missingSprites = new HashSet<>();
            SPRITE_SETS.forEach((key, set) -> {
                List<Identifier> ids = definitions.get(key);
                if (ids == null) {
                    // The previous GL texture is retired even if a pack removed its description.
                    set.rebind(List.of());
                    return;
                }
                List<TextureAtlasSprite> contents = new ArrayList<>();
                for (Identifier id : ids) {
                    TextureAtlasSprite sprite = lookup.apply(id);
                    if (sprite == null || sprite == missingSprite) {
                        missingSprites.add(id);
                        sprite = missingSprite;
                    }
                    contents.add(sprite);
                }
                if (contents.isEmpty()) contents.add(missingSprite);
                set.rebind(contents);
            });
            if (!missingSprites.isEmpty()) {
                LOGGER.warn("Missing particle sprites: {}", missingSprites.stream().sorted().map(Identifier::toString).collect(Collectors.joining(",")));
            }
        };
    }

    public Runnable checkpoint() {
        var previous = new HashMap<MutableSpriteSet, List<TextureAtlasSprite>>();
        SPRITE_SETS.values().forEach(set -> previous.put(set, set.sprites));
        return () -> previous.forEach(MutableSpriteSet::rebind);
    }

    private Optional<List<Identifier>> loadParticleDescription(ResourceKey<ParticleProvider<?>> key, Resource resource) {
        if (!SPRITE_SETS.containsKey(key)) {
            LOGGER.debug("Redundant texture list for particle: {}", key.identifier());
            return Optional.empty();
        }

        try (Reader reader = resource.openAsReader()) {
            var data = GsonHelper.convertToJsonObject(StrictJsonParser.parse(reader), "particle");
            ParticleDescription description = ParticleDescription.fromJson(data);
            return Optional.of(description.getTextures());
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load description for particle " + key.identifier(), e);
        }
    }

    @SuppressWarnings("unchecked")
    public <T extends ParticleOptions> ParticleProvider<T> getProvider(T options) {
        return (ParticleProvider<T>)this.providers.get(options.getType());
    }

    /// Neo: Instantiate the given [SpriteParticleRegistration] for the given [ParticleType].
    ///
    /// Note: This method **must** only be called in the lambda passed to a `DeferredRegister` or from a `RegisterEvent` listener.
    /// Prefer using [net.neoforged.neoforge.client.registries.DependentDeferredRegister.ParticleProviders].
    public static <T extends ParticleOptions> ParticleProvider<T> instantiateSpriteParticleRegistration(ParticleType<T> type, SpriteParticleRegistration<T> registration) {
        ParticleResources.MutableSpriteSet spriteSet = new ParticleResources.MutableSpriteSet();
        ResourceKey<ParticleProvider<?>> key = particleTypeKey(type);
        SPRITE_SETS.put(key, spriteSet);
        return registration.create(spriteSet);
    }

    private static class MutableSpriteSet implements SpriteSet {
        private List<TextureAtlasSprite> sprites = List.of();

        @Override
        public TextureAtlasSprite get(int index, int max) {
            return this.sprites.get(index * (this.sprites.size() - 1) / max);
        }

        @Override
        public TextureAtlasSprite get(RandomSource random) {
            return this.sprites.get(random.nextInt(this.sprites.size()));
        }

        @Override
        public TextureAtlasSprite first() {
            return this.sprites.getFirst();
        }

        @Override
        public int size() {
            return this.sprites.size();
        }

        public void rebind(List<TextureAtlasSprite> ids) {
            this.sprites = ImmutableList.copyOf(ids);
        }
    }

    @FunctionalInterface
    public interface SpriteParticleRegistration<T extends ParticleOptions> {
        ParticleProvider<T> create(SpriteSet spriteSet);
    }
}
