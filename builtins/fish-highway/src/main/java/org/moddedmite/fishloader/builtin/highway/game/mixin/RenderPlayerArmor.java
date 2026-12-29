package org.moddedmite.fishloader.builtin.highway.game.mixin;

import org.moddedmite.fishloader.builtin.highway.game.client.model.ItemMeshes;
import net.minecraft.*;
import net.neoforged.neoforge.client.extensions.common.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import com.llamalad7.mixinextras.sugar.Local;
import org.moddedmite.fishloader.builtin.highway.game.client.renderer.ArmorRendering;

@Mixin(RenderPlayer.class)
abstract class RenderPlayerArmor {
    @ModifyArg(method = "setArmorModel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/RenderPlayer;setRenderPassModel(Lnet/minecraft/ModelBase;)V"))
    private ModelBase highway$armor(ModelBase original, @Local(index = 4) ItemStack stack,
            @Local(index = 1) AbstractClientPlayer entity, @Local(index = 2) int pass, @Local(index = 3) float tick) {
        return ArmorRendering.prepare((ModelBiped)original, stack, entity, 3 - pass, tick);
    }

    @ModifyArg(method = "setArmorModel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/RenderPlayer;bindTexture(Lnet/minecraft/ResourceLocation;)V"))
    private ResourceLocation highway$texture0(ResourceLocation original, @Local(index = 4) ItemStack stack,
            @Local(index = 2) int pass) {
        return IClientItemExtensions.of(stack).getArmorTexture(stack, 3 - pass, false, original);
    }

    @Redirect(method = "setArmorModel", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glColor3f(FFF)V"))
    private void highway$tint0(float r, float g, float b, @Local(index = 4) ItemStack stack, @Local(index = 2) int pass) {
        ArmorRendering.tint(stack, 3 - pass, 0, r, g, b);
    }

    @ModifyArg(method = "func_130220_b", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/RenderPlayer;bindTexture(Lnet/minecraft/ResourceLocation;)V"))
    private ResourceLocation highway$texture1(ResourceLocation original, @Local(index = 4) ItemStack stack,
            @Local(index = 2) int pass) {
        return IClientItemExtensions.of(stack).getArmorTexture(stack, 3 - pass, true, original);
    }

    @Redirect(method = "func_130220_b", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glColor3f(FFF)V"))
    private void highway$tint1(float r, float g, float b, @Local(index = 4) ItemStack stack, @Local(index = 2) int pass) {
        ArmorRendering.tint(stack, 3 - pass, 1, r, g, b);
    }

    @Shadow private ModelBiped modelBipedMain;

    @ModifyVariable(method="renderSpecials", at=@At(value="STORE",ordinal=0),index=4)
    private ItemStack highway$headMesh(ItemStack stack,@Local(index=1) AbstractClientPlayer wearer) {
        return ItemMeshes.head(modelBipedMain,wearer,stack) ? null : stack;
    }
}
