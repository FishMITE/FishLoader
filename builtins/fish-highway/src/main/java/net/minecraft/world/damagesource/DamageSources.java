package net.minecraft.world.damagesource;

import net.minecraft.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.ReloadableServerResources;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import java.util.*;
import static net.minecraft.world.damagesource.DamageTypes.*;

public final class DamageSources {
    private final World world;
    private DamageSources(World world) { this.world = Objects.requireNonNull(world); }
    public static DamageSources forWorld(World world) { return new DamageSources(world); }
    public Registry<DamageType> registry() {
        var lookup = world.isRemote ? HighwayResourceReload.clientRegistries()
                : ReloadableServerResources.current().getConditionContext().registries();
        return lookup.registryOrThrow(Registries.DAMAGE_TYPE);
    }

    private interface Typed { ResourceKey<DamageType> key(); }
    private static final class Environment extends DamageSource implements Typed {
        private final Holder.Reference<DamageType> type;
        Environment(Holder.Reference<DamageType> type) {
            super(type.value().messageId());
            this.type = type;
        }
        public ResourceKey<DamageType> key() { return type.unwrapKey().orElseThrow(); }
        @Override public float getHungerDamage() { return type.value().exhaustion(); }
    }
    private static final class Attack extends EntityDamageSource implements Typed {
        private final Holder.Reference<DamageType> type;
        Attack(Holder.Reference<DamageType> type, Entity direct, Entity owner) {
            super(type.value().messageId(), direct, owner);
            this.type = type;
        }
        public ResourceKey<DamageType> key() { return type.unwrapKey().orElseThrow(); }
        @Override public float getHungerDamage() { return type.value().exhaustion(); }
    }
    public DamageSource source(ResourceKey<DamageType> key) {
        return new Environment(registry().getHolderOrThrow(key));
    }
    public DamageSource source(ResourceKey<DamageType> key, Entity direct) { return source(key, direct, direct); }
    public DamageSource source(ResourceKey<DamageType> key, Entity direct, Entity owner) {
        return new Attack(registry().getHolderOrThrow(key), Objects.requireNonNull(direct), owner);
    }

    public static Optional<ResourceKey<DamageType>> identify(DamageSource source) {
        if (source instanceof Typed typed) return Optional.of(typed.key());
        if (source == DamageSource.inFire) return Optional.of(IN_FIRE);
        if (source == DamageSource.onFire) return Optional.of(ON_FIRE);
        if (source == DamageSource.lava) return Optional.of(LAVA);
        if (source == DamageSource.inWall) return Optional.of(IN_WALL);
        if (source == DamageSource.drown) return Optional.of(DROWN);
        if (source == DamageSource.reverse_drown) return Optional.of(REVERSE_DROWN);
        if (source == DamageSource.water) return Optional.of(WATER);
        if (source == DamageSource.starve) return Optional.of(STARVE);
        if (source == DamageSource.cactus) return Optional.of(CACTUS);
        if (source == DamageSource.fall) return Optional.of(FALL);
        if (source == DamageSource.outOfWorld) return Optional.of(OUT_OF_WORLD);
        if (source == DamageSource.generic) return Optional.of(GENERIC);
        if (source == DamageSource.magic) return Optional.of(MAGIC);
        if (source == DamageSource.wither) return Optional.of(WITHER);
        if (source == DamageSource.anvil) return Optional.of(ANVIL);
        if (source == DamageSource.fallingBlock) return Optional.of(FALLING_BLOCK);
        if (source == DamageSource.poison) return Optional.of(POISON);
        if (source == DamageSource.divine_lightning) return Optional.of(DIVINE_LIGHTNING);
        if (source == DamageSource.absolute) return Optional.of(ABSOLUTE);
        if (source == DamageSource.sunlight) return Optional.of(SUNLIGHT);
        if (source == DamageSource.pepsin) return Optional.of(PEPSIN);
        if (source == DamageSource.acid) return Optional.of(ACID);
        if (source == DamageSource.melt) return Optional.of(MELT);
        if (source == DamageSource.pig_nibble) return Optional.of(PIG_NIBBLE);
        return source instanceof FactorySource factory ? Optional.ofNullable(factory.fish$factoryKey()) : Optional.empty();
    }

    /** R196 factory results retain their identity even if a mod changes the death message. */
    public interface FactorySource {
        ResourceKey<DamageType> fish$factoryKey();
    }
}
