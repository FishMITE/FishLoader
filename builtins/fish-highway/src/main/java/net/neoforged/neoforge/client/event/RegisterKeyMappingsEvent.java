package net.neoforged.neoforge.client.event;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.KeyBinding;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

/** Mod-bus event fired on the client during startup to register custom {@link KeyBinding}s. */
public final class RegisterKeyMappingsEvent extends Event implements IModBusEvent {
    private static final List<KeyBinding> REGISTERED = new ArrayList<>();
    private static final Set<String> DESCRIPTIONS = new HashSet<>();

    public void register(KeyBinding key) {
        Objects.requireNonNull(key, "key");
        if (key.keyDescription == null || key.keyDescription.isBlank()) {
            throw new IllegalArgumentException("KeyBinding description must not be blank");
        }
        synchronized (REGISTERED) {
            if (!DESCRIPTIONS.add(key.keyDescription)) {
                throw new IllegalArgumentException("Duplicate key mapping " + key.keyDescription);
            }
            REGISTERED.add(key);
        }
    }

    public static List<KeyBinding> registered() {
        synchronized (REGISTERED) {
            return List.copyOf(REGISTERED);
        }
    }
}
