package net.minecraft.network.syncher;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.DataWatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EntityDataSerializersTest {
    @Test void newEntityDataSerializersRoundTripAndValidate() throws IOException {
        var watcher = new DataWatcher();

        // LONG
        watcher.addObject(0, EntityDataSerializers.LONG.encode(Long.MIN_VALUE));
        assertEquals(Long.MIN_VALUE, EntityDataSerializers.LONG.read(watcher, 0));
        watcher.updateObject(0, EntityDataSerializers.LONG.encode(9876543210123L));
        assertEquals(9876543210123L, EntityDataSerializers.LONG.read(watcher, 0));

        // BLOCK_POS (incl. negative coordinates and wire round-trip via ChunkCoordinates)
        var negPos = new BlockPos(-123, -64, 4567);
        watcher.addObject(1, EntityDataSerializers.BLOCK_POS.encode(negPos));
        assertEquals(negPos, EntityDataSerializers.BLOCK_POS.read(watcher, 1));

        // OPTIONAL_BLOCK_POS
        watcher.addObject(2, EntityDataSerializers.OPTIONAL_BLOCK_POS.encode(Optional.empty()));
        assertEquals(Optional.empty(), EntityDataSerializers.OPTIONAL_BLOCK_POS.read(watcher, 2));
        watcher.updateObject(2, EntityDataSerializers.OPTIONAL_BLOCK_POS.encode(Optional.of(negPos)));
        assertEquals(Optional.of(negPos), EntityDataSerializers.OPTIONAL_BLOCK_POS.read(watcher, 2));

        // DIRECTION (all 6)
        watcher.addObject(3, EntityDataSerializers.DIRECTION.encode(Direction.DOWN));
        for (Direction dir : Direction.values()) {
            watcher.updateObject(3, EntityDataSerializers.DIRECTION.encode(dir));
            assertEquals(dir, EntityDataSerializers.DIRECTION.read(watcher, 3));
        }

        // OPTIONAL_UNSIGNED_INT
        watcher.addObject(4, EntityDataSerializers.OPTIONAL_UNSIGNED_INT.encode(OptionalInt.empty()));
        assertEquals(OptionalInt.empty(), EntityDataSerializers.OPTIONAL_UNSIGNED_INT.read(watcher, 4));
        watcher.updateObject(4, EntityDataSerializers.OPTIONAL_UNSIGNED_INT.encode(OptionalInt.of(0)));
        assertEquals(OptionalInt.of(0), EntityDataSerializers.OPTIONAL_UNSIGNED_INT.read(watcher, 4));
        watcher.updateObject(4, EntityDataSerializers.OPTIONAL_UNSIGNED_INT.encode(OptionalInt.of(42)));
        assertEquals(OptionalInt.of(42), EntityDataSerializers.OPTIONAL_UNSIGNED_INT.read(watcher, 4));
        assertThrows(IllegalArgumentException.class,
                () -> EntityDataSerializers.OPTIONAL_UNSIGNED_INT.encode(OptionalInt.of(-1)));
        assertThrows(IllegalArgumentException.class,
                () -> EntityDataSerializers.OPTIONAL_UNSIGNED_INT.encode(OptionalInt.of(Integer.MAX_VALUE)));

        // Non-canonical and out-of-range decode rejections
        var bad = new DataWatcher();
        bad.addObject(0, "007");
        bad.addObject(1, "1,02,3");
        bad.addObject(2, (byte) 6);
        bad.addObject(3, -1);
        assertThrows(IllegalArgumentException.class, () -> EntityDataSerializers.LONG.read(bad, 0));
        assertThrows(IllegalArgumentException.class, () -> EntityDataSerializers.OPTIONAL_BLOCK_POS.read(bad, 1));
        assertThrows(IllegalArgumentException.class, () -> EntityDataSerializers.DIRECTION.read(bad, 2));
        assertThrows(IllegalArgumentException.class, () -> EntityDataSerializers.OPTIONAL_UNSIGNED_INT.read(bad, 3));

        // DataWatcher wire round-trip (especially ChunkCoordinates for BLOCK_POS)
        var wire = new ByteArrayOutputStream();
        watcher.writeWatchableObjects(new DataOutputStream(wire));
        var readList = DataWatcher.readWatchableObjects(new DataInputStream(new ByteArrayInputStream(wire.toByteArray())));
        var copy = new DataWatcher();
        copy.addObject(0, "");
        copy.addObject(1, EntityDataSerializers.BLOCK_POS.encode(new BlockPos(0, 0, 0)));
        copy.addObject(2, "");
        copy.addObject(3, (byte) 0);
        copy.addObject(4, 0);
        copy.updateWatchedObjectsFromList(readList);
        assertEquals(9876543210123L, EntityDataSerializers.LONG.read(copy, 0));
        assertEquals(negPos, EntityDataSerializers.BLOCK_POS.read(copy, 1));
        assertEquals(Optional.of(negPos), EntityDataSerializers.OPTIONAL_BLOCK_POS.read(copy, 2));
        assertEquals(Direction.EAST, EntityDataSerializers.DIRECTION.read(copy, 3));
        assertEquals(OptionalInt.of(42), EntityDataSerializers.OPTIONAL_UNSIGNED_INT.read(copy, 4));
    }
}
