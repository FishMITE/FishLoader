package org.moddedmite.fishloader.builtin.highway.api;

import java.util.List;

/** The mandatory login extension is scoped to the game class loader, just like LegacyBindings. */
public final class RegistryHandshake {
    public static final int PROTOCOL = 10;
    private static final String PREFIX = "fish-highway/";
    private static final ClassValue<RegistryHandshake> GAMES = new ClassValue<>() {
        @Override protected RegistryHandshake computeValue(Class<?> type) { return new RegistryHandshake(); }
    };

    private volatile String signature;

    private RegistryHandshake() {}

    public static RegistryHandshake of(Class<?> gameClass) { return GAMES.get(gameClass); }

    public synchronized void publish(String digest) {
        if (signature != null) throw new IllegalStateException("Registry handshake already initialized");
        signature = PREFIX + PROTOCOL + "/" + digest;
    }

    public String signature() {
        String value = signature;
        if (value == null) throw new IllegalStateException("Registries are not ready for login");
        return value;
    }

    public boolean accepts(List<String> signatures) {
        String expected = signature();
        boolean found = false;
        for (String value : signatures) {
            if (!value.startsWith(PREFIX)) continue;
            if (found || !expected.equals(value)) return false;
            found = true;
        }
        return found;
    }
}
