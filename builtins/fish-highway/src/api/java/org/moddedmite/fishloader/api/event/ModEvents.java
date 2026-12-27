package org.moddedmite.fishloader.api.event;

import java.util.*;
import java.util.function.Supplier;
import net.neoforged.bus.api.*;
import net.neoforged.fml.event.IModBusEvent;

/** One bus per mod in loader registration order. Setup runs on the initialization thread. */
public final class ModEvents {
    private static final Map<String,IEventBus> BUSES = new LinkedHashMap<>();
    private ModEvents() {}

    public static IEventBus createBus() {
        return BusBuilder.builder().markerType(IModBusEvent.class).checkTypesOnDispatch().build();
    }

    public static void initialize(List<String> ids) {
        if (!BUSES.isEmpty()) throw new IllegalStateException("Mod buses already initialized");
        for (String id : ids) BUSES.put(id, createBus());
    }

    public static String owner(IEventBus bus) {
        for (var entry : BUSES.entrySet()) if (entry.getValue() == bus) return entry.getKey();
        throw new IllegalArgumentException("Expected an active mod bus");
    }

    public static boolean isActive(IEventBus bus) {
        return BUSES.containsValue(bus);
    }

    public static net.neoforged.fml.ModContainer container(String id) {
        return new net.neoforged.fml.ModContainer(id);
    }

    public static IEventBus get(String id) {
        return Objects.requireNonNull(BUSES.get(id), "No active event bus for " + id);
    }

    public static <T extends Event & IModBusEvent> void broadcast(Supplier<T> factory) {
        broadcastWithOwner(id -> factory.get());
    }

    public static <T extends Event & IModBusEvent> void broadcastWithOwner(java.util.function.Function<String, T> factory) {
        BUSES.forEach((id, bus) -> {
            try {
                bus.post(factory.apply(id));
            } catch (RuntimeException ex) {
                throw new IllegalStateException("Event failed for " + id, ex);
            }
        });
    }
}
