package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;

@Mixin(EntityItem.class)
public abstract class ItemLifetime {
    @Redirect(method="onUpdate",at=@At(value="INVOKE",target="Lnet/minecraft/EntityItem;isArtifact()Z",ordinal=0))
    private boolean fish$extend(EntityItem item) {
        if (item.isArtifact()) return true;
        if (item.worldObj.isRemote) return false;
        int extra = EVENT_BUS.post(new ItemExpireEvent(item,0)).getExtraLife();
        if (extra <= 0) return false;
        item.age = 6000 - Math.min(32766,extra);
        return true;
    }
}
