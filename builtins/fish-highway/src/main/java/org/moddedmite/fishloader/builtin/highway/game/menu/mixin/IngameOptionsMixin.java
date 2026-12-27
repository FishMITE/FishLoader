package org.moddedmite.fishloader.builtin.highway.game.menu.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.GuiIngameMenu;
import net.minecraft.GuiOptions;
import net.minecraft.GuiScreen;
import net.minecraft.GuiStats;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.OptionsScreen;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.StatsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Upgrades GuiIngameMenu's Options and Statistics buttons to 26.1-style screens. */
@Mixin(GuiIngameMenu.class)
public abstract class IngameOptionsMixin extends GuiScreen {
    @ModifyExpressionValue(method = "actionPerformed", expect = 1, allow = 1,
            at = @At(value = "NEW", target = "net/minecraft/GuiOptions"))
    private GuiOptions fish$options(GuiOptions original) {
        return original.getClass() == GuiOptions.class
                ? new OptionsScreen(this, mc.gameSettings) : original;
    }

    @ModifyExpressionValue(method = "actionPerformed", expect = 1, allow = 1,
            at = @At(value = "NEW", target = "net/minecraft/GuiStats"))
    private GuiStats fish$stats(GuiStats original) {
        return original.getClass() == GuiStats.class
                ? new StatsScreen(this, mc.statFileWriter) : original;
    }
}
