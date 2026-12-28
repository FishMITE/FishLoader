package net.minecraft.world.clock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryFixedCodec;

public record WorldClock() {
    public static final Codec<Holder<WorldClock>> CODEC = RegistryFixedCodec.create(Registries.WORLD_CLOCK);
    public static final Codec<WorldClock> DIRECT_CODEC = MapCodec.<WorldClock>unit(WorldClock::new).codec();
}
