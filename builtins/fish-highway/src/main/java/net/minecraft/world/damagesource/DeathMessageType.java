package net.minecraft.world.damagesource;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.util.StringRepresentable;

public enum DeathMessageType implements StringRepresentable {
    DEFAULT("default"),
    FALL_VARIANTS("fall_variants"),
    INTENTIONAL_GAME_DESIGN("intentional_game_design");

    public static final Codec<DeathMessageType> CODEC = Codec.STRING.comapFlatMap(name -> {
        for (var value : values())
            if (value.name.equals(name)) return DataResult.success(value);
        return DataResult.error(() -> "Invalid DeathMessageType: " + name);
    }, DeathMessageType::getSerializedName);

    private final String name;
    DeathMessageType(String name) { this.name = name; }
    @Override public String getSerializedName() { return name; }
}
