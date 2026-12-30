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

    // Effect 2002 has one int. Native potion IDs are non-negative shorts.
    @ModifyArg(method="onImpact", at=@At(value="INVOKE", target="Lnet/minecraft/World;playAuxSFX(IIIII)V"), index=4)
    private int highway$particles(int subtype) {
        var contents = potionType.get(DataComponents.POTION_CONTENTS);
        if (contents != null && contents.isBase(subtype)) return subtype;
        int rgb = Item.potion.getColorFromItemStack(potionType, 0);
        return Integer.MIN_VALUE | (rgb & 0xffffff) | (contents != null && contents.hasInstantEffect() ? 0x1000000 : 0);
    }
}
