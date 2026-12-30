package net.minecraft.server.permissions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Locale;
import net.minecraft.util.StringRepresentable;

public enum PermissionLevel implements StringRepresentable {
    EVERYONE(0, "everyone"),
    SERVER(1, "server"),
    DEV(2, "dev");

    public static final Codec<PermissionLevel> CODEC = Codec.STRING.comapFlatMap(
            name -> switch (name.toLowerCase(Locale.ROOT)) {
                case "everyone", "all" -> DataResult.success(EVERYONE);
                case "server", "moderators", "moderator", "admins", "admin", "owners", "owner" -> DataResult.success(SERVER);
                case "dev", "gamemasters", "gamemaster" -> DataResult.success(DEV);
                default -> DataResult.error(() -> "Unknown permission level: " + name);
            },
            PermissionLevel::getSerializedName
    );

    public static final Codec<PermissionLevel> INT_CODEC =
            Codec.INT.xmap(PermissionLevel::fromVanillaLevel, PermissionLevel::id);

    private final int id;
    private final String name;

    PermissionLevel(int id, String name) {
        this.id = id;
        this.name = name;
    }

    public int id() {
        return this.id;
    }

    @Override
    public String getSerializedName() {
        return this.name;
    }

    public boolean isEqualOrHigherThan(PermissionLevel other) {
        return this.id >= other.id;
    }

    public static PermissionLevel fromId(int id) {
        if (id <= 0) return EVERYONE;
        if (id == 1) return SERVER;
        return DEV;
    }

    /**
     * Maps Minecraft 26.4 / vanilla 5-tier numeric command levels onto MITE's 3 tiers:
     * 0 (ALL) -> EVERYONE; 1 (MODERATORS), 3 (ADMINS), 4 (OWNERS) -> SERVER; 2 (GAMEMASTERS) -> DEV.
     */
    public static PermissionLevel fromVanillaLevel(int level) {
        if (level <= 0) return EVERYONE;
        if (level == 2) return DEV;
        return SERVER;
    }
}
