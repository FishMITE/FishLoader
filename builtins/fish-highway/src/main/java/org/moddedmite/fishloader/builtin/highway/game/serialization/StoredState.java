package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.Block;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagString;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.Map;
import java.util.TreeMap;

/** Stable disk identity. A negative meta distinguishes named states and air from raw metadata. */
public record StoredState(String name, int meta, Map<String, String> properties) {
    public static StoredState capture(int slot, int meta, int encoded) {
        String name = BlockSerialization.name(slot);
        if (slot == 0) {
            if (encoded != 0) throw new IllegalArgumentException("Air with extended state");
            return new StoredState(name, -1, Map.of());
        }
        Block block = Block.blocksList[slot];
        var definition = StateDefinition.forBlock(block);
        if (definition == null || definition.getProperties().isEmpty()) {
            if (encoded != 0) throw new IllegalArgumentException("Unexpected extension for " + name);
            return new StoredState(name, meta, Map.of());
        }
        var state = encoded == 0 ? BlockState.of(block, meta) : new BlockState(block, meta, encoded - 1);
        var values = new TreeMap<String, String>();
        for (var property : definition.getProperties()) values.put(property.getName(), value(state, property));
        return new StoredState(name, -1, values);
    }

    private static <T extends Comparable<T>> String value(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    public NBTTagCompound write() {
        var tag = new NBTTagCompound();
        tag.setString("Name", name);
        if (meta >= 0) tag.setByte("Meta", (byte) meta);
        if (!properties.isEmpty()) {
            var values = new NBTTagCompound();
            properties.forEach(values::setString);
            tag.setCompoundTag("Properties", values);
        }
        return tag;
    }

    public static StoredState read(NBTTagCompound tag) {
        if (!(tag.getTag("Name") instanceof NBTTagString key)) throw new IllegalArgumentException("Missing Name");
        String name = key.data;
        RegistrySerialization.parse(name);
        if (name.equals(BlockSerialization.AIR)) {
            if (tag.getTags().size() != 1) throw new IllegalArgumentException("Invalid air state");
            return new StoredState(name, -1, Map.of());
        }
        if (tag.getTags().size() != 2) throw new IllegalArgumentException("Invalid state fields for " + name);
        if (tag.getTag("Meta") instanceof NBTTagByte raw && (raw.data & ~15) == 0)
            return new StoredState(name, raw.data, Map.of());
        if (!(tag.getTag("Properties") instanceof NBTTagCompound props) || props.getTags().isEmpty())
            throw new IllegalArgumentException("Invalid Properties or Meta for " + name);
        var values = new TreeMap<String, String>();
        for (Object field : props.getTags()) {
            if (!(field instanceof NBTTagString text)) throw new IllegalArgumentException("Invalid property in " + name);
            values.put(text.getName(), text.data);
        }
        return new StoredState(name, -1, values);
    }

    public BlockState resolve() {
        int slot = BlockSerialization.readId(name);
        if (slot == 0) return BlockState.AIR;
        Block block = Block.blocksList[slot];
        var definition = StateDefinition.forBlock(block);
        if (definition == null || definition.getProperties().isEmpty()) {
            if (meta < 0) throw new IllegalArgumentException("Missing Meta for " + name);
            return BlockState.of(block, meta);
        }
        if (properties.size() != definition.getProperties().size())
            throw new IllegalArgumentException("Property count mismatch for " + name);
        int index = 0;
        for (var property : definition.getProperties()) {
            String raw = properties.get(property.getName());
            if (raw == null) throw new IllegalArgumentException("Missing " + name + "." + property.getName());
            var value = property.getValue(raw).orElseThrow(() ->
                    new IllegalArgumentException("Invalid " + name + "." + property.getName() + "=" + raw));
            index = definition.withValue(property, value, index);
        }
        return definition.state(index);
    }
}
