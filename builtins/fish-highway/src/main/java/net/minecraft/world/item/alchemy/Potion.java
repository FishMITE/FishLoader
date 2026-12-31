package net.minecraft.world.item.alchemy;

import com.mojang.serialization.Codec;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.effect.MobEffectInstance;

public class Potion {
    public static final Codec<Holder<Potion>> CODEC = Codec.lazyInitialized(() -> BuiltInRegistries.POTION.holderByNameCodec());
    public static final StreamCodec<RegistryFriendlyByteBuf, Holder<Potion>> STREAM_CODEC = ByteBufCodecs.holderRegistry(Registries.POTION);
    private final String name;
    private final List<MobEffectInstance> effects;

    public Potion(String name, MobEffectInstance... effects) {
        this.name = name;
        this.effects = List.of(effects);
    }

    public List<MobEffectInstance> getEffects() {
        return this.effects;
    }

    public String name() {
        return this.name;
    }

    public boolean hasInstantEffects() {
        for (MobEffectInstance effect : this.effects) {
            if (effect.getEffect().value().isInstantaneous()) {
                return true;
            }
        }

        return false;
    }
}
