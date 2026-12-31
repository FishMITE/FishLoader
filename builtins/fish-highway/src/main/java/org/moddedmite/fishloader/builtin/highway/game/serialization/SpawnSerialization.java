package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.Entity;
import net.minecraft.EntityList;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import net.minecraft.world.entity.EntityType;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.EntityListAccessor;

import static net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;

/** Translate only R196 spawn references. A registry-only type has no EntityList slot. */
public final class SpawnSerialization {
    private SpawnSerialization() {}

    private static EntityType<?> bound(int slot) {
        var type = ENTITY_TYPE.get(slot).map(net.minecraft.core.Holder::value).orElse(null);
        Class<?> clazz = EntityList.getClassFromID(slot);
        if (slot <= 0 || slot > Short.MAX_VALUE || type == null || clazz == null
                || EntityList.getEntityID(clazz) != slot
                || Highway.getEntityType(clazz.asSubclass(Entity.class)).orElse(null) != type) {
            throw new MissingRegistryEntryException("Unbound entity slot " + slot);
        }
        return type;
    }

    public static String entityKey(int slot) {
        return bound(slot).key().identifier().toString();
    }

    public static short entitySlot(String key) {
        var type = RegistrySerialization.resolve(ENTITY_TYPE, key);
        int slot = ENTITY_TYPE.getId(type);
        if (bound(slot) != type) throw new MissingRegistryEntryException("Invalid entity slot for " + key);
        return (short) slot;
    }

    private static String savedName(String name) {
        var clazz = EntityListAccessor.names().get(name);
        if (clazz != null) return entityKey(EntityList.getEntityID(clazz));
        // A mod may already supply a canonical name, including for a built-in.
        return entityKey(entitySlot(name));
    }

    public static String spawnerName(String name) {
        if (name.indexOf(':') < 0 || EntityListAccessor.names().containsKey(name)) return name;
        return runtimeName(name);
    }

    private static String runtimeName(String key) {
        return EntityList.getStringFromID(entitySlot(key));
    }

    public static NBTTagCompound readSpawner(NBTTagCompound input) {
        var copy = (NBTTagCompound) input.copy();
        convert(copy, false);
        return copy;
    }

    public static void writeSpawner(NBTTagCompound output) {
        convert(output, true);
    }

    private static void convert(NBTTagCompound tag, boolean saving) {
        translate(tag, "EntityId", saving);
        properties(tag, "SpawnData", saving);
        if (!tag.hasKey("SpawnPotentials")) return;
        if (!(tag.getTag("SpawnPotentials") instanceof NBTTagList list)) {
            throw new RegistrySerializationException("Invalid SpawnPotentials");
        }
        for (int i = 0; i < list.tagCount(); i++) {
            if (!(list.tagAt(i) instanceof NBTTagCompound entry)) {
                throw new RegistrySerializationException("Invalid SpawnPotentials[" + i + "]");
            }
            translate(entry, "Type", saving);
            properties(entry, "Properties", saving);
        }
    }

    private static void properties(NBTTagCompound parent, String key, boolean saving) {
        if (!parent.hasKey(key)) return;
        if (!(parent.getTag(key) instanceof NBTTagCompound data)) {
            throw new RegistrySerializationException("Invalid spawner " + key);
        }
        if (data.hasKey("id")) translate(data, "id", saving);
        while (data.hasKey("Riding")) {
            if (!(data.getTag("Riding") instanceof NBTTagCompound mount)) {
                throw new RegistrySerializationException("Invalid spawner Riding");
            }
            translate(mount, "id", saving);
            data = mount;
        }
    }

    private static void translate(NBTTagCompound tag, String key, boolean saving) {
        if (!(tag.getTag(key) instanceof NBTTagString value)) {
            throw new RegistrySerializationException("Missing or invalid spawner " + key);
        }
        tag.setString(key, saving ? savedName(value.data) : runtimeName(value.data));
    }
}
