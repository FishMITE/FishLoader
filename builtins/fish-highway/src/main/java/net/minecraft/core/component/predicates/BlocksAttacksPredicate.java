package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record BlocksAttacksPredicate(Ints delay,
        Optional<CollectionPredicate<DamageReductionPredicate>> damageReductions,
        Optional<CollectionPredicate<String>> bypassedBy,
        Doubles wearThreshold,
        Doubles wearBase,
        Doubles wearFactor,
        Optional<String> blockSound,
        Ints disableTicks, Optional<String> disabledSound) implements SingleComponentItemPredicate<BlocksAttacks> {
    public static final Codec<BlocksAttacksPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            Ints.CODEC.optionalFieldOf("delay", Ints.ANY).forGetter(BlocksAttacksPredicate::delay),
            CollectionPredicate.codec(DamageReductionPredicate.CODEC).optionalFieldOf("damage_reductions").forGetter(BlocksAttacksPredicate::damageReductions),
            CollectionPredicate.codec(Codec.STRING).optionalFieldOf("bypassed_by").forGetter(BlocksAttacksPredicate::bypassedBy),
            Doubles.CODEC.optionalFieldOf("wear_threshold", Doubles.ANY).forGetter(BlocksAttacksPredicate::wearThreshold),
            Doubles.CODEC.optionalFieldOf("wear_base", Doubles.ANY).forGetter(BlocksAttacksPredicate::wearBase),
            Doubles.CODEC.optionalFieldOf("wear_factor", Doubles.ANY).forGetter(BlocksAttacksPredicate::wearFactor),
            Codec.STRING.optionalFieldOf("block_sound").forGetter(BlocksAttacksPredicate::blockSound),
            Ints.CODEC.optionalFieldOf("disable_ticks", Ints.ANY).forGetter(BlocksAttacksPredicate::disableTicks),
            Codec.STRING.optionalFieldOf("disabled_sound").forGetter(BlocksAttacksPredicate::disabledSound)
    ).apply(i, BlocksAttacksPredicate::new)));

    @Override public DataComponentType<BlocksAttacks> componentType() { return DataComponents.BLOCKS_ATTACKS; }

    public boolean matches(BlocksAttacks value) {
        return delay.matches(value.delay())
                && (damageReductions.isEmpty() || damageReductions.get().test(value.damageReductions(), DamageReductionPredicate::matches))
                && (bypassedBy.isEmpty() || bypassedBy.get().test(value.bypassedBy().orElse(net.minecraft.core.HolderSet.empty()).stream().map(h -> h.unwrapKey().orElseThrow().identifier().toString()).toList(), Objects::equals))
                && wearThreshold.matches(value.wearThreshold())
                && wearBase.matches(value.wearBase())
                && wearFactor.matches(value.wearFactor())
                && (blockSound.isEmpty() || blockSound.get().equals(value.blockSound()))
                && disableTicks.matches(value.disableTicks())
                && (disabledSound.isEmpty() || disabledSound.get().equals(value.disabledSound()));
    }
}
