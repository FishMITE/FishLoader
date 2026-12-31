package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.predicates.PredicateCodecs;

public record Enchantable(int value) {
    public static final Codec<Enchantable> CODEC = PredicateCodecs.record(i -> i.group(
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("value").forGetter(Enchantable::value)
    ).apply(i, Enchantable::new));

    public Enchantable {
        if (value <= 0) throw new IllegalArgumentException("Enchantability must be positive");
    }
}
