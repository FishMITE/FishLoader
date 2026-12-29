package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.Map;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MapData.class)
abstract class MapDecorations {
    @Shadow public Map playersVisibleOnMap;
    @Shadow private void func_82567_a(int type, World level, String key, double x, double z, double rotation) {
        throw new AssertionError();
    }

    @Inject(method = "updateVisiblePlayers", at = @At("RETURN"))
    private void highway$markers(EntityPlayer player, ItemStack stack, CallbackInfo ci) {
        if (player.worldObj.isRemote) return;
        playersVisibleOnMap.keySet().removeIf(key -> key instanceof String s && s.startsWith("highway:marker/"));
        var data = stack.get(net.minecraft.core.component.DataComponents.MAP_DECORATIONS);
        if (data == null) return;
        data.decorations().forEach((id, marker) -> func_82567_a(marker.type(), player.worldObj,
                "highway:marker/" + id, marker.x(), marker.z(), marker.rotation()));
    }
}
