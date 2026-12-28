package org.moddedmite.fishloader.builtin.highway.game.entity;

import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;

import net.minecraft.Entity;
import net.minecraft.core.Registry;
import net.minecraft.world.entity.EntityType;
import net.xiaoyu233.fml.reload.utils.id.IdStorage;
import net.xiaoyu233.fml.reload.utils.id.IdType;
import org.moddedmite.fishloader.builtin.highway.api.LegacyTypes;

/** Allocation can precede EntityList initialization, so never trigger its registration event here. */
public final class EntitySlots {
    private static Registry<EntityType<?>> registry;

    private EntitySlots() {}

    public static void attach(Registry<EntityType<?>> types) {
        registry = types;
    }

    static boolean reserved(int id) {
        return IdStorage.RESERVED.get(IdType.ENTITY).contains(id) || IdStorage.USED.get(IdType.ENTITY).contains(id);
    }

    public static boolean occupied(int id) {
        return id <= 200 || id > Short.MAX_VALUE || (id >= 512 && id <= 540)
                || LegacyTypes.of(Entity.class).occupied(id) || (registry != null && registry.byId(id) != null);
    }

    public static int next() {
        RegistryBootstrap.checkWritable();
        for (int id = 201; id <= Short.MAX_VALUE; id++) {
            if (!reserved(id) && !occupied(id)) {
                IdStorage.USED.get(IdType.ENTITY).add(id);
                return id;
            }
        }
        throw new IllegalStateException("No free legacy entity ID");
    }
}
