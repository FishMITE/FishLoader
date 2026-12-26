package org.moddedmite.fishloader.builtin.highway.game;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RuntimeIdAllocatorTest {
    @Test
    void rejectsInvalidNumericConstructorsBeforeArrayAccess() {
        for (int slot : new int[]{-1, 0, 4096, 31999}) {
            assertThrows(IllegalArgumentException.class, () -> ConstructionContext.checkBlockWrite(slot));
        }
        for (int argument : new int[]{-257, 32000 - 256, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> ConstructionContext.checkItemWrite(argument));
        }
        assertDoesNotThrow(() -> ConstructionContext.checkItemWrite(-256));
        assertDoesNotThrow(() -> ConstructionContext.checkItemWrite(31999 - 256));
    }

    @Test
    void skipsEitherOccupiedArrayForPairsAndKeepsItemsSeparate() {
        var allocator = new RuntimeIdAllocator(id -> id == 256, id -> id == 257 || id == 4096);
        assertEquals(258, allocator.reserveBlock());
        assertEquals(4097, allocator.reserveItem());
        assertEquals(259, allocator.reserveBlock());
        assertEquals(4098, allocator.reserveItem());
        assertEquals(2, allocator.reservations().cardinality());
        assertEquals(2, allocator.blockReservations().cardinality());
    }

    @Test
    void separatesFormsWhenOnlyOccupiedItemSlotsRemain() {
        var allocator = new RuntimeIdAllocator(id -> id != 300, id -> id < 4096);
        assertEquals(300, allocator.reserveBlock());
        assertEquals(4096, allocator.reserveForm(300));
        assertEquals(4097, allocator.reserveItem());
        assertThrows(IllegalStateException.class, allocator::reserveBlock);
    }

    @Test
    void keepsBlockLimitAndCrossesSignedShortBoundary() {
        var allocator = new RuntimeIdAllocator(id -> id != 4095, id -> id >= 4096 && id < 32767);
        assertEquals(4095, allocator.reserveBlock());
        assertThrows(IllegalStateException.class, allocator::reserveBlock);
        assertEquals(32767, allocator.reserveItem());
        assertEquals(32768, allocator.reserveItem());
        assertEquals(RuntimeSlots.ITEM_LIMIT, RuntimeSlots.grow(1_800_000_000, 1_900_000_000, RuntimeSlots.ITEM_LIMIT));
    }

    @Test
    void consumesEachConstructorOnceAndClearsOnFailure() {
        var context = new ConstructionContext(Identifier.parse("test:pair"), 321, true);
        context.construct(() -> {
            assertThrows(IllegalStateException.class, ConstructionContext::takeItemId);
            assertEquals(321, ConstructionContext.takeBlockId());
            assertThrows(IllegalStateException.class, ConstructionContext::takeBlockId);
            assertThrows(IllegalStateException.class, () -> ConstructionContext.checkBlockWrite(322));
            ConstructionContext.checkBlockWrite(321);
            context.expectBlockItem();
            ConstructionContext.checkItemWrite(321 - 256);
            assertThrows(IllegalStateException.class, () -> ConstructionContext.checkItemWrite(321 - 256));
            return true;
        });
        var incomplete = new ConstructionContext(Identifier.parse("test:item"), 4096, false);
        assertThrows(IllegalStateException.class, () -> incomplete.construct(() -> {
            assertEquals(3840, ConstructionContext.takeItemId());
            return true;
        }));
        assertDoesNotThrow(ConstructionContext::checkRegistryMutation);
        assertThrows(IllegalStateException.class, ConstructionContext::takeItemId);
    }
}
