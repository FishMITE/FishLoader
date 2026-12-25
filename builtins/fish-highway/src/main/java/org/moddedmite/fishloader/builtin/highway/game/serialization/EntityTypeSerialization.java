package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.Entity;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagString;
import net.minecraft.TileEntity;
import net.minecraft.World;
import net.minecraft.core.Registry;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE;
import static net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;

/** Only the envelope of a saved entity owns its id. Leave the payload to the game or mod. */
public final class EntityTypeSerialization {
    private EntityTypeSerialization() {}

    public static String name(Entity entity) {
        var type = Highway.getEntityType(entity.getClass()).orElseThrow(() ->
                new MissingRegistryEntryException("Unbound entity " + entity.getClass().getName()));
        return type.key().identifier().toString();
    }

    public static String name(TileEntity tile) {
        var type = Highway.getBlockEntityType(tile.getClass()).orElseThrow(() ->
                new MissingRegistryEntryException("Unbound block entity " + tile.getClass().getName()));
        return type.key().identifier().toString();
    }

    private static <T> T resolve(Registry<T> registry, NBTTagCompound tag) {
        if (!(tag.getTag("id") instanceof NBTTagString id)) {
            throw new RegistrySerializationException("Missing or invalid " + registry.key().identifier() + " id");
        }
        return RegistrySerialization.resolve(registry, id.data);
    }

    /** Check the full chain before Anvil attaches any of the chunk's entities to the world. */
    public static void validateEntity(NBTTagCompound tag) {
        while (true) {
            resolve(ENTITY_TYPE, tag);
            if (!tag.hasKey("Riding")) return;
            if (!(tag.getTag("Riding") instanceof NBTTagCompound mount)) {
                throw new RegistrySerializationException("Expected a compound Riding tag");
            }
            tag = mount;
        }
    }

    public static void validateBlockEntity(NBTTagCompound tag) {
        resolve(BLOCK_ENTITY_TYPE, tag);
    }

    public static Entity load(NBTTagCompound tag, World world) {
        var type = resolve(ENTITY_TYPE, tag);
        try {
            var entity = type.create(world);
            if (entity.getType() != type) throw new RegistrySerializationException("Wrong factory for " + type.key());
            entity.readFromNBT(tag);
            return entity;
        } catch (RegistrySerializationException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            throw new RegistrySerializationException("Cannot load " + type.key().identifier(), failure);
        }
    }

    public static TileEntity load(NBTTagCompound tag) {
        var type = resolve(BLOCK_ENTITY_TYPE, tag);
        try {
            var tile = type.create();
            if (tile.getType() != type) throw new RegistrySerializationException("Wrong factory for " + type.key());
            tile.readFromNBT(tag);
            return tile;
        } catch (RegistrySerializationException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            throw new RegistrySerializationException("Cannot load " + type.key().identifier(), failure);
        }
    }
}
