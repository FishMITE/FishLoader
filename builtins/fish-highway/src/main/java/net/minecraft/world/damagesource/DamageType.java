package net.minecraft.world.damagesource;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Objects;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;

public record DamageType(String msgId, DamageScaling scaling, float exhaustion,
                         DamageEffects effects, DeathMessageType deathMessageType) {
    public static final Codec<DamageType> DIRECT_CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("message_id").forGetter(DamageType::msgId),
            DamageScaling.CODEC.optionalFieldOf("scaling", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER)
                    .forGetter(DamageType::scaling),
            Codec.floatRange(0, Float.MAX_VALUE).optionalFieldOf("exhaustion", 0.0F).forGetter(DamageType::exhaustion),
            DamageEffects.CODEC.optionalFieldOf("effects", DamageEffects.HURT).forGetter(DamageType::effects),
            DeathMessageType.CODEC.optionalFieldOf("death_message_type", DeathMessageType.DEFAULT)
                    .forGetter(DamageType::deathMessageType)
    ).apply(i, DamageType::new));
    public static final Codec<Holder<DamageType>> CODEC = RegistryCodecs.holder(Registries.DAMAGE_TYPE);

    public DamageType {
        Objects.requireNonNull(scaling);
        Objects.requireNonNull(effects);
        Objects.requireNonNull(deathMessageType);
        if (msgId.isBlank() || msgId.length() > 256 || !Float.isFinite(exhaustion) || exhaustion < 0)
            throw new IllegalArgumentException("Invalid damage type " + msgId);
    }

    public DamageType(String msgId, DamageScaling scaling, float exhaustion, DamageEffects effects) {
        this(msgId, scaling, exhaustion, effects, DeathMessageType.DEFAULT);
    }

    public DamageType(String msgId, DamageScaling scaling, float exhaustion) {
        this(msgId, scaling, exhaustion, DamageEffects.HURT);
    }

    public DamageType(String msgId, float exhaustion, DamageEffects effects) {
        this(msgId, DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, exhaustion, effects);
    }

    public DamageType(String msgId, float exhaustion) {
        this(msgId, DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, exhaustion);
    }
}
