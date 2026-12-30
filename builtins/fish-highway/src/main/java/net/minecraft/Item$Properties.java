package net.minecraft;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.*;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.registry.ConstructionContext;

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
    private boolean layeredBow;
    private boolean fireResistant;

    /** Use standby and pulling_0..2 under the texture directory, with the arrow drawn separately. */
    public Item$Properties layeredBow() {
        layeredBow = true;
        return this;
    }

    public <T> Item$Properties component(DataComponentType<T> type, T value) {
        if (type == DataComponents.DAMAGE_RESISTANT) fireResistant = false;
        components.set(type, value);
        return this;
    }

    public Item$Properties food(DataComponents.Food food, Consumable behavior) {
        return component(DataComponents.FOOD, food).component(DataComponents.CONSUMABLE, behavior);
    }

    public Item$Properties food(DataComponents.Food food) { return food(food, new Consumable(32, false)); }

    public Item$Properties usingConvertsTo(ItemStack result) {
        return component(DataComponents.USE_REMAINDER, new UseRemainder(result));
    }

    public Item$Properties useCooldown(int ticks) { return component(DataComponents.USE_COOLDOWN, new UseCooldown(ticks)); }

    public Item$Properties useCooldown(int ticks, Identifier group) {
        return component(DataComponents.USE_COOLDOWN, new UseCooldown(ticks, java.util.Optional.of(group)));
    }

    public Item$Properties equippable(EquipmentSlot slot) {
        return component(DataComponents.EQUIPPABLE, new Equippable(slot));
    }

    public Item$Properties equippableUnswappable(EquipmentSlot slot) {
        return component(DataComponents.EQUIPPABLE, new Equippable(slot, "", java.util.Optional.empty(), true, false, true, false));
    }

    public Item$Properties fireResistant() {
        fireResistant = true;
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

    Material archeryMaterial(boolean arrow) {
        Material result = material != null ? material : arrow ? Material.flint : Material.wood;
        if (arrow && ItemArrow.getArrowIndex(result) < 0)
            throw new IllegalArgumentException("Unsupported arrowhead material for " + ConstructionContext.currentName());
        return result;
    }

    void apply(Item item) {
        if (fireResistant) net.neoforged.neoforge.event.ModifyDefaultComponentsEvent.fireResistant(item);
        // The vanilla constructors already added wood and the reinforcement or arrowhead.
        if (layeredBow) {
            String directory = ConstructionContext.defaultTexture(validate());
            item.setTextureName(directory + "/standby");
            org.moddedmite.fishloader.builtin.highway.game.resources.ModelBindings.bindBow(item, directory);
        } else if (item instanceof ItemBow || item instanceof ItemArrow)
            item.setTextureName(ConstructionContext.defaultTexture(validate()));
        else if (material != null) item.setMaterial(material);
        if (durability > 0 && !item.isDamageable()) {
            throw new IllegalArgumentException("durability requires IDamageableItem: " + ConstructionContext.currentName());
        }
        if (item.isDamageable() && stackSize > 1) throw new IllegalArgumentException("Damageable items cannot stack");
        if (stackSize != 0) item.setMaxStackSize(stackSize);
        if (durability > 0) item.setMaxDamage(durability);
        if (difficulty >= 0) item.setCraftingDifficultyAsComponent(difficulty);
    }
}
