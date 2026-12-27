package org.moddedmite.fishloader.builtin.highway.game.menu.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.GuiButton;
import net.minecraft.GuiLanguage;
import net.minecraft.GuiMainMenu;
import net.minecraft.GuiMultiplayer;
import net.minecraft.GuiOptions;
import net.minecraft.GuiScreen;
import net.minecraft.GuiSelectWorld;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.LanguageScreen;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.ModListScreen;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.ModsButton;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.MultiplayerScreen;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.OptionsScreen;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.PanoramaBridge;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.SelectWorldScreen;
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
    @Shadow private GuiButton minecraftRealmsButton;

    // Realms can become visible asynchronously. Keep its half of the row available.
    @ModifyExpressionValue(method = "addSingleplayerMultiplayerButtons",
            at = @At(value = "NEW", target = "net/minecraft/GuiButton", ordinal = 2), require = 1)
    private GuiButton fish$onlineButton(GuiButton online) {
        return new GuiButton(online.id, online.xPosition, online.yPosition, 98, 20, online.displayString);
    }

    @Inject(method = "actionPerformed", at = @At("HEAD"), cancellable = true, require = 1)
    private void fish$mods(GuiButton button, CallbackInfo ci) {
        if (button instanceof ModsButton) {
            mc.displayGuiScreen(new ModListScreen(this));
            ci.cancel();
        }
    }

    @Shadow
    private void renderSkybox(int mouseX, int mouseY, float partialTick) {
        throw new AssertionError();
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "initGui", at = @At("RETURN"), require = 1)
    private void fish$trackMainMenu(CallbackInfo ci) {
        if (minecraftRealmsButton != null && buttonList.contains(minecraftRealmsButton)) {
            buttonList.add(new ModsButton(minecraftRealmsButton));
        }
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
