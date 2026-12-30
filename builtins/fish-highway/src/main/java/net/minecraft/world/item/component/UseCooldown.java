package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.resources.Identifier;

public record UseCooldown(int ticks, Optional<Identifier> cooldownGroup) {
    public static final Codec<UseCooldown> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("ticks").forGetter(UseCooldown::ticks),
            Identifier.CODEC.optionalFieldOf("cooldown_group").forGetter(UseCooldown::cooldownGroup)
    ).apply(i, UseCooldown::new));

    public UseCooldown {
        if (ticks < 1) throw new IllegalArgumentException("Cooldown must be positive");
        Objects.requireNonNull(cooldownGroup);
    }
    public UseCooldown(int ticks) { this(ticks, Optional.empty()); }

    public void apply(net.minecraft.ItemStack stack, net.minecraft.EntityPlayer player) {
        var tracker = net.minecraft.world.item.ItemCooldowns.of(player);
        tracker.addCooldown(cooldownGroup.orElseGet(() ->
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getResourceKeyOrThrow(stack.getItem()).identifier()), ticks);
    }
}
