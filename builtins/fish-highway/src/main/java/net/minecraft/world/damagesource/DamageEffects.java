package net.minecraft.world.damagesource;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.util.StringRepresentable;

public enum DamageEffects implements StringRepresentable {
    HURT("hurt"),
    THORNS("thorns"),
    DROWNING("drowning"),
    BURNING("burning"),
    POKING("poking"),
    FREEZING("freezing");

    public static final Codec<DamageEffects> CODEC = Codec.STRING.comapFlatMap(name -> {
        for (var value : values())
            if (value.name.equals(name)) return DataResult.success(value);
        return DataResult.error(() -> "Invalid DamageEffects: " + name);
    }, DamageEffects::getSerializedName);

    private final String name;
    DamageEffects(String name) { this.name = name; }
    @Override public String getSerializedName() { return name; }
}
