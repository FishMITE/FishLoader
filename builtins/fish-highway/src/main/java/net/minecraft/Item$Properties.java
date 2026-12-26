package net.minecraft;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.ConstructionContext;

import java.util.Objects;

/** HighwayConstructors supplies the InnerClasses metadata for Item.Properties. */
public final class Item$Properties {
    private final DataComponentMap.Builder components = DataComponentMap.builder();
    private ResourceKey<Item> id;
    private int stackSize;
    private int durability;
    private Material material;
    private float difficulty = -1;
    private Identifier texture;

    public <T> Item$Properties component(DataComponentType<T> type, T value) {
        components.set(type, value);
        return this;
    }

    DataComponentMap buildComponents() {
        return components.build();
    }

    public Item$Properties setId(ResourceKey<Item> key) {
        if (!key.isFor(Registries.ITEM)) throw new IllegalArgumentException("Expected item key: " + key);
        id = key;
        return this;
    }

    public Item$Properties stacksTo(int size) {
        if (size < 1 || size > 64) throw new IllegalArgumentException("Stack size outside 1..64: " + size);
        if (durability > 0 && size != 1) throw new IllegalArgumentException("Damageable items cannot stack");
        stackSize = size;
        return this;
    }

    public Item$Properties durability(int value) {
        if (value < 1) throw new IllegalArgumentException("Invalid durability: " + value);
        durability = value;
        stackSize = 1;
        return this;
    }

    public Item$Properties material(Material value) {
        material = Objects.requireNonNull(value);
        return this;
    }

    public Item$Properties craftingDifficulty(float value) {
        if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid difficulty: " + value);
        difficulty = value;
        return this;
    }

    public Item$Properties texture(Identifier value) {
        texture = Objects.requireNonNull(value);
        return this;
    }

    String validate() {
        Identifier name = ConstructionContext.currentName();
        if (id != null && !id.identifier().equals(name)) {
            throw new IllegalArgumentException("Item key " + id + " conflicts with registration " + name);
        }
        return texture == null ? null : texture.toString();
    }

    void apply(Item item) {
        if (durability > 0 && !item.isDamageable()) {
            throw new IllegalArgumentException("durability requires IDamageableItem: " + ConstructionContext.currentName());
        }
        if (item.isDamageable() && stackSize > 1) throw new IllegalArgumentException("Damageable items cannot stack");
        if (material != null) item.setMaterial(material);
        if (stackSize != 0) item.setMaxStackSize(stackSize);
        if (durability > 0) item.setMaxDamage(durability);
        if (difficulty >= 0) item.setCraftingDifficultyAsComponent(difficulty);
    }
}
