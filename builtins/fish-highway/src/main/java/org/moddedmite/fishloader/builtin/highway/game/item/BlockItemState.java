package org.moddedmite.fishloader.builtin.highway.game.item;

import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;

import net.minecraft.Block;
import net.minecraft.ItemBlock;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagString;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Only explicitly selected extended properties travel with the item form. */
public final class BlockItemState {
    public static final String TAG = "FishHighwayState";
    private static final Map<Block, List<Property<?>>> KEPT = new IdentityHashMap<>();

    private BlockItemState() {}

    public static void register(Block block, Property<?>[] properties) {
        RegistryBootstrap.checkWritable();
        var definition = StateDefinition.forBlock(block);
        if (definition == null || properties.length == 0 || Highway.getBlockItem(block).isEmpty())
            throw new IllegalArgumentException("Expected properties on a registered block with an item form");
        var all = definition.getProperties();
        var extended = all.subList(definition.getLegacyPropertyCount(), all.size());
        List<Property<?>> selected = List.of(properties);
        if (!extended.containsAll(selected) || selected.stream().distinct().count() != selected.size())
            throw new IllegalArgumentException("Expected distinct extended properties owned by the block");
        if (KEPT.putIfAbsent(block, extended.stream().filter(selected::contains).toList()) != null)
            throw new IllegalStateException("Block item properties already registered");
    }

    public static List<Property<?>> properties(Block block) { return KEPT.getOrDefault(block, List.of()); }

    public static <T extends Comparable<T>> String name(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    /** Returns a new stack if any state must be attached. Never alter a shared loot stack. */
    public static ItemStack capture(ItemStack stack, BlockState state) {
        if (state == null || state.isAir() || stack == null || !(stack.getItem() instanceof ItemBlock item)
                || item.getBlock() != state.getBlock() || !KEPT.containsKey(state.getBlock())) return stack;
        var tag = new NBTTagCompound();
        tag.setString("Name", state.identifier().toString());
        var values = new NBTTagCompound();
        for (var property : properties(state.getBlock())) values.setString(property.getName(), name(state, property));
        tag.setCompoundTag("Properties", values);
        var copy = stack.copy();
        if (!copy.hasTagCompound()) copy.setTagCompound(new NBTTagCompound());
        copy.getTagCompound().setCompoundTag(TAG, tag);
        return copy;
    }

    /** Keep placement metadata and reject malformed, stale or foreign tags before touching the world. */
    public static BlockState restore(Block block, ItemStack stack, int metadata) {
        var state = BlockState.of(block, metadata);
        if (!stack.hasTagCompound() || !stack.getTagCompound().hasKey(TAG)) return state;
        if (!(stack.getItem() instanceof ItemBlock item) || item.getBlock() != block)
            throw new IllegalArgumentException("Wrong block item");
        return decode(state, stack.getTagCompound());
    }

    public static BlockState decode(BlockState state, NBTTagCompound root) {
        var selected = properties(state.getBlock());
        if (selected.isEmpty() || !(root.getTag(TAG) instanceof NBTTagCompound tag)
                || !(tag.getTag("Name") instanceof NBTTagString id) || !state.identifier().toString().equals(id.data)
                || !(tag.getTag("Properties") instanceof NBTTagCompound values)
                || values.getTags().size() != selected.size())
            throw new IllegalArgumentException("Invalid block item state");
        var definition = StateDefinition.forBlock(state.getBlock());
        int index = state.getStateIndex();
        for (var property : selected) {
            if (!(values.getTag(property.getName()) instanceof NBTTagString value))
                throw new IllegalArgumentException("Missing item property " + property.getName());
            var parsed = property.getValue(value.data).orElseThrow(() ->
                    new IllegalArgumentException("Invalid item property " + property.getName()));
            index = definition.withValue(property, parsed, index);
        }
        return definition.state(index);
    }
}
