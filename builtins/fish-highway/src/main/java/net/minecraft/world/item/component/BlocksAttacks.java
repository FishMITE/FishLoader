package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.core.HolderSet;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.core.registries.Registries;

public record BlocksAttacks(int delay, List<Reduction> damageReductions, Optional<HolderSet<DamageType>> bypassedBy, float wearThreshold, float wearBase, float wearFactor, String blockSound, int disableTicks, String disabledSound) {
    public static final Codec<BlocksAttacks> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 32767).optionalFieldOf("delay", 0).forGetter(BlocksAttacks::delay),
            Reduction.CODEC.listOf(1, 64).fieldOf("damage_reductions").forGetter(BlocksAttacks::damageReductions),
            RegistryCodecs.holderSet(Registries.DAMAGE_TYPE).optionalFieldOf("bypassed_by").forGetter(BlocksAttacks::bypassedBy),
            Codec.floatRange(0, Float.MAX_VALUE).optionalFieldOf("wear_threshold", 1f).forGetter(BlocksAttacks::wearThreshold),
            Codec.FLOAT.optionalFieldOf("wear_base", 0f).forGetter(BlocksAttacks::wearBase),
            Codec.FLOAT.optionalFieldOf("wear_factor", 1f).forGetter(BlocksAttacks::wearFactor),
            Codec.string(0, 256).optionalFieldOf("block_sound", "").forGetter(BlocksAttacks::blockSound),
            Codec.intRange(0, 32767).optionalFieldOf("disable_ticks", 0).forGetter(BlocksAttacks::disableTicks),
            Codec.string(0, 256).optionalFieldOf("disabled_sound", "").forGetter(BlocksAttacks::disabledSound)
    ).apply(i, BlocksAttacks::new));

    public BlocksAttacks {
        damageReductions = List.copyOf(damageReductions);
        if (damageReductions.isEmpty() || damageReductions.size() > 64
                || blockSound.length() > 256 || disabledSound.length() > 256 || delay < 0 || delay > 32767 || disableTicks < 0 || disableTicks > 32767
                || wearThreshold < 0 || !Float.isFinite(wearThreshold)
                || !Float.isFinite(wearBase) || !Float.isFinite(wearFactor)) throw new IllegalArgumentException("Invalid block parameters");
    }
    public record Reduction(float horizontalBlockingAngle, Optional<HolderSet<DamageType>> types, float base, float factor) {
        public static final Codec<Reduction> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0,180).optionalFieldOf("horizontal_blocking_angle", 90f).forGetter(Reduction::horizontalBlockingAngle),
                RegistryCodecs.holderSet(Registries.DAMAGE_TYPE).optionalFieldOf("types").forGetter(Reduction::types),
                Codec.FLOAT.optionalFieldOf("base", 0f).forGetter(Reduction::base),
                Codec.FLOAT.optionalFieldOf("factor", 1f).forGetter(Reduction::factor)
        ).apply(i, Reduction::new));
        public Reduction {
            if (!(horizontalBlockingAngle >= 0 && horizontalBlockingAngle <= 180) || !Float.isFinite(base)
                    || !Float.isFinite(factor)) throw new IllegalArgumentException("Invalid damage reduction");
        }
    }

    public float blocked(net.minecraft.EntityPlayer player, net.minecraft.DamageSource source, float amount) {
        if (player.getItemInUseDuration() < delay || bypassedBy.filter(set -> DamageResistant.matches(set, source)).isPresent()) return 0;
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
                && (rule.types.isEmpty() || DamageResistant.matches(rule.types.get(), source)))
            total += Math.max(0, rule.base + rule.factor * amount);
        return Math.min(total, amount);
    }

    public int wear(float blocked) {
        return blocked < wearThreshold ? 0 : Math.max(0, (int)Math.floor(wearBase + blocked * wearFactor));
    }
}
