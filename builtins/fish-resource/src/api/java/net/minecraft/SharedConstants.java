package net.minecraft;

public class SharedConstants {
    private static volatile WorldVersion CURRENT_VERSION;
    public static final int RESOURCE_PACK_FORMAT_MAJOR = 104;
    public static final int RESOURCE_PACK_FORMAT_MINOR = 0;
    public static final int DATA_PACK_FORMAT_MAJOR = 129;
    public static final int DATA_PACK_FORMAT_MINOR = 0;
    public static final boolean DEBUG_ENABLED = booleanProperty(prefixDebugFlagName("ENABLED"));
    private static final boolean DEBUG_PRINT_PROPERTIES = booleanProperty(prefixDebugFlagName("PRINT_PROPERTIES"));
    public static final boolean DEBUG_OPEN_INCOMPATIBLE_WORLDS = debugFlag("OPEN_INCOMPATIBLE_WORLDS");

    public static final boolean DEBUG_VALIDATE_RESOURCE_PATH_CASE = debugFlag("VALIDATE_RESOURCE_PATH_CASE");

    public static int getProtocolVersion() {
        return 78;
    }

    public static synchronized void tryDetectVersion() {
        if (CURRENT_VERSION == null) CURRENT_VERSION = DetectedVersion.tryDetectVersion();
    }

    private static String prefixDebugFlagName(String name) {
        return "MC_DEBUG_" + name;
    }

    private static boolean booleanProperty(String name) {
        String value = System.getProperty(name);
        return value != null && (value.isEmpty() || Boolean.parseBoolean(value));
    }

    private static boolean debugFlag(String name) {
        if (!DEBUG_ENABLED) {
            return false;
        }

        String prefixedName = prefixDebugFlagName(name);
        if (DEBUG_PRINT_PROPERTIES) {
            System.out.println("Debug property available: " + prefixedName + ": bool");
        }

        return booleanProperty(prefixedName);
    }

    public static synchronized void setVersion(WorldVersion version) {
        if (CURRENT_VERSION == null) {
            CURRENT_VERSION = version;
        } else if (version != CURRENT_VERSION) {
            throw new IllegalStateException("Cannot override the current game version!");
        }
    }

    public static WorldVersion getCurrentVersion() {
        if (CURRENT_VERSION == null) {
            throw new IllegalStateException("Game version not set");
        } else {
            return CURRENT_VERSION;
        }
    }
}
