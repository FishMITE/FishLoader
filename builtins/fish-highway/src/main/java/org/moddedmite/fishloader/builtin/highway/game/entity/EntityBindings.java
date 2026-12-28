package org.moddedmite.fishloader.builtin.highway.game.entity;

import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;

import net.minecraft.Block;
import net.minecraft.Entity;
import net.minecraft.EntityList;
import net.minecraft.TileEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.moddedmite.fishloader.builtin.highway.api.LegacyTypes;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.EntityListAccessor;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.TileEntityAccessor;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;
import static net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE;
import static net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;

/** Only class-bound mod types replace the reflective R196 creation path. */
public final class EntityBindings {
    private static final Map<Class<?>, EntityType<?>> ENTITIES = new HashMap<>();
    private static final Map<Class<?>, BlockEntityType<?>> TILES = new HashMap<>();

    private static final Map<Block, BlockEntityType<?>> BY_BLOCK = new IdentityHashMap<>();

    public static void collectBindings(Map<Object, Class<?>> bindings) {
        ENTITIES.forEach((clazz, type) -> bindings.put(type, clazz));
        TILES.forEach((clazz, type) -> bindings.put(type, clazz));
    }

    private EntityBindings() {}

    public static BlockEntityType<?> blockEntity(Block block) { return BY_BLOCK.get(block); }

    static void bindBlocks(BlockEntityType<?> type) {
        for (var block : type.getValidBlocks()) {
            if (BY_BLOCK.putIfAbsent(block, type) != null) {
                throw new IllegalStateException("Duplicate block entity for " + BLOCK.getKey(block));
            }
        }
    }

    public static BlockEntityType<?> tileFactory(Class<?> clazz) { return TILES.get(clazz); }

    public static int runtimeId(EntityType<?> type) {
        if (type.implementation() == null) {
            int id = LegacyEntityBindings.id(type);
            return id >= 0 ? id : VanillaEntityBindings.runtimeId(type);
        }
        // Start after the last R196 type, skipping both registry-only entries and legacy slots.
        for (int id = 541; id <= Short.MAX_VALUE; id++) {
            if (!EntitySlots.reserved(id) && ENTITY_TYPE.byId(id) == null && EntityList.getClassFromID(id) == null) return id;
        }
        throw new IllegalStateException("No free MITE entity type ID");
    }

    public static EntityType<?> entity(Class<? extends Entity> clazz) {
        if (net.minecraft.EntityPlayer.class.isAssignableFrom(clazz)) return net.minecraft.world.entity.EntityTypes.PLAYER;
        var legacy = LegacyEntityBindings.entity(clazz);
        if (legacy != null) return legacy;
        return ENTITIES.getOrDefault(clazz, VanillaEntityBindings.entity(clazz));
    }

    public static BlockEntityType<?> blockEntity(Class<? extends TileEntity> clazz) {
        var legacy = LegacyEntityBindings.tile(clazz);
        if (legacy != null) return legacy;
        return TILES.getOrDefault(clazz, VanillaEntityBindings.blockEntity(clazz));
    }

    public static EntityType<?> factory(Class<?> clazz) { return ENTITIES.get(clazz); }

    public static EntityType<?> typeOf(Entity instance) {
        return Highway.getEntityType(instance.getClass()).orElseThrow(() ->
                new IllegalStateException("Unbound entity class " + instance.getClass().getName()));
    }

    public static BlockEntityType<?> typeOf(TileEntity instance) {
        return Highway.getBlockEntityType(instance.getClass()).orElseThrow(() ->
                new IllegalStateException("Unbound block entity class " + instance.getClass().getName()));
    }

    private static void validate(Class<?> clazz, String name, Map<String, Class<?>> names, Map<Class<?>, String> classes) {
        Objects.requireNonNull(clazz);
        if (classes.containsKey(clazz) || names.containsKey(name)) {
            throw new IllegalArgumentException("Occupied MITE mapping " + name + " for " + clazz.getName());
        }
    }

    public static void validate(EntityType<?> type) {
        validate(type.implementation(), type.key().identifier().toString(),
                EntityListAccessor.names(), EntityListAccessor.classes());
    }

    public static void validate(BlockEntityType<?> type) {
        validate(type.implementation(), type.key().identifier().toString(),
                TileEntityAccessor.names(), TileEntityAccessor.classes());
        for (var block : type.getValidBlocks()) {
            if (BLOCK.getKey(block) == null) throw new IllegalArgumentException("Unregistered block for " + type.key());
            var existing = BY_BLOCK.get(block);
            if (existing != null) {
                throw new IllegalArgumentException(BLOCK.getKey(block) + " already bound to " + existing.key());
            }
        }
    }

    public static void bind(EntityType<?> type) {
        RegistryBootstrap.checkWritable();
        if (ENTITY_TYPE.getValue(type.key()) != type) throw new IllegalStateException("Unregistered " + type.key());
        validate(type);
        EntityListAccessor.bind(type.implementation(), type.key().identifier().toString(), ENTITY_TYPE.getId(type));
        ENTITIES.put(type.implementation(), type);
        LegacyTypes.of(Entity.class).recordModern(type.implementation(), type.key().identifier());
    }

    public static void bind(BlockEntityType<?> type) {
        RegistryBootstrap.checkWritable();
        if (BLOCK_ENTITY_TYPE.getValue(type.key()) != type) throw new IllegalStateException("Unregistered " + type.key());
        validate(type);
        TileEntityAccessor.bind(type.implementation(), type.key().identifier().toString());
        TILES.put(type.implementation(), type);
        bindBlocks(type);
    }

    public static Class<?> renderClass(Object type) {
        var bindings = new IdentityHashMap<Object,Class<?>>();
        VanillaEntityBindings.collectBindings(bindings);
        LegacyEntityBindings.collectBindings(bindings);
        collectBindings(bindings);
        return Objects.requireNonNull(bindings.get(type), "Missing render class for " + type);
    }
}
