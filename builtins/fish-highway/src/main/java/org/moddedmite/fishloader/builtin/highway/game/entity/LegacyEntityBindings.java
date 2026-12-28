package org.moddedmite.fishloader.builtin.highway.game.entity;

import org.moddedmite.fishloader.builtin.highway.game.Highway;

import net.minecraft.Entity;
import net.minecraft.TileEntity;
import net.minecraft.World;
import net.minecraft.core.Registry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.moddedmite.fishloader.builtin.highway.api.LegacyTypes;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.EntityListAccessor;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.TileEntityAccessor;

import java.util.HashMap;
import java.util.Map;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE;
import static net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;

/** Legacy events own the MITE maps. Import their definitions without adding a second game entry. */
public final class LegacyEntityBindings {
    private static final Map<EntityType<?>, Integer> IDS = new HashMap<>();
    private static final Map<Class<?>, EntityType<?>> ENTITIES = new HashMap<>();
    private static final Map<Class<?>, BlockEntityType<?>> TILES = new HashMap<>();

    public static void collectBindings(Map<Object, Class<?>> bindings) {
        ENTITIES.forEach((clazz, type) -> bindings.put(type, clazz));
        TILES.forEach((clazz, type) -> bindings.put(type, clazz));
    }

    private LegacyEntityBindings() {}

    public static void attach() {
        LegacyTypes.of(Entity.class).attach(entry -> {
            var clazz = entry.implementation().asSubclass(Entity.class);
            var key = Highway.entityTypeKey(entry.key());
            var type = EntityType.Builder.of((self, world) -> construct(clazz, world), MobCategory.MISC).build(key);
            IDS.put(type, entry.id());
            try {
                Registry.register(ENTITY_TYPE, key, type);
            } catch (RuntimeException | Error failure) {
                IDS.remove(type);
                throw failure;
            }
            ENTITIES.put(clazz, type);
        });
        LegacyTypes.of(TileEntity.class).attach(entry -> {
            var clazz = entry.implementation().asSubclass(TileEntity.class);
            var key = Highway.blockEntityTypeKey(entry.key());
            var type = BlockEntityType.legacy(key, () -> construct(clazz, null));
            Registry.register(BLOCK_ENTITY_TYPE, key, type);
            TILES.put(clazz, type);
        });
    }

    public static void initializeEvents() {
        // Trigger lazy class initializers before the shared registry freeze.
        EntityListAccessor.names();
        TileEntityAccessor.names();
    }

    static int id(EntityType<?> type) { return IDS.getOrDefault(type, -1); }
    static EntityType<?> entity(Class<?> clazz) { return ENTITIES.get(clazz); }
    static BlockEntityType<?> tile(Class<?> clazz) { return TILES.get(clazz); }

    private static <T> T construct(Class<T> clazz, World world) {
        try {
            return Entity.class.isAssignableFrom(clazz)
                    ? clazz.getConstructor(World.class).newInstance(world)
                    : clazz.getConstructor().newInstance();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot construct legacy type " + clazz.getName(), error);
        }
    }
}
