package net.minecraft.world.damagesource;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.util.StringRepresentable;

public enum DamageScaling implements StringRepresentable {
    NEVER("never"),
    WHEN_CAUSED_BY_LIVING_NON_PLAYER("when_caused_by_living_non_player"),
    ALWAYS("always");

    public static final Codec<DamageScaling> CODEC = Codec.STRING.comapFlatMap(name -> {
        for (var value : values())
            if (value.name.equals(name)) return DataResult.success(value);
        return DataResult.error(() -> "Invalid DamageScaling: " + name);
    }, DamageScaling::getSerializedName);

    private final String name;
    DamageScaling(String name) { this.name = name; }
    @Override public String getSerializedName() { return name; }
}
