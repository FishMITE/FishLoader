package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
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

    @Override public DataComponentType<PotionContents> componentType() { return DataComponents.POTION_CONTENTS; }

    public boolean matches(PotionContents value) {
        if (potions.isPresent() && value.potion().filter(potions.get()::contains).isEmpty()) return false;
        if (effects.isEmpty()) return true;
        var all = new ArrayList<StatusEffect>();
        value.potion().ifPresent(potion -> {
            var base = net.minecraft.PotionHelper.getPotionEffects(potion.value().formula(), false);
            if (base != null) for (Object effect : base) all.add(StatusEffect.of((net.minecraft.PotionEffect)effect));
        });
        all.addAll(value.customEffects());
        return effects.get().test(all, (predicate, effect) -> predicate.effectMap().entrySet().stream().allMatch(entry -> {
            var test = entry.getValue();
            return entry.getKey().equals(effect.id()) && test.amplifier().matches(effect.amplifier())
                    && test.duration().matches(effect.duration()) && test.ambient().orElse(effect.ambient()) == effect.ambient()
                    && test.visible().orElse(effect.showParticles()) == effect.showParticles();
        }));
    }
}
