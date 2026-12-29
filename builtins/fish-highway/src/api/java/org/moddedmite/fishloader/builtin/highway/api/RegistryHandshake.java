package org.moddedmite.fishloader.builtin.highway.api;

import java.util.List;

/** The mandatory login extension is scoped to the game class loader, just like LegacyBindings. */
public final class RegistryHandshake {
    public static final String PAYLOAD = "fish-payload/1";
    public interface PayloadPeer { List<String> getSignatures(); }

    public static final int PROTOCOL = 14;
    private static final String PREFIX = "fish-highway/";
    private static final ClassValue<RegistryHandshake> GAMES = new ClassValue<>() {
        @Override protected RegistryHandshake computeValue(Class<?> type) { return new RegistryHandshake(); }
    };

    private volatile String signature;
    private List<String> supported = List.of();
    private List<String> required = List.of();

    public synchronized void maps(java.util.Set<String> available, java.util.Set<String> mandatory) {
        if (signature != null) throw new IllegalStateException("Handshake frozen");
        supported = List.copyOf(available);
        required = List.copyOf(mandatory);
    }

    public List<String> supportedMaps() { return supported; }
    public List<String> missingMaps(List<String> remote) {
        var names = new java.util.HashSet<>(remote);
        return required.stream().filter(id -> !names.contains(id)).toList();
    }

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
        return found && missingMaps(signatures).isEmpty();
    }
}
