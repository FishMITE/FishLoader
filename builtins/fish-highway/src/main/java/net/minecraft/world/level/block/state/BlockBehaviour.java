package net.minecraft.world.level.block.state;

import net.minecraft.Block;
import net.minecraft.BlockConstants;
import net.minecraft.Material;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.block.BlockInitialization;
import org.moddedmite.fishloader.builtin.highway.game.registry.ConstructionContext;

import java.util.Objects;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.block.state.properties.Property;

/** Property namespace for R196 blocks. The game retains its existing Block hierarchy. */
public final class BlockBehaviour {
    private BlockBehaviour() {}

    public static final class Properties {
        private ResourceKey<Block> id;
        private Material material;
        private BlockConstants constants;
        private Identifier texture;
        private float hardness = Float.NaN;
        private float resistance = Float.NaN;
        private int light = -1;
        private boolean ticks;
        private final List<Property<?>> extended = new ArrayList<>();
        private final List<Property<?>> stateProperties = new ArrayList<>();
        private boolean lootOverrideSet;
        private java.util.Optional<net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable>> lootTableOverride = java.util.Optional.empty();

        public static Properties of() {
            return new Properties();
        }

        public Properties setId(ResourceKey<Block> key) {
            if (!key.isFor(Registries.BLOCK)) throw new IllegalArgumentException("Expected block key: " + key);
            id = key;
            return this;
        }

        public Properties material(Material value) {
            material = Objects.requireNonNull(value);
            return this;
        }

        public Properties constants(BlockConstants value) {
            constants = Objects.requireNonNull(value);
            return this;
        }

        public Properties strength(float value) {
            return strength(value, Math.max(0, value));
        }

        public Properties strength(float hardness, float resistance) {
            if (!Float.isFinite(hardness) || (hardness < 0 && hardness != -1)) {
                throw new IllegalArgumentException("Invalid hardness: " + hardness);
            }
            if (!Float.isFinite(resistance) || resistance < 0) {
                throw new IllegalArgumentException("Invalid explosion resistance: " + resistance);
            }
            this.hardness = hardness;
            this.resistance = resistance;
            return this;
        }

        public Properties instabreak() {
            return strength(0);
        }

        public Properties lightLevel(int level) {
            if (level < 0 || level > 15) throw new IllegalArgumentException("Light outside 0..15: " + level);
            light = level;
            return this;
        }

        public Properties randomTicks() {
            ticks = true;
            return this;
        }

        public Properties stateProperties(Property<?>... properties) {
            for (Property<?> property : properties) {
                Objects.requireNonNull(property);
                if (stateProperties.stream().anyMatch(existing -> existing == property || existing.getName().equals(property.getName())))
                    throw new IllegalArgumentException("Duplicate block property " + property.getName());
                stateProperties.add(property);
            }
            return this;
        }

        public Properties extendedStateProperties(Property<?>... properties) {
            extended.addAll(List.of(properties));
            return this;
        }

        public Properties texture(Identifier value) {
            texture = Objects.requireNonNull(value);
            return this;
        }

        public Properties noLootTable() {
            lootOverrideSet = true;
            lootTableOverride = java.util.Optional.empty();
            return this;
        }

        public Properties overrideLootTable(java.util.Optional<net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable>> table) {
            lootOverrideSet = true;
            lootTableOverride = Objects.requireNonNull(table);
            return this;
        }

        /** Called by the enhanced Block constructor before claiming a slot. */
        public Material validate() {
            Identifier name = ConstructionContext.currentName();
            if (id != null && !id.identifier().equals(name)) {
                throw new IllegalArgumentException("Block key " + id + " conflicts with registration " + name);
            }
            if (material == null) throw new IllegalStateException("Missing MITE material for " + name);
            return material;
        }

        public BlockConstants constants() {
            return constants == null ? new BlockConstants() : constants;
        }

        /** Apply before initializeBlock and the paired ItemBlock construction. */
        public void apply(Block block) {
            ((BlockInitialization) block).highway$properties(hardness, resistance, light, ticks);
            ((BlockInitialization) block).highway$stateDefinition(stateProperties.toArray(Property<?>[]::new), extended.toArray(Property<?>[]::new));
            if (texture != null) block.setTextureName(texture.toString());
            if (lootOverrideSet) {
                org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks.overrideBlockTable(block, lootTableOverride);
            }
        }
    }
}
