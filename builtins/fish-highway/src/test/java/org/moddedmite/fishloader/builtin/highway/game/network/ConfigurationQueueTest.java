package org.moddedmite.fishloader.builtin.highway.game.network;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.network.ConfigurationTask;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConfigurationQueueTest {
    private final ConfigurationQueue queue = new ConfigurationQueue();
    private final List<String> starts = new ArrayList<>();

    private ConfigurationTask task(String name) {
        return new ConfigurationTask() {
            public Type type() { return new Type(name); }
            public void start(Consumer<CustomPacketPayload> sender) { starts.add(name); }
        };
    }

    @Test void sequencedAcknowledgements() {
        var first = task("first");
        var second = task("second");
        queue.add(first);
        queue.add(second);
        assertThrows(IllegalArgumentException.class, () -> queue.add(task("first")));
        assertFalse(queue.advance(0, msg -> fail()));
        assertFalse(queue.advance(1, msg -> fail()));
        assertEquals(List.of("first"), starts);
        assertThrows(IllegalStateException.class, () -> queue.finish(second.type()));
        queue.finish(first.type());
        assertThrows(IllegalStateException.class, () -> queue.finish(first.type()));
        assertFalse(queue.advance(2, msg -> fail()));
        assertEquals(List.of("first", "second"), starts);
        queue.finish(second.type());
        assertTrue(queue.advance(3, msg -> fail()));
    }

    @Test void timeoutAndDisconnect() {
        var first = task("first");
        queue.add(first);
        assertFalse(queue.advance(0, msg -> fail()));
        assertThrows(IllegalStateException.class, () -> queue.advance(15_000_000_000L, msg -> fail()));
        queue.clear();
        assertThrows(IllegalStateException.class, () -> queue.finish(first.type()));
    }
}
