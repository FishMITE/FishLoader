package net.minecraft;

import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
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
    // R196 reads immediate declarations while constructing native items and stacks.
    private final DataComponentMap.Builder components = DataComponentMap.builder();
    private DataComponentInitializers.Initializer<Item> componentInitializer = (builder, context, key) -> {};
    private final java.util.Set<DataComponentType<?>> delayedTypes = new java.util.HashSet<>();
    private ResourceKey<Item> id;
    private String descriptionPrefix = "item.";
    private String description;
    private int stackSize;
    private int durability;
    private Material material;
    private float difficulty = -1;
    private Identifier texture;
    private boolean layeredBow;
    private boolean fireResistant;
    public ItemStackTemplate craftingRemainingItem;

    public Item$Properties craftRemainder(Item craftingRemainingItem) {
        return this.craftRemainder(new ItemStackTemplate(craftingRemainingItem));
    }

    public Item$Properties craftRemainder(ItemStackTemplate craftingRemainingItem) {
        this.craftingRemainingItem = craftingRemainingItem;
        return this;
    }

    // Numeric R196 items declare their container after construction via setContainerItem.
    public static ItemStackTemplate craftingRemainder(Item item, ItemStackTemplate declared) {
        if (declared != null) return declared;
        return item.hasContainerItem() ? new ItemStackTemplate(item.getContainerItem()) : null;
    }

    /** Use standby and pulling_0..2 under the texture directory, with the arrow drawn separately. */
    public Item$Properties layeredBow() {
        layeredBow = true;
        return this;
    }

    public <T> Item$Properties component(DataComponentType<T> type, T value) {
        if (type == DataComponents.DAMAGE_RESISTANT) fireResistant = false;
        componentInitializer = componentInitializer.add(type, value);
        components.set(type, value);
        return this;
    }

    public <T> Item$Properties delayedComponent(DataComponentType<T> type,
            DataComponentInitializers.SingleComponentInitializer<T> initializer) {
        componentInitializer = componentInitializer.andThen(initializer.asInitializer(type));
        delayedTypes.add(type);
        return this;
    }

    public <T> Item$Properties delayedHolderComponent(DataComponentType<Holder<T>> type, ResourceKey<T> valueKey) {
        return delayedComponent(type, context -> context.getOrThrow(valueKey));
    }

    public Item$Properties food(DataComponents.Food food, Consumable behavior) {
        return component(DataComponents.FOOD, food).component(DataComponents.CONSUMABLE, behavior);
    }

    public Item$Properties food(DataComponents.Food food) { return food(food, new Consumable(1.6f, net.minecraft.world.item.ItemUseAnimation.EAT)); }

    public Item$Properties usingConvertsTo(ItemStack result) {
        return component(DataComponents.USE_REMAINDER, new UseRemainder(result));
    }

    public Item$Properties useCooldown(float seconds) { return component(DataComponents.USE_COOLDOWN, new UseCooldown(seconds)); }

    public Item$Properties useCooldown(float seconds, Identifier group) {
        return component(DataComponents.USE_COOLDOWN, new UseCooldown(seconds, java.util.Optional.of(group)));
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

    private ResourceKey<Item> itemIdOrThrow() {
        return Objects.requireNonNull(id, "Item id not set");
    }

    private DataComponentInitializers.Initializer<Item> finalizeInitializer() {
        return componentInitializer;
    }

    public DataComponentMap buildComponents() {
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.add(itemIdOrThrow(), finalizeInitializer());
        return components.build();
    }

    public Item$Properties setId(ResourceKey<Item> key) {
        if (!key.isFor(Registries.ITEM)) throw new IllegalArgumentException("Expected item key: " + key);
        id = key;
        return this;
    }

    public Item$Properties overrideDescription(String descriptionId) {
        description = Objects.requireNonNull(descriptionId);
        return this;
    }

    public Item$Properties useBlockDescriptionPrefix() {
        description = null;
        descriptionPrefix = "block.";
        return this;
    }

    public Item$Properties useItemDescriptionPrefix() {
        description = null;
        descriptionPrefix = "item.";
        return this;
    }

    public String descriptionId() {
        return description != null ? description : descriptionPrefix + ConstructionContext.defaultName();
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

    public String validate() {
        Identifier name = ConstructionContext.currentName();
        if (id == null) id = ResourceKey.create(Registries.ITEM, name);
        if (!id.identifier().equals(name)) {
            throw new IllegalArgumentException("Item key " + id + " conflicts with registration " + name);
        }
        return texture == null ? null : texture.toString();
    }

    public Material archeryMaterial(boolean arrow) {
        validate();
        Material result = material != null ? material : arrow ? Material.flint : Material.wood;
        if (arrow && ItemArrow.getArrowIndex(result) < 0)
            throw new IllegalArgumentException("Unsupported arrowhead material for " + ConstructionContext.currentName());
        return result;
    }

    public void apply(Item item) {
        if (!delayedTypes.isEmpty())
            org.moddedmite.fishloader.builtin.highway.game.item.NativeItemDefaults.declareDelayed(item, delayedTypes);
        if (item instanceof ItemBlock form) {
            item.setCraftingDifficultyAsComponent(form.getBlock().getCraftingDifficultyAsComponent(0));
            item.setMaxStackSize(form.getBlock().getItemStackLimit());
            if (texture != null) item.setTextureName(texture.toString());
        }
        if (fireResistant) org.moddedmite.fishloader.builtin.highway.game.item.NativeItemDefaults.fireResistant(item);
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
