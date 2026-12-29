package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;

public record DamageResistant(List<String> types) {
    public static final Codec<DamageResistant> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.string(1, 128).listOf(1, 128).fieldOf("types").forGetter(DamageResistant::types)
    ).apply(i, DamageResistant::new));

    public DamageResistant {
        types = List.copyOf(types);
        if (types.isEmpty() || types.size() > 128 || types.stream().anyMatch(s -> s.isEmpty() || s.length() > 128))
            throw new IllegalArgumentException("Invalid damage type list");
    }
    public boolean isResistantTo(net.minecraft.DamageSource source) {
        return matches(types, source);
    }
    public static boolean matches(List<String> types, net.minecraft.DamageSource source) {
        return types.contains(source.damageType) || types.contains("*")
                || source.isFireDamage() && types.contains("#fire")
                || source.isExplosion() && types.contains("#explosion")
                || source.isProjectile() && types.contains("#projectile")
                || source.isMelee() && types.contains("#melee")
                || source.isAbsolute() && types.contains("#absolute");
    }
}
