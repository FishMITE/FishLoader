package org.moddedmite.fishloader.builtin.menu.game.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.GuiLanguage;
import net.minecraft.GuiMainMenu;
import net.minecraft.GuiMultiplayer;
import net.minecraft.GuiOptions;
import net.minecraft.GuiScreen;
import net.minecraft.GuiSelectWorld;
import org.moddedmite.fishloader.builtin.menu.game.ui.LanguageScreen;
import org.moddedmite.fishloader.builtin.menu.game.ui.MultiplayerScreen;
import org.moddedmite.fishloader.builtin.menu.game.ui.OptionsScreen;
import org.moddedmite.fishloader.builtin.menu.game.ui.PanoramaBridge;
import org.moddedmite.fishloader.builtin.menu.game.ui.SelectWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Exposes the title-screen panorama to modern screens and upgrades
 * GuiMainMenu's Options, Language, and Multiplayer buttons to 26.1-style screens.
 */
@Mixin(GuiMainMenu.class)
public abstract class MainMenuPanoramaMixin extends GuiScreen implements PanoramaBridge {
    @Shadow private int panoramaTimer;

    @Shadow
    private void renderSkybox(int mouseX, int mouseY, float partialTick) {
        throw new AssertionError();
    }

    @Inject(method = "initGui", at = @At("RETURN"))
    private void fish$trackMainMenu(CallbackInfo ci) {
        PanoramaBridge.Holder.track((GuiMainMenu) (Object) this);
    }

    @Override
    public void fish$renderPanorama(int mouseX, int mouseY, float partialTick) {
        renderSkybox(mouseX, mouseY, partialTick);
    }

    @Override
    public void fish$tickPanorama() {
        panoramaTimer++;
    }

    @ModifyExpressionValue(method = "actionPerformed", expect = 1, allow = 1,
            at = @At(value = "NEW", target = "net/minecraft/GuiOptions"))
    private GuiOptions fish$options(GuiOptions original) {
        return original.getClass() == GuiOptions.class
                ? new OptionsScreen(this, mc.gameSettings) : original;
    }

    @ModifyExpressionValue(method = "actionPerformed", expect = 1, allow = 1,
            at = @At(value = "NEW", target = "net/minecraft/GuiLanguage"))
    private GuiLanguage fish$language(GuiLanguage original) {
        return original.getClass() == GuiLanguage.class
                ? new LanguageScreen(this, mc.gameSettings, mc.getLanguageManager()) : original;
    }

    @ModifyExpressionValue(method = "actionPerformed", expect = 1, allow = 1,
            at = @At(value = "NEW", target = "net/minecraft/GuiMultiplayer"))
    private GuiMultiplayer fish$multiplayer(GuiMultiplayer original) {
        return original.getClass() == GuiMultiplayer.class
                ? new MultiplayerScreen(this) : original;
    }

    @ModifyExpressionValue(method = "actionPerformed", expect = 1, allow = 1,
            at = @At(value = "NEW", target = "net/minecraft/GuiSelectWorld"))
    private GuiSelectWorld fish$selectWorld(GuiSelectWorld original) {
        return original.getClass() == GuiSelectWorld.class
                ? new SelectWorldScreen(this) : original;
    }
}
