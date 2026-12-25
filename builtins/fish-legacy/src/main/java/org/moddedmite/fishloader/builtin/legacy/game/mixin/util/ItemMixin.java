package org.moddedmite.fishloader.builtin.legacy.game.mixin.util;

import net.minecraft.Item;
import net.xiaoyu233.fml.api.item.IItem;
import org.moddedmite.fishloader.builtin.legacy.game.LegacyMappings;
import org.moddedmite.fishloader.builtin.legacy.game.LegacyNamespaceBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Item.class)
public abstract class ItemMixin implements IItem {

    @Shadow protected abstract Item setTextureName(String par1Str);

    @Inject(method = "<clinit>", at = @At("HEAD"), require = 1)
    private static void highway$reserveConfiguredItems(CallbackInfo ci) {
        LegacyMappings.reserveItems();
    }

    @Override
    public Item setItemTextureName(String par1Str){
        return this.setTextureName(par1Str);
    }


    @Override
    public String getTexturePrefix() {
        return "";
    }

    @Override
    public String getNamespace() {
        return LegacyNamespaceBridge.get(this);
    }

    @Override
    public void setNamespace(String itemNamespace) {
        LegacyNamespaceBridge.set(this, itemNamespace);
    }

    @Override
    public boolean hasNamespaceSet() {
        return LegacyNamespaceBridge.isSet(this);
    }
}
