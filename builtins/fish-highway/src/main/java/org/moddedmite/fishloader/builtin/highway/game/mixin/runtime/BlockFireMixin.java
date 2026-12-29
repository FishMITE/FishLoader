package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.BlockFire;
import net.neoforged.neoforge.registries.datamaps.builtin.Flammable;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.moddedmite.fishloader.builtin.highway.game.block.FireTables;
import org.spongepowered.asm.mixin.Shadow;
import java.util.Arrays;
import org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(BlockFire.class)
public abstract class BlockFireMixin implements FireTables {
    @Shadow private int[] chanceToEncourageFire;
    @Shadow private int[] abilityToCatchFire;

    @Override public Flammable highway$defaults(int slot) {
        if (slot < 0 || slot >= chanceToEncourageFire.length) return null;
        int ignite = chanceToEncourageFire[slot], burn = abilityToCatchFire[slot];
        return ignite == 0 && burn == 0 ? null : new Flammable(ignite, burn);
    }

    @Override public void highway$growFire(int size) {
        chanceToEncourageFire = Arrays.copyOf(chanceToEncourageFire, size);
        abilityToCatchFire = Arrays.copyOf(abilityToCatchFire, size);
    }

    @ModifyConstant(method = "<init>", constant = @Constant(intValue = 256), require = 2, allow = 2)
    private int highway$blockCount(int original) {
        return RuntimeSlots.BLOCK_COUNT;
    }

    @Redirect(method = {"canBlockCatchFire(Lnet/minecraft/IBlockAccess;III)Z", "getChanceToEncourageFire"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/BlockFire;chanceToEncourageFire:[I", args = {"array=get", "fuzz=12"}), require = 2)
    private int highway$ignite(int[] table, int slot) {
        var value = MiteDataMaps.fire(slot);
        return value == null ? table[slot] : value.igniteOdds();
    }

    @Redirect(method = "tryToCatchBlockOnFire", at = @At(value = "FIELD",
            target = "Lnet/minecraft/BlockFire;abilityToCatchFire:[I", args = {"array=get", "fuzz=12"}))
    private int highway$burn(int[] table, int slot) {
        return highway$staticBurn(table, slot);
    }

    @Redirect(method = "canBlockCatchFire(Lnet/minecraft/Block;)Z", at = @At(value = "FIELD",
            target = "Lnet/minecraft/BlockFire;abilityToCatchFire:[I", args = "array=get"))
    private static int highway$staticBurn(int[] table, int slot) {
        var value = MiteDataMaps.fire(slot);
        return value == null ? table[slot] : value.burnOdds();
    }
}
