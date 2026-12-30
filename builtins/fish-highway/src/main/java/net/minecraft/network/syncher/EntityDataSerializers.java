package net.minecraft.network.syncher;

import net.minecraft.ChunkCoordinates;
import net.minecraft.DataWatcher;
import net.minecraft.ItemStack;
import net.minecraft.WatchableObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.block.state.RuntimeStates;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.DataWatcherAccessor;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

public final class EntityDataSerializers {
    public static final EntityDataSerializer<Byte> BYTE =
            new EntityDataSerializer<>("byte", v -> v, DataWatcher::getWatchableObjectByte);
    public static final EntityDataSerializer<Boolean> BOOLEAN =
            new EntityDataSerializer<>("boolean", v -> (byte) (v ? 1 : 0), (w, i) -> w.getWatchableObjectByte(i) != 0);
    public static final EntityDataSerializer<Short> SHORT =
            new EntityDataSerializer<>("short", v -> v, DataWatcher::getWatchableObjectShort);
    public static final EntityDataSerializer<Integer> INT =
            new EntityDataSerializer<>("int", v -> v, DataWatcher::getWatchableObjectInt);
    public static final EntityDataSerializer<Long> LONG =
            new EntityDataSerializer<>("long", v -> Long.toString(v), (w, i) -> {
                String raw = w.getWatchableObjectString(i);
                long value = Long.parseLong(raw);
                if (!Long.toString(value).equals(raw)) {
                    throw new IllegalArgumentException("Noncanonical metadata long " + raw);
                }
                return value;
            });
    public static final EntityDataSerializer<Float> FLOAT =
            new EntityDataSerializer<>("float", v -> v, DataWatcher::getWatchableObjectFloat);
    public static final EntityDataSerializer<String> STRING =
            new EntityDataSerializer<>("string", v -> {
                if (v.length() > 64) throw new IllegalArgumentException("R196 metadata string exceeds 64 characters");
                return v;
            }, DataWatcher::getWatchableObjectString);

    public static final EntityDataSerializer<Identifier> IDENTIFIER =
            new EntityDataSerializer<>("identifier", id -> STRING.encode(id.toString()), (w, i) -> {
                String raw = w.getWatchableObjectString(i);
                Identifier id = Identifier.parse(raw);
                if (!id.toString().equals(raw)) throw new IllegalArgumentException("Noncanonical metadata identifier " + raw);
                return id;
            });

    public static final EntityDataSerializer<BlockPos> BLOCK_POS =
            new EntityDataSerializer<>("block_pos",
                    pos -> new ChunkCoordinates(pos.getX(), pos.getY(), pos.getZ()),
                    (watcher, slot) -> {
                        Object raw = rawObject(watcher, slot);
                        if (!(raw instanceof ChunkCoordinates c)) {
                            throw new IllegalArgumentException("Expected ChunkCoordinates at slot " + slot);
                        }
                        return new BlockPos(c.posX, c.posY, c.posZ);
                    });

    public static final EntityDataSerializer<Optional<BlockPos>> OPTIONAL_BLOCK_POS =
            new EntityDataSerializer<>("optional_block_pos",
                    value -> value.map(pos -> pos.getX() + "," + pos.getY() + "," + pos.getZ()).orElse(""),
                    (w, i) -> {
                        String raw = w.getWatchableObjectString(i);
                        if (raw.isEmpty()) return Optional.empty();
                        String[] parts = raw.split(",", -1);
                        if (parts.length != 3) {
                            throw new IllegalArgumentException("Invalid metadata block pos " + raw);
                        }
                        int x = parseCanonicalInt(parts[0]);
                        int y = parseCanonicalInt(parts[1]);
                        int z = parseCanonicalInt(parts[2]);
                        return Optional.of(new BlockPos(x, y, z));
                    });

    public static final EntityDataSerializer<Direction> DIRECTION =
            new EntityDataSerializer<>("direction",
                    dir -> (byte) dir.get3DDataValue(),
                    (w, i) -> {
                        int ordinal = w.getWatchableObjectByte(i);
                        Direction[] values = Direction.values();
                        if (ordinal < 0 || ordinal >= values.length) {
                            throw new IllegalArgumentException("Invalid metadata direction " + ordinal);
                        }
                        return values[ordinal];
                    });

    public static final EntityDataSerializer<OptionalInt> OPTIONAL_UNSIGNED_INT =
            new EntityDataSerializer<>("optional_unsigned_int",
                    value -> {
                        if (value.isEmpty()) return 0;
                        int raw = value.getAsInt();
                        if (raw < 0 || raw == Integer.MAX_VALUE) {
                            throw new IllegalArgumentException("Optional unsigned int out of range: " + raw);
                        }
                        return raw + 1;
                    },
                    (w, i) -> {
                        int raw = w.getWatchableObjectInt(i);
                        if (raw < 0) throw new IllegalArgumentException("Negative optional unsigned int: " + raw);
                        return raw == 0 ? OptionalInt.empty() : OptionalInt.of(raw - 1);
                    });

    public static final EntityDataSerializer<BlockState> BLOCK_STATE =
            new EntityDataSerializer<>("block_state",
                    state -> RuntimeStates.get().encode(state),
                    (watcher, slot) -> RuntimeStates.get().decode(watcher.getWatchableObjectInt(slot)));

    public static final EntityDataSerializer<ItemStack> ITEM_STACK =
            new EntityDataSerializer<>("item_stack", ItemStack::copyItemStack,
                    (w, i) -> ItemStack.copyItemStack(w.getWatchableObjectItemStack(i)));
    public static final EntityDataSerializer<Optional<UUID>> OPTIONAL_UUID =
            new EntityDataSerializer<>("optional_uuid", value -> value.map(UUID::toString).orElse(""), (w, i) -> {
                String raw = w.getWatchableObjectString(i);
                if (raw.isEmpty()) return Optional.empty();
                UUID id = UUID.fromString(raw);
                if (!id.toString().equals(raw)) throw new IllegalArgumentException("Noncanonical metadata UUID");
                return Optional.of(id);
            });

    private static int parseCanonicalInt(String raw) {
        int value = Integer.parseInt(raw);
        if (!Integer.toString(value).equals(raw)) {
            throw new IllegalArgumentException("Noncanonical metadata int " + raw);
        }
        return value;
    }

    private static Object rawObject(DataWatcher watcher, int slot) {
        if (watcher instanceof DataWatcherAccessor accessor) {
            return accessor.highway$getWatchedObject(slot).getObject();
        }
        for (Object entry : watcher.getAllWatched()) {
            WatchableObject watched = (WatchableObject) entry;
            if (watched.getDataValueId() == slot) return watched.getObject();
        }
        throw new IllegalArgumentException("Missing metadata slot " + slot);
    }

    private EntityDataSerializers() {}
}
