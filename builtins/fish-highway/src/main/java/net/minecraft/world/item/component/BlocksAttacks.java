package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.predicates.PredicateCodecs;
import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;

public record BlocksAttacks(float blockDelaySeconds, float disableCooldownScale, List<DamageReduction> damageReductions,
        ItemDamageFunction itemDamage, Optional<HolderSet<DamageType>> bypassedBy,
        Optional<Holder<SoundEvent>> blockSound, Optional<Holder<SoundEvent>> disableSound) {
    public static final Codec<BlocksAttacks> CODEC = PredicateCodecs.record(i -> i.group(
            Codec.floatRange(0, Float.MAX_VALUE).optionalFieldOf("block_delay_seconds", 0f).forGetter(BlocksAttacks::blockDelaySeconds),
            Codec.floatRange(0, Float.MAX_VALUE).optionalFieldOf("disable_cooldown_scale", 1f).forGetter(BlocksAttacks::disableCooldownScale),
            DamageReduction.CODEC.listOf(0, 64).optionalFieldOf("damage_reductions",
                    List.of(new DamageReduction(90, Optional.empty(), 0, 1))).forGetter(BlocksAttacks::damageReductions),
            ItemDamageFunction.CODEC.optionalFieldOf("item_damage", ItemDamageFunction.DEFAULT).forGetter(BlocksAttacks::itemDamage),
            RegistryCodecs.holderSet(Registries.DAMAGE_TYPE).optionalFieldOf("bypassed_by").forGetter(BlocksAttacks::bypassedBy),
            SoundEvent.CODEC.optionalFieldOf("block_sound").forGetter(BlocksAttacks::blockSound),
            SoundEvent.CODEC.optionalFieldOf("disabled_sound").forGetter(BlocksAttacks::disableSound)
    ).apply(i, BlocksAttacks::new));

    public BlocksAttacks {
        damageReductions = List.copyOf(damageReductions);
        if (damageReductions.size() > 64 || !Float.isFinite(blockDelaySeconds) || blockDelaySeconds < 0
                || !Float.isFinite(disableCooldownScale) || disableCooldownScale < 0)
            throw new IllegalArgumentException("Invalid block parameters");
    }

    public record ItemDamageFunction(float threshold, float base, float factor) {
        public static final ItemDamageFunction DEFAULT = new ItemDamageFunction(1, 0, 1);
        public static final Codec<ItemDamageFunction> CODEC = PredicateCodecs.record(i -> i.group(
                Codec.floatRange(0, Float.MAX_VALUE).fieldOf("threshold").forGetter(ItemDamageFunction::threshold),
                Codec.FLOAT.fieldOf("base").forGetter(ItemDamageFunction::base),
                Codec.FLOAT.fieldOf("factor").forGetter(ItemDamageFunction::factor)
        ).apply(i, ItemDamageFunction::new));

        public ItemDamageFunction {
            if (threshold < 0 || !Float.isFinite(threshold) || !Float.isFinite(base) || !Float.isFinite(factor))
                throw new IllegalArgumentException("Invalid item damage");
        }
    }

    public record DamageReduction(float horizontalBlockingAngle, Optional<HolderSet<DamageType>> type, float base, float factor) {
        public static final Codec<DamageReduction> CODEC = PredicateCodecs.record(i -> i.group(
                Codec.floatRange(0,180).optionalFieldOf("horizontal_blocking_angle", 90f).forGetter(DamageReduction::horizontalBlockingAngle),
                RegistryCodecs.holderSet(Registries.DAMAGE_TYPE).optionalFieldOf("type").forGetter(DamageReduction::type),
                Codec.FLOAT.fieldOf("base").forGetter(DamageReduction::base),
                Codec.FLOAT.fieldOf("factor").forGetter(DamageReduction::factor)
        ).apply(i, DamageReduction::new));
        public DamageReduction {
            if (!(horizontalBlockingAngle >= 0 && horizontalBlockingAngle <= 180) || !Float.isFinite(base)
                    || !Float.isFinite(factor)) throw new IllegalArgumentException("Invalid damage reduction");
        }
    }

    public float blocked(net.minecraft.EntityPlayer player, net.minecraft.DamageSource source, float amount) {
        if (player.getItemInUseDuration() < Math.round(blockDelaySeconds * 20) || bypassedBy.filter(set -> DamageResistant.matches(set, source)).isPresent()) return 0;
        var attacker = source.getImmediateEntity();
        double angle = 180;
        if (attacker != null) {
            double x = attacker.posX - player.posX, z = attacker.posZ - player.posZ;
            double yaw = Math.toRadians(player.rotationYaw);
            if (x != 0 || z != 0) angle = Math.toDegrees(Math.acos(Math.clamp(
                    (z * Math.cos(yaw) - x * Math.sin(yaw)) / Math.hypot(x,z), -1d, 1d)));
        }
        float total = 0;
        for (var rule : damageReductions) if (angle <= rule.horizontalBlockingAngle
                && (rule.type.isEmpty() || DamageResistant.matches(rule.type.get(), source)))
            total += Math.max(0, rule.base + rule.factor * amount);
        return Math.min(total, amount);
    }

    public int wear(float blocked) {
        return blocked < itemDamage.threshold ? 0 : Math.max(0, (int)Math.floor(itemDamage.base + blocked * itemDamage.factor));
    }
}
