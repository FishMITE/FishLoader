package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.Entity;
import net.minecraft.EntityArrow;
import net.minecraft.EntityFireball;
import net.minecraft.EntityList;
import net.minecraft.EntityLivingBase;
import net.minecraft.EntityThrowable;
import net.minecraft.Packet24MobSpawn;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.moddedmite.fishloader.builtin.highway.api.network.SpawnData;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.ThrowableAccessor;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.IntFunction;

/** Snapshot once on the tracking thread. Packet I/O never calls mod code. */
public final class SpawnPayload {
    private final int ownerId;
    private final byte[] bytes;

    private final int[] partIds;

    private SpawnPayload(int ownerId, int[] partIds, byte[] bytes) {
        this.partIds = partIds;
        this.ownerId = ownerId;
        this.bytes = bytes;
    }

    public interface Carrier {
        SpawnPayload highway$payload();
        void highway$payload(SpawnPayload payload);
    }

    public interface MobCarrier {
        byte[] highway$complexSpawn();
        void highway$complexSpawn(byte[] data);
    }

    public static final SpawnPayload EMPTY = new SpawnPayload(-1, new int[0], new byte[0]);

    private static final class BoundedOutput extends ByteArrayOutputStream {
        private final int max;
        BoundedOutput(int max) { this.max = max; }
        private void check(int add) {
            if (add > max - count) throw new IllegalArgumentException("Spawn data exceeds " + max + " bytes");
        }
        @Override public void write(int b) { check(1); super.write(b); }
        @Override public void write(byte[] b, int off, int len) { check(len); super.write(b, off, len); }
    }

    public static byte[] captureComplex(IEntityWithComplexSpawn entity) {
        return captureComplex(entity, HighwayResourceReload.currentRegistries(), ConnectionType.NEOFORGE);
    }

    static byte[] captureComplex(IEntityWithComplexSpawn entity, HolderLookup.Provider registries,
                                 ConnectionType connectionType) {
        var bounded = new BoundedOutput(IEntityWithComplexSpawn.MAX_BYTES);
        try {
            entity.writeSpawnData(new RegistryFriendlyByteBuf(
                    new DataOutputStream(bounded), Objects.requireNonNull(registries), Objects.requireNonNull(connectionType)));
        } catch (IOException ex) {
            throw new UncheckedIOException("Writing spawn data for " + entity.getClass().getName(), ex);
        }
        return bounded.toByteArray();
    }

    public static void applyComplex(IEntityWithComplexSpawn entity, byte[] bytes) {
        applyComplex(entity, bytes, HighwayResourceReload.clientRegistries(), ConnectionType.NEOFORGE);
    }

    static void applyComplex(IEntityWithComplexSpawn entity, byte[] bytes, HolderLookup.Provider registries,
                             ConnectionType connectionType) {
        var stream = new ByteArrayInputStream(bytes);
        try {
            entity.readSpawnData(new RegistryFriendlyByteBuf(
                    new DataInputStream(stream), Objects.requireNonNull(registries), Objects.requireNonNull(connectionType)));
        } catch (IOException ex) {
            throw new UncheckedIOException("Reading spawn data for " + entity.getClass().getName(), ex);
        }
        if (stream.available() != 0) {
            throw new IllegalArgumentException("Unread spawn data for " + entity.getClass().getName());
        }
    }

    public static byte[] readMobComplex(int rawType, DataInput input) throws IOException {
        int localType = RegistryConnection.ids().entityType(rawType);
        Class<?> clazz = EntityList.getClassFromID(localType);
        if (clazz == null || !IEntityWithComplexSpawn.class.isAssignableFrom(clazz)) return null;
        return readComplexBytes(input);
    }

    static byte[] readComplexBytes(DataInput input) throws IOException {
        int length = input.readUnsignedShort();
        if (length > IEntityWithComplexSpawn.MAX_BYTES) {
            throw new IOException("Oversized spawn data: " + length);
        }
        byte[] bytes = new byte[length];
        input.readFully(bytes);
        return bytes;
    }

