package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.Packet23VehicleSpawn;
import net.minecraft.SpatialScaler;
import net.minecraft.World;
import net.minecraft.core.registries.BuiltInRegistries;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;

import java.util.function.IntFunction;

/** Packet23 category 127 uses its positive data word for the negotiated type, never an owner ID. */
public final class EntitySpawn {
    public static final int CATEGORY = 127;

    private EntitySpawn() {}

    public static boolean handles(Entity entity) {
        return handles(entity.getClass());
    }

    static boolean handles(Class<?> clazz) {
        return !EntityLivingBase.class.isAssignableFrom(clazz) && EntityBindings.factory(clazz) != null;
    }

    public static Packet23VehicleSpawn packet(Entity entity) {
        int id = BuiltInRegistries.ENTITY_TYPE.getId(EntityBindings.typeOf(entity));
        var packet = new Packet23VehicleSpawn(entity, CATEGORY, id);
        ((SpawnPayload.Carrier) packet).highway$payload(SpawnPayload.capture(entity));
        return packet;
    }

    public static Entity create(Packet23VehicleSpawn packet, World world) {
        return create(packet, world, id -> world.getEntityByID(id));
    }

    public static Entity create(Packet23VehicleSpawn packet, World world, IntFunction<Entity> lookup) {
        var type = BuiltInRegistries.ENTITY_TYPE.get(packet.throwerEntityId).map(net.minecraft.core.Holder::value).orElse(null);
        if (packet.type != CATEGORY || packet.position_set_using_unscaled_integers || type == null
                || type.implementation() == null || EntityLivingBase.class.isAssignableFrom(type.implementation())
                || EntityBindings.factory(type.implementation()) != type) {
            throw new IllegalArgumentException("Invalid Highway spawn type " + packet.throwerEntityId);
        }
        var entity = type.create(world);
        entity.entityId = packet.entityId;
        entity.setPositionAndRotation(SpatialScaler.getPosX(packet.scaled_pos_x),
                SpatialScaler.getPosY(packet.scaled_pos_y), SpatialScaler.getPosZ(packet.scaled_pos_z),
                SpatialScaler.getRotation(packet.scaled_yaw), SpatialScaler.getRotation(packet.scaled_pitch));
        entity.setVelocity(packet.approx_motion_x, packet.approx_motion_y, packet.approx_motion_z);
        var payload = ((SpawnPayload.Carrier) packet).highway$payload();
        payload.apply(entity, lookup);
        payload.bindParts(entity);
        return entity;
    }
}
