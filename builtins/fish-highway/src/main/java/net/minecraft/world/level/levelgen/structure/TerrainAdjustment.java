package net.minecraft.world.level.levelgen.structure;

import com.mojang.serialization.Codec;
import java.util.Locale;

public enum TerrainAdjustment {
    NONE("none"),
    BURY("bury"),
    BEARD_THIN("beard_thin"),
    BEARD_BOX("beard_box"),
    ENCAPSULATE("encapsulate");

    public static final Codec<TerrainAdjustment> CODEC = Codec.STRING.xmap(
            TerrainAdjustment::fromName, TerrainAdjustment::getSerializedName);

    private final String id;

    TerrainAdjustment(String id) {
        this.id = id;
    }

    public String getSerializedName() {
        return this.id;
    }

    public static TerrainAdjustment fromName(String name) {
        String normalized = name.toLowerCase(Locale.ROOT);
        for (TerrainAdjustment value : values()) {
            if (value.id.equals(normalized)) return value;
        }
        throw new IllegalArgumentException("Unsupported terrain adaptation " + name);
    }
}
