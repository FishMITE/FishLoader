package org.moddedmite.fishloader.builtin.highway.game.advancements;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;
import net.minecraft.Packet250CustomPayload;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AdvancementSyncTest {
    private static Packet250CustomPayload progressPacket(int index, int encodedCount) {
        return new Packet250CustomPayload("fish:advancements",
                ByteBuffer.allocate(8).putInt(index).putInt(encodedCount).array());
    }

    private static Packet250CustomPayload resetPacket() {
        return new Packet250CustomPayload("fish:advancements", ByteBuffer.allocate(4).putInt(-1).array());
    }

    @Test
    void suppressesHintTracksSyncLifecycle() {
        var openInventory = Identifier.parse("mite:story/open_inventory");
        var unknown = Identifier.parse("mite:story/unknown");
        var ids = List.of(openInventory);
        var entries = Map.of(openInventory, new AdvancementSync.Entry(1, true, false));
        var token = new Object();
        var catalog = new AdvancementSync.Catalog() {
            @Override public Object token() { return token; }
            @Override public List<Identifier> ids() { return ids; }
            @Override public AdvancementSync.Entry get(Identifier id) { return entries.get(id); }
        };

        var sync = new AdvancementSync(() -> catalog);

        // Before initial sync arrives, suppress known hints to prevent login/reload flicker.
        assertTrue(sync.suppressesHint(openInventory));
        assertFalse(sync.suppressesHint(unknown));
        assertFalse(sync.completed(openInventory));

        // Synced as incomplete (new player): allow the tutorial hint to show.
        assertTrue(sync.receive(progressPacket(0, 0)));
        assertFalse(sync.suppressesHint(openInventory));
        assertFalse(sync.completed(openInventory));

        // Synced as completed with toast flag: suppress and dismiss the hint, queue toast.
        assertTrue(sync.receive(progressPacket(0, 1 | Integer.MIN_VALUE)));
        assertTrue(sync.suppressesHint(openInventory));
        assertTrue(sync.completed(openInventory));
        assertEquals(openInventory, sync.pollToast());

        // Synced as revoked (count back to 0): allow the hint again.
        assertTrue(sync.receive(progressPacket(0, 0)));
        assertFalse(sync.suppressesHint(openInventory));
        assertFalse(sync.completed(openInventory));

        // After reset, suppress until the next progress batch arrives.
        assertTrue(sync.receive(resetPacket()));
        assertTrue(sync.suppressesHint(openInventory));
        assertFalse(sync.completed(openInventory));
    }
}
