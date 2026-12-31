package net.minecraft.server.permissions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.util.StringRepresentable;

public enum PermissionLevel implements StringRepresentable {
    ALL(0, "all"),
    MODERATORS(1, "moderators"),
    GAMEMASTERS(2, "gamemasters"),
    ADMINS(3, "admins"),
    OWNERS(4, "owners");

    private static final PermissionLevel[] LEVELS = values();
    public static final Codec<PermissionLevel> CODEC = Codec.STRING.comapFlatMap(name -> {
        for (var level : LEVELS)
            if (level.name.equals(name)) return DataResult.success(level);
        return DataResult.error(() -> "Unknown permission level: " + name);
    }, PermissionLevel::getSerializedName);
    public static final Codec<PermissionLevel> INT_CODEC = Codec.INT.xmap(PermissionLevel::byId, PermissionLevel::id);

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

    public static PermissionLevel byId(int id) {
        return LEVELS[Math.clamp(id, 0, LEVELS.length - 1)];
    }
}
