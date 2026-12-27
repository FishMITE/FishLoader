package org.moddedmite.fishloader.builtin.highway.game.network;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.network.ConfigurationTask;

final class ConfigurationQueue {
    private final Queue<ConfigurationTask> pending = new ArrayDeque<>();
    private final Set<ConfigurationTask.Type> ids = new HashSet<>();
    private ConfigurationTask current;
    private long started;

    void add(ConfigurationTask task) {
        if (!ids.add(Objects.requireNonNull(task.type())))
            throw new IllegalArgumentException("Duplicate configuration task " + task.type());
        pending.add(task);
    }

    boolean advance(long now, Consumer<CustomPacketPayload> sender) {
        if (current != null) {
            if (now - started >= 15_000_000_000L)
                throw new IllegalStateException("Configuration timed out " + current.type());
            if (current.tick()) current = null;
            else return false;
        }
        current = pending.poll();
        if (current == null) return true;
        started = now;
        var task = current;
        task.start(payload -> {
            if (current != task) throw new IllegalStateException("Expired configuration task " + task.type());
            sender.accept(payload);
        });
        return false;
    }

    void finish(ConfigurationTask.Type type) {
        if (current == null || !current.type().equals(type))
            throw new IllegalStateException("Unexpected configuration acknowledgement " + type);
        current = null;
    }

    void clear() { pending.clear(); current = null; ids.clear(); }
}
