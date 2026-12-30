package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagEnd;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;

import java.util.HashSet;

import static net.minecraft.core.registries.BuiltInRegistries.*;

/** Store only persistent overrides. An empty compound under !namespace:path removes a default. */
public final class ComponentSerialization {
    private static final String KEY = "components";

    private ComponentSerialization() {}

    private static RegistryOps<NBTBase> ops() {
        var lookup = org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload.currentRegistries();
        return RegistryOps.create(NbtOps.withRegistries(RegistryOps.forLookup(lookup)), lookup);
    }

    public static void write(NBTTagCompound root, DataComponentPatch patch) {
        if (patch.isEmpty()) {
            root.removeTag(KEY);
            return;
        }
        var output = new NBTTagCompound();
        for (var entry : patch.entrySet()) {
            var type = entry.getKey();
            if (type.isTransient()) continue;
            Identifier id = DATA_COMPONENT_TYPE.getKey(type);
            if (id == null) throw new RegistrySerializationException("Unregistered persistent type in ItemStack.components");
            String name = id.toString();
            if (entry.getValue().isEmpty()) output.setCompoundTag("!" + name, new NBTTagCompound());
            else {
                try {
                    output.setTag(name, encode(type, patch));
                } catch (RuntimeException e) {
                    throw failure(root, name, e);
                }
            }
        }
        if (output.hasNoTags()) root.removeTag(KEY);
        else root.setCompoundTag(KEY, output);
    }

    private static <T> NBTBase encode(DataComponentType<T> type, DataComponentPatch patch) {
        var tag = type.codec().encodeStart(ops(), patch.get(type).orElseThrow()).getOrThrow();
        if (tag instanceof NBTTagEnd) throw new IllegalArgumentException("Cannot store an end tag");
        return tag.copy();
    }

    public static DataComponentPatch read(NBTTagCompound root) {
        if (!root.hasKey(KEY)) return DataComponentPatch.EMPTY;
        if (!(root.getTag(KEY) instanceof NBTTagCompound input)) {
            throw new RegistrySerializationException("Expected compound at ItemStack.components");
        }
        var patch = DataComponentPatch.builder();
        var seen = new HashSet<DataComponentType<?>>();
        for (Object child : input.getTags()) {
            var tag = (NBTBase) child;
            String name = tag.getName();
            try {
                boolean remove = name.startsWith("!");
                String key = remove ? name.substring(1) : name;
                var id = Identifier.parse(key);
                if (!id.toString().equals(key)) throw new IllegalArgumentException("Expected full component name");
                var type = DATA_COMPONENT_TYPE.getValue(id);
                if (type == null) throw new MissingRegistryEntryException("Unknown component " + id);
                if (type.isTransient()) throw new IllegalArgumentException("Transient component in save");
                if (!seen.add(type)) throw new IllegalArgumentException("Conflicting set and removal");
                if (remove) {
                    if (!(tag instanceof NBTTagCompound marker && marker.hasNoTags())) {
                        throw new IllegalArgumentException("Removal requires an empty compound");
                    }
                    patch.remove(type);
                } else decode(patch, type, tag);
            } catch (RuntimeException e) {
                throw failure(root, name, e);
            }
        }
        return patch.build();
    }

    private static <T> void decode(DataComponentPatch.Builder patch, DataComponentType<T> type, NBTBase tag) {
        patch.set(type, type.codec().parse(ops(), tag).getOrThrow());
    }

    private static RegistrySerializationException failure(NBTTagCompound root, String name, RuntimeException cause) {
        String message = "ItemStack[" + root.getString("id") + "].components[" + name + "]: " + cause.getMessage();
        return cause instanceof MissingRegistryEntryException ? new MissingRegistryEntryException(message, cause)
                : new RegistrySerializationException(message, cause);
    }
}
