package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.Entity;
import net.minecraft.EntityArrow;
import net.minecraft.EntityFireball;
import net.minecraft.EntityLivingBase;
import net.minecraft.EntityThrowable;
import org.moddedmite.fishloader.builtin.highway.api.network.SpawnData;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.ThrowableAccessor;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.function.IntFunction;

/** Snapshot once on the tracking thread. Packet I/O never calls mod code. */
public final class SpawnPayload {
    private final int ownerId;
    private final byte[] bytes;

    private SpawnPayload(int ownerId, byte[] bytes) {
        this.ownerId = ownerId;
        this.bytes = bytes;
    }

    public interface Carrier {
        SpawnPayload highway$payload();
        void highway$payload(SpawnPayload payload);
    }

    public static final SpawnPayload EMPTY = new SpawnPayload(-1, new byte[0]);

    static SpawnPayload capture(Entity entity) {
        Entity owner = entity instanceof EntityThrowable projectile ? projectile.getThrower()
                : entity instanceof EntityArrow arrow ? arrow.shootingEntity
                : entity instanceof EntityFireball fireball ? fireball.shootingEntity : null;
        int id = owner == null ? -1 : owner.entityId;
        if (!(entity instanceof SpawnData data)) return owner == null ? EMPTY : new SpawnPayload(id, EMPTY.bytes);
        var buffer = ByteBuffer.allocate(SpawnData.MAX_BYTES);
        data.writeSpawnData(buffer);
        return new SpawnPayload(id, Arrays.copyOf(buffer.array(), buffer.position()));
    }

    void apply(Entity entity, IntFunction<Entity> lookup) {
        if (ownerId != -1) {
            var owner = lookup.apply(ownerId);
            if (entity instanceof EntityArrow arrow) arrow.shootingEntity = owner;
            else if (owner instanceof EntityLivingBase living) {
                if (entity instanceof EntityThrowable projectile) ((ThrowableAccessor) projectile).highway$setThrower(living);
                else if (entity instanceof EntityFireball fireball) fireball.shootingEntity = living;
            }
        }
        var buffer = ByteBuffer.wrap(bytes).asReadOnlyBuffer();
        if (entity instanceof SpawnData data) data.readSpawnData(buffer);
        if (buffer.hasRemaining()) throw new IllegalArgumentException("Unread spawn data for " + entity.getClass().getName());
    }

    public static SpawnPayload read(DataInput input) throws IOException {
        int owner = input.readInt();
        int length = input.readUnsignedShort();
        if (length > SpawnData.MAX_BYTES) throw new IOException("Oversized spawn data: " + length);
        byte[] bytes = new byte[length];
        input.readFully(bytes);
        return new SpawnPayload(owner, bytes);
    }

    public void write(DataOutput output) throws IOException {
        output.writeInt(ownerId);
        output.writeShort(bytes.length);
        output.write(bytes);
    }

    public int size() { return 6 + bytes.length; }
}