    public static void writeComplexBytes(byte[] bytes, DataOutput output) throws IOException {
        if (bytes.length > IEntityWithComplexSpawn.MAX_BYTES) {
            throw new IOException("Oversized spawn data: " + bytes.length);
        }
        output.writeShort(bytes.length);
        output.write(bytes);
    }

    public static void applyMobComplexSpawn(Entity entity, Packet24MobSpawn packet) {
        if (!(entity instanceof IEntityWithComplexSpawn complex)) return;
        byte[] data = ((MobCarrier) packet).highway$complexSpawn();
        if (data == null) {
            throw new IllegalStateException("Missing complex spawn data for " + entity.getClass().getName());
        }
        applyComplex(complex, data);
    }

    static SpawnPayload capture(Entity entity) {
        Entity owner = entity instanceof EntityThrowable projectile ? projectile.getThrower()
                : entity instanceof EntityArrow arrow ? arrow.shootingEntity
                : entity instanceof EntityFireball fireball ? fireball.shootingEntity : null;
        int id = owner == null ? -1 : owner.entityId;
        var parts = entity.getParts();
        int count = parts == null ? 0 : parts.length;
        if (count > 255) throw new IllegalArgumentException("Too many entity parts");
        int[] ids = new int[count];
        var seen = new java.util.HashSet<Integer>();
        seen.add(entity.entityId);
        for (int i=0;i<count;i++) {
            if (parts[i] == null || !seen.add(parts[i].entityId))
                throw new IllegalArgumentException("Invalid entity part " + i);
            ids[i] = parts[i].entityId;
        }
        if (entity instanceof IEntityWithComplexSpawn complex) {
            return new SpawnPayload(id, ids, captureComplex(complex));
        }
        if (!(entity instanceof SpawnData data)) return owner == null && count == 0 ? EMPTY : new SpawnPayload(id, ids, EMPTY.bytes);
        var buffer = ByteBuffer.allocate(SpawnData.MAX_BYTES);
        data.writeSpawnData(buffer);
        return new SpawnPayload(id, ids, Arrays.copyOf(buffer.array(), buffer.position()));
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
        if (entity instanceof IEntityWithComplexSpawn complex) {
            applyComplex(complex, bytes);
            return;
        }
        var buffer = ByteBuffer.wrap(bytes).asReadOnlyBuffer();
        if (entity instanceof SpawnData data) data.readSpawnData(buffer);
        if (buffer.hasRemaining()) throw new IllegalArgumentException("Unread spawn data for " + entity.getClass().getName());
    }

    void bindParts(Entity entity) {
        var parts = entity.getParts();
        if ((parts == null ? 0 : parts.length) != partIds.length)
            throw new IllegalArgumentException("Entity part count mismatch");
        if (partIds.length == 0) return;
        var objects = new java.util.IdentityHashMap<Entity,Boolean>();
        objects.put(entity,true);
        var ids = new java.util.HashSet<Integer>();
        ids.add(entity.entityId);
        for (int i=0;i<partIds.length;i++) {
            if (parts[i] == null || objects.put(parts[i],true) != null || !ids.add(partIds[i]))
                throw new IllegalArgumentException("Invalid entity part " + i);
        }
        for (int i=0;i<partIds.length;i++) parts[i].entityId = partIds[i];
    }

    public static SpawnPayload read(DataInput input) throws IOException {
        int owner = input.readInt();
        int[] ids = new int[input.readUnsignedByte()];
        for (int i=0;i<ids.length;i++) ids[i] = input.readInt();
        int length = input.readUnsignedShort();
        if (length > SpawnData.MAX_BYTES) throw new IOException("Oversized spawn data: " + length);
        byte[] bytes = new byte[length];
        input.readFully(bytes);
        return new SpawnPayload(owner, ids, bytes);
    }

    public void write(DataOutput output) throws IOException {
        output.writeInt(ownerId);
        output.writeByte(partIds.length);
        for (int id : partIds) output.writeInt(id);
        output.writeShort(bytes.length);
        output.write(bytes);
    }

    public int size() { return 7 + 4 * partIds.length + bytes.length; }
}
