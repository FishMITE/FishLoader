package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementSync;
import org.moddedmite.fishloader.builtin.highway.game.client.advancements.AdvancementToast;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiAchievement.class)
public abstract class AdvancementToastMixin {
    @Shadow private Minecraft theGame;
    @Shadow private int achievementWindowWidth;
    @Shadow private long achievementTime;
    @Shadow private Achievement theAchievement;
    @Shadow private RenderItem itemRender;
    @Shadow private void updateAchievementWindowScale() { throw new AssertionError(); }
    @Unique private final AdvancementToast highway$toast = new AdvancementToast();

    @Inject(method = "updateAchievementWindow", at = @At("RETURN"))
    private void highway$drawToast(CallbackInfo ci) {
        var sync = theGame.getNetHandler() instanceof AdvancementSync.Connection conn ? conn.highway$advancements() : null;
        long now = Minecraft.getSystemTime();
        if (!highway$toast.update(sync, now) || theGame.gameSettings.gui_mode != 0) return;
        updateAchievementWindowScale();
        int y = theAchievement != null && achievementTime != 0 ? 34 : 0;
        highway$toast.draw(theGame, itemRender, achievementWindowWidth, y, now);
    }
}
