package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.codec.*;

public record Weapon(int itemDamagePerAttack, float meleeDamageBonus) {
    public Weapon {
        if (itemDamagePerAttack < 0 || !Float.isFinite(meleeDamageBonus))
            throw new IllegalArgumentException("Invalid weapon properties");
    }
    public static final Codec<Weapon> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("item_damage_per_attack").forGetter(Weapon::itemDamagePerAttack),
            Codec.FLOAT.fieldOf("melee_damage_bonus").forGetter(Weapon::meleeDamageBonus)
    ).apply(i, Weapon::new));
    public static final StreamCodec<StreamCodec.IO, Weapon> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.IO_VAR_INT, Weapon::itemDamagePerAttack,
            ByteBufCodecs.INT.map(Float::intBitsToFloat, Float::floatToIntBits), Weapon::meleeDamageBonus, Weapon::new);
}
