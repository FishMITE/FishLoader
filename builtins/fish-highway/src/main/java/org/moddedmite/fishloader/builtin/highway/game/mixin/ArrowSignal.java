package org.moddedmite.fishloader.builtin.highway.game.mixin;

import org.moddedmite.fishloader.builtin.highway.game.item.EnchantmentHooks;
import static net.minecraft.world.item.enchantment.EnchantmentEffectComponents.*;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

import net.minecraft.world.level.gameevent.GameEvent;
@Mixin(ItemBow.class)
public abstract class ArrowSignal {
    // Plan only after R196 accepts the charge, before it wears the bow or consumes any arrows.
    @Inject(method="onPlayerStoppedUsing", at=@At(value="NEW", target="net/minecraft/EntityArrow"), cancellable=true)
    private void fish$plan(ItemStack bow, World world, EntityPlayer player, int remaining, CallbackInfo ci,
            @Share("cost") LocalIntRef cost, @Share("count") LocalIntRef count) {
        // Keep secondary arrows non-recoverable and cap fan-out per release.
        int slot = player.inventory.getHotbarSlotContainArrow();
        if (!player.inCreativeMode() && slot >= 0) {
            var ammo = player.inventory.mainInventory[slot];
            cost.set(Math.min(ammo.stackSize, EnchantmentHooks.itemCount(world, bow, ammo, AMMO_USE, 1)));
        }
        count.set(Math.min(64, (int)EnchantmentHooks.projectileValue(player, bow, PROJECTILE_COUNT, 1)));
        if (count.get() == 0) {
            player.nocked_arrow = null;
            ci.cancel();
        }
    }

    @Redirect(method="onPlayerStoppedUsing", at=@At(value="INVOKE", target="Lnet/minecraft/InventoryPlayer;consumeArrow()Z"))
    private boolean fish$consume(InventoryPlayer inventory, @Share("cost") LocalIntRef cost) {
        for (int i = 0; i < cost.get(); i++) if (!inventory.consumeArrow()) return false;
        return true;
    }

    @Redirect(method="onPlayerStoppedUsing", at=@At(value="INVOKE",
            target="Lnet/minecraft/World;spawnEntityInWorld(Lnet/minecraft/Entity;)Z"))
    private boolean fish$shoot(World world, Entity projectile, ItemStack bow, World level, EntityPlayer player, int remaining,
            @Share("cost") LocalIntRef cost, @Share("count") LocalIntRef count) {
        var first = (EntityArrow)projectile;
        int shots = count.get();
        float spread = shots > 1 ? EnchantmentHooks.projectileValue(player, bow, PROJECTILE_SPREAD, 0) : 0;
        double x = first.motionX, y = first.motionY, z = first.motionZ;
        double baseDamage = first.getDamage();
        boolean spawned = false;
        for (int i = 0; i < shots; i++) {
            var arrow = first;
            if (i > 0) {
                arrow = new EntityArrow(world, player, first.getVelocity(), first.item_arrow, first.launcher_was_enchanted);
                arrow.setDamage(baseDamage);
                arrow.setIsCritical(first.getIsCritical());
            }
            if (i > 0 || cost.get() == 0) arrow.canBePickedUp = 2;
            if (shots > 1) {
                double angle = Math.toRadians(spread * (2.0 * i / (shots - 1) - 1));
                arrow.setVelocity(x * Math.cos(angle) - z * Math.sin(angle), y, x * Math.sin(angle) + z * Math.cos(angle));
            }
            EnchantmentHooks.projectileSpawned(player, bow, arrow);
            spawned |= world.spawnEntityInWorld(arrow);
        }
        if (spawned) {
            GameEvent.PROJECTILE_SHOOT.emit(player);
            org.moddedmite.fishloader.builtin.highway.game.item.ItemUse.released(player, bow);
        }
        return spawned;
    }
}
