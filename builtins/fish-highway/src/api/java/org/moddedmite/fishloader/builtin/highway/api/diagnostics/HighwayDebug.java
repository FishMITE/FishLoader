package org.moddedmite.fishloader.builtin.highway.api.diagnostics;

/** Comma-separated diagnostics, e.g. -Dfish.debug.highway=events,registries. */
public enum HighwayDebug {
    EVENTS, CONDITIONS, REGISTRIES;

    public boolean enabled() {
        for (String category : System.getProperty("fish.debug.highway", "").split(",")) {
            String value = category.strip();
            if ("all".equalsIgnoreCase(value) || name().equalsIgnoreCase(value)) return true;
        }
        return false;
    }
}
