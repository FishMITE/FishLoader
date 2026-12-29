package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.minecraft.GuiContainer;
import net.minecraft.ItemStack;
import net.minecraft.Slot;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import org.moddedmite.fishloader.builtin.highway.game.events.TooltipContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(GuiContainer.class)
public abstract class TooltipRenderEvents implements TooltipContext {
    @Unique private static final String HIGHWAY_TOOLTIP = "func_102021_a(Ljava/util/List;IIZ)V";
    @Unique private ItemStack highway$stack;
    @Unique private Slot highway$slot;
    @Unique private RenderTooltipEvent.Pre highway$tooltip;
    @Unique private RenderTooltipEvent.Color highway$colors;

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
        var pre = EVENT_BUS.post(new RenderTooltipEvent.Pre((GuiContainer)(Object)this,
                highway$stack, highway$slot, lines, title, x, y));
        if (pre.isCanceled()) return;
        var previous = highway$tooltip;
        var previousColors = highway$colors;
        highway$tooltip = pre;
        highway$colors = null;
        try {
            original.call(lines, pre.getX(), pre.getY(), title);
            if (highway$colors != null) EVENT_BUS.post(new RenderTooltipEvent.Post(highway$colors));
        } finally {
            highway$tooltip = previous;
            highway$colors = previousColors;
        }
    }

    // R196 stores the background twice, applying its alpha mask on the second store.
    @ModifyVariable(method = HIGHWAY_TOOLTIP, at = @At(value = "STORE", ordinal = 1), index = 10)
    private int highway$background(int background, @Local(index = 7) int x, @Local(index = 8) int y,
                                   @Local(index = 5) int width, @Local(index = 9) int height) {
        highway$colors = EVENT_BUS.post(new RenderTooltipEvent.Color(highway$tooltip, x, y, width, height, background));
        return highway$colors.getBackground();
    }

    @ModifyVariable(method = HIGHWAY_TOOLTIP, at = @At("STORE"), index = 11)
    private int highway$borderStart(int original) { return highway$colors.getBorderStart(); }

    @ModifyVariable(method = HIGHWAY_TOOLTIP, at = @At("STORE"), index = 12)
    private int highway$borderEnd(int original) { return highway$colors.getBorderEnd(); }
}
