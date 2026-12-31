package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.predicates.PredicateCodecs;
import net.minecraft.network.codec.*;

public record Weapon(int itemDamagePerAttack, float disableBlockingForSeconds) {
    public Weapon {
        if (itemDamagePerAttack < 0 || disableBlockingForSeconds < 0 || !Float.isFinite(disableBlockingForSeconds))
            throw new IllegalArgumentException("Invalid weapon properties");
    }
    public static final Codec<Weapon> CODEC = PredicateCodecs.record(i -> i.group(
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("item_damage_per_attack", 1).forGetter(Weapon::itemDamagePerAttack),
            Codec.floatRange(0, Float.MAX_VALUE).optionalFieldOf("disable_blocking_for_seconds", 0f).forGetter(Weapon::disableBlockingForSeconds)
    ).apply(i, Weapon::new));
    public static final StreamCodec<StreamCodec.IO, Weapon> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Weapon::itemDamagePerAttack,
            ByteBufCodecs.INT.map(Float::intBitsToFloat, Float::floatToIntBits), Weapon::disableBlockingForSeconds, Weapon::new);
}
