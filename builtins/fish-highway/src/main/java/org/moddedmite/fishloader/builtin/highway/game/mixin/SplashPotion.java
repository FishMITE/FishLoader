package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.component.DataComponents;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityPotion.class)
abstract class SplashPotion {
    @Shadow private ItemStack potionType;

    @Inject(method="<init>(Lnet/minecraft/World;)V", at=@At("RETURN"))
    private void highway$empty(CallbackInfo ci) {
        ((EntityPotion)(Object)this).getDataWatcher().addObjectByDataType(8, 5);
    }

    @Inject(method={"<init>(Lnet/minecraft/World;Lnet/minecraft/EntityLivingBase;Lnet/minecraft/ItemStack;)V",
            "<init>(Lnet/minecraft/World;DDDLnet/minecraft/ItemStack;)V"}, at=@At("RETURN"), require=2)
    private void highway$thrown(CallbackInfo ci) {
        ((EntityPotion)(Object)this).getDataWatcher().addObjectByDataType(8, 5);
        highway$publish();
    }

    @Inject(method={"setPotionType", "readEntityFromNBT"}, at=@At("RETURN"), require=2)
    private void highway$reloaded(CallbackInfo ci) { highway$publish(); }

    @Unique private void highway$publish() {
        if (potionType == null) return;
        potionType = potionType.copy().setStackSize(1);
        ((EntityPotion)(Object)this).getDataWatcher().updateObject(8, potionType);
    }

    // Let infinite effects pass the native minimum-duration check, then restore -1.
    @Redirect(method = "onImpact", at = @At(value = "INVOKE", target = "Lnet/minecraft/PotionEffect;getDuration()I"))
    private int highway$duration(PotionEffect effect) {
        return effect.getDuration() == -1 ? Integer.MAX_VALUE : effect.getDuration();
    }

    @Redirect(method = "onImpact", at = @At(value = "NEW", target = "(III)Lnet/minecraft/PotionEffect;"))
    private PotionEffect highway$splash(int id, int duration, int amplifier,
            @com.llamalad7.mixinextras.sugar.Local PotionEffect original) {
        var effect = net.minecraft.world.effect.MobEffectInstance.fromNative(original);
        return new net.minecraft.world.effect.MobEffectInstance(effect.getEffect(),
                effect.isInfiniteDuration() ? -1 : duration, amplifier, effect.isAmbient(), effect.isVisible(), effect.showIcon());
    }

    @Redirect(method = "onImpact", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/EntityLivingBase;addPotionEffect(Lnet/minecraft/PotionEffect;)V"))
    private void highway$apply(EntityLivingBase target, PotionEffect effect) {
        var projectile = (EntityPotion)(Object)this;
        var owner = projectile.getThrower();
        ((net.neoforged.neoforge.common.extensions.ILivingEntityExtension)target)
                .addEffect(net.minecraft.world.effect.MobEffectInstance.fromNative(effect), owner == null ? projectile : owner);
    }

    @Redirect(method = "onImpact", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Potion;affectEntity(Lnet/minecraft/EntityLivingBase;Lnet/minecraft/EntityLivingBase;ID)V"))
    private void highway$instant(Potion type, EntityLivingBase owner, EntityLivingBase target, int amplifier, double scale) {
        if (target.worldObj instanceof WorldServer level)
            net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.byId(type.id)
                    .applyInstantaneousEffect(level, (EntityPotion)(Object)this, owner, target, amplifier, scale);
    }

    // Effect 2002 has one int. Native potion IDs are non-negative shorts.
    @ModifyArg(method="onImpact", at=@At(value="INVOKE", target="Lnet/minecraft/World;playAuxSFX(IIIII)V"), index=4)
    private int highway$particles(int subtype) {
        var contents = potionType.get(DataComponents.POTION_CONTENTS);
        if (contents != null && contents.isBase(subtype)) return subtype;
        int rgb = Item.potion.getColorFromItemStack(potionType, 0);
        return Integer.MIN_VALUE | (rgb & 0xffffff) | (contents != null && contents.hasInstantEffect() ? 0x1000000 : 0);
    }
}
