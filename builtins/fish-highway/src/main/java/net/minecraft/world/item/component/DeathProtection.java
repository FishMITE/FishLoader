package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;

public record DeathProtection(List<ConsumeEffect> deathEffects) {
    public static final Codec<DeathProtection> CODEC = RecordCodecBuilder.create(i -> i.group(
            ConsumeEffect.CODEC.listOf(0, 64).optionalFieldOf("death_effects", List.of()).forGetter(DeathProtection::deathEffects)
    ).apply(i, DeathProtection::new));

    public DeathProtection {
        deathEffects = List.copyOf(deathEffects);
        if (deathEffects.size() > 64) throw new IllegalArgumentException("Too many death effects");
    }

    public static DeathProtection consume(net.minecraft.EntityLivingBase target, net.minecraft.DamageSource source) {
        var held = target.getHeldItemStack();
        if (held == null || held.stackSize <= 0 || source.isAbsolute() || source.canHarmInCreative() || target.worldObj.isRemote) return null;
        var protection = held.get(net.minecraft.core.component.DataComponents.DEATH_PROTECTION);
        if (protection == null) return null;
        if (--held.stackSize == 0) target.setHeldItemStack(null);
        return protection;
    }
}
