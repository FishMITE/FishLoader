package net.minecraft.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Locale;

public enum EasingType {
    CONSTANT, LINEAR;

    public static final Codec<EasingType> CODEC = Codec.STRING.comapFlatMap(name -> switch (name) {
        case "constant" -> DataResult.success(CONSTANT);
        case "linear" -> DataResult.success(LINEAR);
        default -> DataResult.error(() -> "Unsupported easing " + name);
    }, value -> value.name().toLowerCase(Locale.ROOT));

    public float apply(float alpha) { return this == CONSTANT ? 0 : alpha; }
}
