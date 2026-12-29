package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import org.moddedmite.fishloader.builtin.highway.game.client.model.ItemMeshes;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.FontRenderer;
import net.minecraft.TextureManager;
import net.minecraft.EntityItem;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Slice;
import net.minecraft.ItemStack;
import net.minecraft.RenderItem;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(RenderItem.class)
public abstract class RenderItemMixin {
    @ModifyVariable(method = "doRenderItem", at = @At("STORE"), index = 11)
    private float highway$bob(float offset, @Local(index = 10) ItemStack stack) {
        return IClientItemExtensions.of(stack).shouldBobAsEntity(stack) ? offset : 0;
    }

    // The same local also indexes Item.itemsList. Translate only the two block lookups.
    @Redirect(method = "renderItemIntoGUI", require = 2, allow = 2, at = @At(value = "FIELD",
            target = "Lnet/minecraft/Block;blocksList:[Lnet/minecraft/Block;", args = "array=get"))
    private Block highway$guiBlock(Block[] blocks, int slot) {
        int block = BlockItemSlots.forComparison(slot);
        return blocks[block < blocks.length ? block : slot];
    }

    // This one texture check indexes blocksList without the length check used by doRenderItem.
    @ModifyExpressionValue(method = "renderDroppedItem", allow = 1, at = @At(value = "FIELD",
            target = "Lnet/minecraft/ItemStack;itemID:I"))
    private int highway$blockTextureSlot(int slot) {
        int block = BlockItemSlots.forComparison(slot);
        return block < net.minecraft.Block.blocksList.length ? block : 0;
    }

    @ModifyExpressionValue(method = {"doRenderItem", "renderDroppedItem"}, require = 6,
            at = @At(value = "INVOKE", target = "Ljava/util/Random;nextFloat()F"))
    private float highway$spread(float random, net.minecraft.EntityItem entity) {
        var stack = entity.getEntityItem();
        return IClientItemExtensions.of(stack).shouldSpreadAsEntity(stack) ? random : 0.5F;
    }

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = {"renderItemIntoGUI","doRenderItem"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/Item;requiresMultipleRenderPasses()Z"))
    private boolean highway$layers(Item item, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
        return ClientModels.layers(item).size() > 1 || original.call(item);
    }

    @ModifyConstant(method = {"renderItemIntoGUI","doRenderItem"}, constant = @Constant(intValue = 1),
            slice = @Slice(from = @At(value = "INVOKE", target = "Lnet/minecraft/Item;requiresMultipleRenderPasses()Z"),
                    to = @At(value = "INVOKE", target = "Lnet/minecraft/Item;getIconFromSubtypeForRenderPass(II)Lnet/minecraft/Icon;")),
            require = 2, allow = 2)
    private int highway$lastPass(int original, @Local(ordinal = 0) ItemStack stack) {
        return Math.max(original, ClientModels.layers(stack.getItem()).size() - 1);
    }

    @Inject(method="renderItemIntoGUI",at=@At("HEAD"),cancellable=true)
    private void highway$gui(FontRenderer font,TextureManager textures,ItemStack stack,int x,int y,CallbackInfo ci) {
        if (ItemMeshes.gui(stack,x,y,((RenderItem)(Object)this).zLevel)) ci.cancel();
    }

    @Inject(method="doRenderItem",at=@At("HEAD"),cancellable=true)
    private void highway$ground(EntityItem item,double x,double y,double z,float yaw,float partial,CallbackInfo ci) {
        if (ItemMeshes.ground(item,x,y,z,partial)) ci.cancel();
    }

    @Inject(method="renderItemOverlayIntoGUI(Lnet/minecraft/FontRenderer;Lnet/minecraft/TextureManager;Lnet/minecraft/ItemStack;IILjava/lang/String;)V",
            at=@At("RETURN"))
    private void highway$cooldown(FontRenderer renderer, TextureManager textures, ItemStack stack, int x, int y, String label, CallbackInfo ci) {
        var player = net.minecraft.Minecraft.getMinecraft().thePlayer;
        if (player == null || stack == null) return;
        float left = net.minecraft.world.item.ItemCooldowns.of(player).getCooldownPercent(stack, 0);
        if (left <= 0) return;
        org.lwjgl.opengl.GL11.glPushAttrib(org.lwjgl.opengl.GL11.GL_ENABLE_BIT | org.lwjgl.opengl.GL11.GL_CURRENT_BIT
                | org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT);
        try {
            org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_LIGHTING);
            org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_DEPTH_TEST);
            net.minecraft.Gui.drawRect(x, y + 16 - (int)Math.ceil(16 * left), x + 16, y + 16, 0x78ffffff);
        } finally { org.lwjgl.opengl.GL11.glPopAttrib(); }
    }
}
