package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.*;
import static net.minecraft.world.damagesource.DamageTypes.*;

@Mixin(DamageSource.class)
abstract class DamageFactory implements DamageSources.FactorySource {
    @Unique private ResourceKey<DamageType> fish$type;
    public ResourceKey<DamageType> fish$factoryKey() { return fish$type; }

    @Inject(method={"causeMobDamage", "causePlayerDamage", "causeArrowDamage", "causeFireballDamage",
            "causeThrownDamage", "causeIndirectMagicDamage", "causeThornsDamage", "setExplosionSource"}, at=@At("RETURN"))
    private static void fish$identify(CallbackInfoReturnable<DamageSource> ci) {
        DamageSource source = ci.getReturnValue();
        if (source == null || source.getDamageType() == null) return;
        ((DamageFactory)(Object)source).fish$type = switch (source.getDamageType()) {
            case "mob" -> MOB_ATTACK;
            case "player" -> PLAYER_ATTACK;
            case "arrow" -> ARROW;
            case "fireball" -> FIREBALL;
            case "onFire" -> UNATTRIBUTED_FIREBALL;
            case "thrown" -> THROWN;
            case "indirectMagic" -> INDIRECT_MAGIC;
            case "thorns" -> THORNS;
            case "explosion.player" -> PLAYER_EXPLOSION;
            case "explosion" -> EXPLOSION;
            default -> null;
        };
    }
}
