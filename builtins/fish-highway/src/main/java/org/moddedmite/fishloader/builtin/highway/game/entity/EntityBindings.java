package org.moddedmite.fishloader.builtin.highway.game.entity;

import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;

import net.minecraft.Block;
import net.minecraft.Entity;
import net.minecraft.EntityLiving;
import net.minecraft.EnumCreatureType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.common.extensions.IEntityExtension;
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
    private static Thread extending;

    public static void checkExtending() {
        RegistryBootstrap.checkWritable();
        if (Thread.currentThread() != extending) {
            throw new IllegalStateException("Block entity type extension outside BlockEntityTypeAddBlocksEvent");
        }
    }

    public static void runBlockEntityExtensions(Runnable action) {
        RegistryBootstrap.checkWritable();
        if (extending != null) throw new IllegalStateException("Nested block entity type extension");
        extending = Thread.currentThread();
        try {
            action.run();
        } finally {
            extending = null;
        }
    }

    public static void addBlocks(BlockEntityType<?> type, Block... blocks) {
        checkExtending();
        Objects.requireNonNull(type, "blockEntityType");
        Objects.requireNonNull(blocks, "blocks");
        if (BLOCK_ENTITY_TYPE.getKeyOrNull(type) == null) {
            throw new IllegalArgumentException("Unregistered block entity type " + type);
        }
        for (var block : blocks) {
            Objects.requireNonNull(block, "block");
            if (BLOCK.getKeyOrNull(block) == null) {
                throw new IllegalArgumentException("Unregistered block for " + type.key());
            }
            var existing = BY_BLOCK.get(block);
            if (existing != null && existing != type) {
                throw new IllegalArgumentException(BLOCK.getKeyOrNull(block) + " already bound to " + existing.key());
            }
        }
        for (var block : blocks) {
            if (!type.isValid(block)) {
                type.highway$addValidBlock(block);
            }
            BY_BLOCK.putIfAbsent(block, type);
        }
    }

    public static void collectBindings(Map<Object, Class<?>> bindings) {
        ENTITIES.forEach((clazz, type) -> bindings.put(type, clazz));
        TILES.forEach((clazz, type) -> bindings.put(type, clazz));
    }

    private EntityBindings() {}

    public static BlockEntityType<?> blockEntity(Block block) { return BY_BLOCK.get(block); }

    static void bindBlocks(BlockEntityType<?> type) {
        for (var block : type.getValidBlocks()) {
            if (BY_BLOCK.putIfAbsent(block, type) != null) {
                throw new IllegalStateException("Duplicate block entity for " + BLOCK.getKeyOrNull(block));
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
            if (!EntitySlots.reserved(id) && ENTITY_TYPE.get(id).isEmpty() && EntityList.getClassFromID(id) == null) return id;
        }
        throw new IllegalStateException("No free MITE entity type ID");
    }

    public static MobCategory classification(Entity entity, boolean spawning) {
        var type = entity(entity.getClass());
        if (type != null && (!spawning || type != VanillaEntityBindings.entity(entity.getClass())))
            return type.getCategory();
        if (spawning) {
            if (entity instanceof net.minecraft.IMob) return MobCategory.MONSTER;
            if (EnumCreatureType.animal.getCreatureClass().isInstance(entity)) return MobCategory.CREATURE;
            if (EnumCreatureType.ambient.getCreatureClass().isInstance(entity)) return MobCategory.AMBIENT;
            if (EnumCreatureType.aquatic.getCreatureClass().isInstance(entity)) return MobCategory.WATER_CREATURE;
        }
        return MobCategory.MISC;
    }

    public static int countHostiles(Iterable<?> entities, boolean underground, boolean surface) {
        int count = 0;
        for (Object value : entities) {
            var entity = (Entity)value;
            if ((entity.getBlockPosY() < 60 ? underground : surface)
                    && ((IEntityExtension)entity).getClassification(true) == MobCategory.MONSTER) count++;
        }
        return count;
    }

    public static int countPeaceful(Iterable<?> entities, Class<?> group) {
        int count = 0;
        for (Object value : entities) {
            if (value instanceof EntityLiving living && living.isNoDespawnRequired()) continue;
            var category = ((IEntityExtension)value).getClassification(true);
            var type = category == MobCategory.CREATURE ? EnumCreatureType.animal
                    : category == MobCategory.AMBIENT ? EnumCreatureType.ambient
                    : category == MobCategory.WATER_CREATURE || category == MobCategory.WATER_AMBIENT
                    || category == MobCategory.UNDERGROUND_WATER_CREATURE || category == MobCategory.AXOLOTLS
                    ? EnumCreatureType.aquatic : null;
            if (type != null && type.getCreatureClass() == group) count++;
        }
        return count;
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
            if (BLOCK.getKeyOrNull(block) == null) throw new IllegalArgumentException("Unregistered block for " + type.key());
            var existing = BY_BLOCK.get(block);
            if (existing != null) {
                throw new IllegalArgumentException(BLOCK.getKeyOrNull(block) + " already bound to " + existing.key());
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
