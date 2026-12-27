package net.minecraft.world.damagesource;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record DamageType(String messageId, float exhaustion) {
    public DamageType {
        if (messageId.isBlank() || messageId.length() > 256 || !Float.isFinite(exhaustion) || exhaustion < 0)
            throw new IllegalArgumentException("Invalid damage type " + messageId);
    }
    public static final Codec<DamageType> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("message_id").forGetter(DamageType::messageId),
            Codec.FLOAT.optionalFieldOf("exhaustion", 0.3F).forGetter(DamageType::exhaustion)
    ).apply(i, DamageType::new));
}
