package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.predicates.PredicateCodecs;
import java.util.*;
import net.minecraft.resources.Identifier;

public record UseCooldown(float seconds, Optional<Identifier> cooldownGroup) {
    public static final Codec<UseCooldown> CODEC = PredicateCodecs.record(i -> i.group(
            Codec.floatRange(Float.MIN_VALUE, Float.MAX_VALUE).fieldOf("seconds").forGetter(UseCooldown::seconds),
            Identifier.CODEC.optionalFieldOf("cooldown_group").forGetter(UseCooldown::cooldownGroup)
    ).apply(i, UseCooldown::new));

    public UseCooldown {
        if (seconds <= 0 || !Float.isFinite(seconds)) throw new IllegalArgumentException("Cooldown must be positive");
        Objects.requireNonNull(cooldownGroup);
    }
    public UseCooldown(float seconds) { this(seconds, Optional.empty()); }

    public int ticks() { return (int)(seconds * 20); }

    public void apply(net.minecraft.ItemStack stack, net.minecraft.EntityPlayer player) {
        var tracker = net.minecraft.world.item.ItemCooldowns.of(player);
        tracker.addCooldown(cooldownGroup.orElseGet(() ->
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getResourceKeyOrThrow(stack.getItem()).identifier()), ticks());
    }
}
