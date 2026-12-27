// SPDX-License-Identifier: GPL-3.0-only
package org.moddedmite.fishloader.builtin.highway.game.menu.mixin.video;

import net.minecraft.Minecraft;
import org.moddedmite.fishloader.config.VideoSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@Mixin(value = Minecraft.class, priority = 999)
public class FpsUnlimited {
   @Overwrite
   private int getLimitFramerate() {
      return VideoSettings.FPS_LIMIT.get();
   }
}
