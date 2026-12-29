package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import static net.neoforged.neoforge.event.ModifyDefaultComponentsEvent.nativeValues;
import net.minecraft.world.item.crafting.MiteRules;
import org.moddedmite.fishloader.builtin.highway.game.crafting.RuleScopes;
import net.minecraft.*;
import org.spongepowered.asm.mixin.injection.Redirect;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ItemTool.class, priority = 1100)
abstract class ToolStatsMixin {
    @Inject(method = "getMaterialHarvestEfficiency", at = @At("HEAD"), cancellable = true)
    private void highway$efficiency(CallbackInfoReturnable<Float> ci) {
        var tool = MiteDataMaps.item(((ItemTool)(Object)this).itemID, MiteDataMaps.TOOL_MATERIAL);
        if (tool != null) tool.harvestEfficiency().ifPresent(ci::setReturnValue);
    }

    @Inject(method = "getMaterialHarvestLevel", at = @At("HEAD"), cancellable = true)
    private void highway$level(CallbackInfoReturnable<Integer> ci) {
        var tool = MiteDataMaps.item(((ItemTool)(Object)this).itemID, MiteDataMaps.TOOL_MATERIAL);
        if (tool != null) tool.harvestLevel().ifPresent(ci::setReturnValue);
    }

    @Redirect(method="isEffectiveAgainstBlock",at=@At(value="INVOKE",target="Lnet/minecraft/ItemTool;getMaterialHarvestLevel()I"))
    private int highway$toolLevel(ItemTool tool,Block block,int meta) {
        var c=RuleScopes.tool(tool,block);
        int level=tool.getMaterialHarvestLevel();
        return c==null ? level : c.level(level);
    }

    @Redirect(method="isEffectiveAgainstBlock",at=@At(value="INVOKE",target="Lnet/minecraft/Block;getMinHarvestLevel(I)I"))
    private int highway$minimum(Block block,int meta) {
        var c=RuleScopes.tool(this,block);
        int level=block.getMinHarvestLevel(meta);
        return c==null ? level : c.requiredLevel(level);
    }

    @ModifyReturnValue(method="isEffectiveAgainstBlock",at=@At("RETURN"))
    private boolean highway$effective(boolean value,Block block,int meta) {
        var c=RuleScopes.tool(this,block);
        return c==null ? value : c.effective(value);
    }

    @ModifyReturnValue(method="getStrVsBlock",at=@At("RETURN"))
    private float highway$speed(float speed,Block block,int meta) {
        var c=RuleScopes.tool(this,block);
        if (c == null) return speed;
        if (!c.skilled()) return 0;
        if (!c.tool().has(net.minecraft.core.component.DataComponents.TOOL))
            return nativeValues(c.tool().getItem()).has(net.minecraft.core.component.DataComponents.TOOL) ? 1 : speed;
        return c.speed(speed, ((ItemTool)(Object)this).isEffectiveAgainstBlock(block,meta));
    }

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="onBlockDestroyed")
    private boolean highway$destroy(BlockBreakInfo info,com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
        var tool=info.getHarvesterItemStack();
        var c=RuleScopes.harvest(tool,info.block,info.getMetadata(),info.world,
                new net.minecraft.core.BlockPos(info.x,info.y,info.z),info.getHarvester() instanceof EntityPlayer p ? p : null);
        return ScopedValue.where(RuleScopes.TOOL,c).call(() -> original.call(info));
    }

    @Redirect(method="onBlockDestroyed",at=@At(value="INVOKE",target="Lnet/minecraft/ItemTool;getToolDecayFromBreakingBlock(Lnet/minecraft/BlockBreakInfo;)I"))
    private int highway$wear(ItemTool tool,BlockBreakInfo info) {
        var stack=info.getHarvesterItemStack();
        return MiteRules.harvestWear(stack, info);
    }


    @Inject(method="getToolDecayFromAttackingEntity", at=@At("HEAD"), cancellable=true)
    private void highway$weapon(ItemStack stack, EntityLivingBase target, CallbackInfoReturnable<Integer> ci) {
        var weapon = stack.get(net.minecraft.core.component.DataComponents.WEAPON);
        var base = nativeValues(stack.getItem()).get(net.minecraft.core.component.DataComponents.WEAPON);
        if (!java.util.Objects.equals(weapon, base)) ci.setReturnValue(weapon == null ? 0 : weapon.itemDamagePerAttack());
    }
}
