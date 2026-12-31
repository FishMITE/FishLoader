package net.minecraft.core.component.predicates;

import net.minecraft.world.item.alchemy.PotionContents;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.*;
import net.minecraft.advancements.predicates.entity.*;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record PotionsPredicate(Optional<HolderSet<Potion>> potions, Optional<CollectionPredicate<MobEffectsPredicate>> effects)
        implements SingleComponentItemPredicate<PotionContents> {
    public static final Codec<PotionsPredicate> CODEC = PredicateCodecs.record(i -> i.group(
            RegistryCodecs.holderSet(Registries.POTION).optionalFieldOf("potions").forGetter(PotionsPredicate::potions),
            CollectionPredicate.codec(MobEffectsPredicate.CODEC).optionalFieldOf("effects").forGetter(PotionsPredicate::effects)
    ).apply(i, PotionsPredicate::new));

    public static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, PotionsPredicate> STREAM_CODEC =
            net.minecraft.network.codec.ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public static PotionsPredicate ofPotions(HolderSet<Potion> potions) {
        return new PotionsPredicate(Optional.of(potions), Optional.empty());
    }

    public static PotionsPredicate ofPotion(net.minecraft.core.Holder<Potion> potion) {
        return ofPotions(HolderSet.direct(potion));
    }

    @Override public DataComponentType<PotionContents> componentType() { return DataComponents.POTION_CONTENTS; }

    public boolean matches(PotionContents value) {
        if (potions.isPresent() && value.potion().filter(potions.get()::contains).isEmpty()) return false;
        if (effects.isEmpty()) return true;
        var all = new ArrayList<net.minecraft.world.effect.MobEffectInstance>();
        value.getAllEffects().forEach(all::add);
        return effects.get().test(all, (predicate, effect) -> predicate.effectMap().entrySet().stream().allMatch(entry -> {
            var test = entry.getValue();
            return entry.getKey().equals(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value())) && test.amplifier().matches(effect.getAmplifier())
                    && test.duration().matches(effect.getDuration()) && test.ambient().orElse(effect.isAmbient()) == effect.isAmbient()
                    && test.visible().orElse(effect.isVisible()) == effect.isVisible();
        }));
    }
}
