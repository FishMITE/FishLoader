package org.moddedmite.fishloader.builtin.legacy.game.mixin.util;

import net.minecraft.Block;
import net.minecraft.CreativeTabs;
import net.minecraft.StepSound;
import net.xiaoyu233.fml.api.block.IBlock;
import org.moddedmite.fishloader.builtin.legacy.game.LegacyMappings;
import org.moddedmite.fishloader.builtin.legacy.game.LegacyNamespaceBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Block.class)
public abstract class BlockMixin implements IBlock {
    @Inject(method = "<clinit>", at = @At("HEAD"), require = 1)
    private static void highway$reserveConfiguredBlocks(CallbackInfo ci) {
        LegacyMappings.reserveBlocks();
    }

    @Shadow
    public Block setTextureName(String location) {
        return null;
    }

    @Shadow
    public Block setHardness(float v) {
        return null;
    }

    @Shadow
    public Block setResistance(float par1) {
        return null;
    }

    @Shadow
    public Block setLightValue(float exp) {
        return null;
    }

    @Shadow
    public Block setStepSound(StepSound par1StepSound) {
        return null;
    }

    @Override
    public IBlock setBlockTextureName(String location) {
        return (IBlock) setTextureName(location);
    }

    @Override
    public IBlock setBlockHardness(float v) {
        return (IBlock) setHardness(v);
    }

    @Override
    public IBlock setBlockResistance(float par1) {
        return (IBlock) setResistance(par1);
    }

    @Override
    public IBlock setBlockLightValue(float exp) {
        return (IBlock) setLightValue(exp);
    }

    @Override
    public IBlock setBlockStepSound(StepSound par1StepSound) {
        return (IBlock) setStepSound(par1StepSound);
    }

    @Shadow
    public Block setMaxStackSize(int size) {
        return null;
    }

    @Shadow public abstract Block setCreativeTab(CreativeTabs par1CreativeTabs);

    @Shadow public abstract Block setUnlocalizedName(String par1Str);

    @Override
    public IBlock setBlockMaxStackSize(int size) {
        return (IBlock) setMaxStackSize(size);
    }

    @Override
    public IBlock setBlockCreativeTab(CreativeTabs tab) {
        return (IBlock) setCreativeTab(tab);
    }

    @Override
    public IBlock setBlockUnlocalizedName(String name) {
        return (IBlock) setUnlocalizedName(name);
    }

    @Override
    public String getNamespace() {
        return LegacyNamespaceBridge.get(this);
    }

    @Override
    public void setNamespace(String blockNamespace) {
        LegacyNamespaceBridge.set(this, blockNamespace);
    }

    @Override
    public boolean hasNamespaceSet() {
        return LegacyNamespaceBridge.isSet(this);
    }
}
