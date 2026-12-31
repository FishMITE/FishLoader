package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Locale;

public enum EnchantmentTarget {
    ATTACKER, DAMAGING_ENTITY, VICTIM;

    public static final Codec<EnchantmentTarget> CODEC = Codec.STRING.comapFlatMap(name -> {
        for (var value : values())
            if (value.name().toLowerCase(Locale.ROOT).equals(name)) return DataResult.success(value);
        return DataResult.error(() -> "Invalid enchantment target " + name);
    }, value -> value.name().toLowerCase(Locale.ROOT));
}
