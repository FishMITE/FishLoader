package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.minecraft.FontRenderer;
import net.minecraft.GuiContainer;
import net.minecraft.GuiScreen;
import net.minecraft.ItemStack;
import net.minecraft.Slot;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.moddedmite.fishloader.builtin.highway.game.events.TooltipContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(GuiContainer.class)
public abstract class TooltipRenderEvents extends GuiScreen implements TooltipContext {
    @Unique private static final String HIGHWAY_TOOLTIP = "func_102021_a(Ljava/util/List;IIZ)V";
    @Unique private ItemStack highway$stack;
    @Unique private Slot highway$slot;
    @Unique private RenderTooltipEvent.Pre highway$tooltip;
    @Unique private RenderTooltipEvent.Color highway$colors;
    @Unique private RenderTooltipEvent.Texture highway$texture;

    @Override public void highway$withItem(ItemStack stack, Slot slot, Runnable draw) {
        var previous = highway$stack;
        var previousSlot = highway$slot;
        highway$stack = stack;
        highway$slot = slot;
        try {
            draw.run();
        } finally {
            highway$stack = previous;
            highway$slot = previousSlot;
        }
    }

    @WrapMethod(method = "drawItemStackTooltip(Lnet/minecraft/ItemStack;IILnet/minecraft/Slot;)V")
    private void highway$item(ItemStack stack, int x, int y, Slot slot, Operation<Void> original) {
        highway$withItem(stack, slot, () -> original.call(stack, x, y, slot));
    }

    @WrapMethod(method = HIGHWAY_TOOLTIP)
    private void highway$renderTooltip(List<String> lines, int x, int y, boolean title, Operation<Void> original) {
        if (lines.isEmpty()) return;
        var gathered = EVENT_BUS.post(new RenderTooltipEvent.GatherComponents(highway$stack, width, height, lines, -1));
        if (gathered.isCanceled() || gathered.getTooltipElements().isEmpty()) return;
        var font = highway$stack == null ? fontRenderer
                : IClientItemExtensions.of(highway$stack).getTooltipFont(highway$stack, fontRenderer);
        var pre = EVENT_BUS.post(new RenderTooltipEvent.Pre((GuiContainer)(Object)this,
                highway$stack, highway$slot, gathered.getTooltipElements(), title, x, y, font));
        if (pre.isCanceled()) return;
        var previous = highway$tooltip;
        var previousColors = highway$colors;
        var previousTexture = highway$texture;
        highway$texture = null;
        highway$tooltip = pre;
        highway$colors = null;
        try {
            original.call(TooltipContext.wrap(pre.getComponents(), pre.getFont(), gathered.getMaxWidth()), pre.getX(), pre.getY(), title);
            if (highway$colors != null) EVENT_BUS.post(new RenderTooltipEvent.Post(highway$colors));
        } finally {
            highway$tooltip = previous;
            highway$colors = previousColors;
            highway$texture = previousTexture;
        }
    }

    @ModifyExpressionValue(method = HIGHWAY_TOOLTIP, at = @At(value = "FIELD",
            target = "Lnet/minecraft/GuiContainer;fontRenderer:Lnet/minecraft/FontRenderer;"), require = 2)
    private FontRenderer highway$font(FontRenderer original) { return highway$tooltip.getFont(); }

    @WrapWithCondition(method = HIGHWAY_TOOLTIP, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/GuiContainer;drawGradientRect(IIIIII)V"), require = 9)
    private boolean highway$gradient(GuiContainer screen, int x, int y, int right, int bottom, int from, int to) {
        return highway$texture.getTexture() == null;
    }

    // R196 stores the background twice, applying its alpha mask on the second store.
    @ModifyVariable(method = HIGHWAY_TOOLTIP, at = @At(value = "STORE", ordinal = 1), index = 10)
    private int highway$background(int background, @Local(index = 7) int x, @Local(index = 8) int y,
                                   @Local(index = 5) int width, @Local(index = 9) int height,
                                   @Local(argsOnly = true) List<String> lines) {
        var stack = highway$tooltip.getItemStack();
        var texture = stack == null ? null : IClientItemExtensions.of(stack).getTooltipTexture(stack);
        if (stack != null) texture = stack.getOrDefault(net.minecraft.core.component.DataComponents.TOOLTIP_STYLE, texture);
        highway$texture = EVENT_BUS.post(new RenderTooltipEvent.Texture(highway$tooltip, lines, x, y, width, height, texture));
        highway$colors = EVENT_BUS.post(new RenderTooltipEvent.Color(highway$texture, background));
        if (highway$texture.getTexture() != null) TooltipContext.background(mc, highway$texture.getTexture(), highway$texture);
        return highway$colors.getBackground();
    }

    @ModifyVariable(method = HIGHWAY_TOOLTIP, at = @At("STORE"), index = 11)
    private int highway$borderStart(int original) { return highway$colors.getBorderStart(); }

    @ModifyVariable(method = HIGHWAY_TOOLTIP, at = @At("STORE"), index = 12)
    private int highway$borderEnd(int original) { return highway$colors.getBorderEnd(); }
}
