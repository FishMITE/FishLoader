package net.minecraft.world.entity;

import net.minecraft.Entity;
import net.minecraft.World;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.EntitySizeAccessor;

import java.util.Objects;

/** Immutable type definition. Building a type never constructs an entity. */
public final class EntityType<T extends Entity> {
    @FunctionalInterface
    public interface EntityFactory<T extends Entity> {
        T create(EntityType<T> type, World world);
    }

    private final Class<T> implementation;
    private final ResourceKey<EntityType<?>> key;
    private final EntityFactory<T> factory;
    private final MobCategory category;
    private final boolean sized;
    private final float width;
    private final float height;
    private final int trackingRange;
    private final int updateInterval;

    private EntityType(ResourceKey<EntityType<?>> key, Builder<T> builder, Class<T> implementation) {
        this.implementation = implementation;
        if (!key.isFor(Registries.ENTITY_TYPE)) throw new IllegalArgumentException("Wrong registry for " + key);
        this.key = key;
        factory = builder.factory;
        category = builder.category;
        sized = builder.sized;
        width = builder.width;
        height = builder.height;
        trackingRange = builder.trackingRange;
        updateInterval = builder.updateInterval;
    }

    /** Null for definitions without an automatic R196 class binding. */
    public Class<T> implementation() { return implementation; }
    public ResourceKey<EntityType<?>> key() { return key; }
    public String getDescriptionId() { return key.identifier().toLanguageKey("entity"); }
    public java.util.Optional<net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable>> getDefaultLootTable() {
        return java.util.Optional.of(ResourceKey.create(Registries.LOOT_TABLE, key.identifier().withPrefix("entities/")));
    }
    public MobCategory getCategory() { return category; }
    public float getWidth() { return width; }
    public float getHeight() { return height; }
    public int clientTrackingRange() { return trackingRange; }
    public int updateInterval() { return updateInterval; }

    public T create(World world) {
        T result = Objects.requireNonNull(factory.create(this, world), "Empty entity factory result for " + key);
        if (implementation != null && result.getClass() != implementation) {
            throw new IllegalStateException("Expected " + implementation + " for " + key + ", got " + result.getClass());
        }
        if (sized) {
            ((EntitySizeAccessor) result).highway$setSize(width, height);
            // setSize grows the box from its minimum corner. Recenter at the factory position.
            result.setPosition(result.posX, result.posY, result.posZ);
        }
        return result;
    }

    public static final class Builder<T extends Entity> {
        private final EntityFactory<T> factory;
        private final MobCategory category;
        private boolean sized;
        private float width = 0.6F;
        private float height = 1.8F;
        private int trackingRange = 5;
        private int updateInterval = 3;

        private Builder(EntityFactory<T> factory, MobCategory category) {
            this.factory = Objects.requireNonNull(factory);
            this.category = Objects.requireNonNull(category);
        }

        public static <T extends Entity> Builder<T> of(EntityFactory<T> factory, MobCategory category) {
            return new Builder<>(factory, category);
        }

        public Builder<T> sized(float width, float height) {
            if (!Float.isFinite(width) || !Float.isFinite(height) || width <= 0 || height <= 0) {
                throw new IllegalArgumentException("Invalid entity size " + width + " x " + height);
            }
            this.sized = true;
            this.width = width;
            this.height = height;
            return this;
        }

        public Builder<T> clientTrackingRange(int range) {
            if (range <= 0 || range > Integer.MAX_VALUE / 16) throw new IllegalArgumentException("Invalid tracking range " + range);
            trackingRange = range;
            return this;
        }

        public Builder<T> updateInterval(int ticks) {
            if (ticks <= 0) throw new IllegalArgumentException("Invalid update interval " + ticks);
            updateInterval = ticks;
            return this;
        }

        public EntityType<T> build(ResourceKey<EntityType<?>> key) {
            return new EntityType<>(key, this, null);
        }

        public EntityType<T> build(ResourceKey<EntityType<?>> key, Class<T> implementation) {
            return new EntityType<>(key, this, Objects.requireNonNull(implementation));
        }
    }
}
