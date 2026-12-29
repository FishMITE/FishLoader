package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

import net.minecraft.world.level.gameevent.GameEvent;
@Mixin(ItemBow.class)
public abstract class ArrowSignal {
    @Redirect(method="onPlayerStoppedUsing",at=@At(value="INVOKE",target="Lnet/minecraft/World;spawnEntityInWorld(Lnet/minecraft/Entity;)Z"))
    private boolean fish$shoot(World world,Entity arrow,ItemStack bow,World level,EntityPlayer p,int time) {
        boolean ok = world.spawnEntityInWorld(arrow);
        if (ok) {
            GameEvent.PROJECTILE_SHOOT.emit(p);
            var cooldown = bow.get(net.minecraft.core.component.DataComponents.USE_COOLDOWN);
            if (!world.isRemote && cooldown != null) net.minecraft.world.item.ItemCooldowns.of(p).addCooldown(bow, cooldown.ticks());
        }
        return ok;
    }
}
