package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.Map;
import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.LinkedHashMap;

@Mixin(MapData.class)
abstract class MapDecorations {
    @Shadow public Map playersVisibleOnMap;
    @Shadow private void func_82567_a(int type, World level, String key, double x, double z, double rotation) {
        throw new AssertionError();
    }

    // MapData is shared by all copies of a map. Only the requested stack owns these markers.
    @WrapMethod(method="getUpdatePacketData")
    private byte[] highway$markers(ItemStack stack, World world, EntityPlayer player, Operation<byte[]> original) {
        var data = stack.get(net.minecraft.core.component.DataComponents.MAP_DECORATIONS);
        if (data == null || data.decorations().isEmpty()) return original.call(stack, world, player);
        var previous = playersVisibleOnMap;
        playersVisibleOnMap = new LinkedHashMap(previous);
        try {
            data.decorations().forEach((id, marker) -> func_82567_a(switch (marker.type().getPath()) {
                case "player" -> 0;
                case "frame" -> 1;
                case "blue_marker" -> 3;
                default -> 2;
            }, player.worldObj,
                    "highway:marker/" + id, marker.x(), marker.z(), marker.rotation()));
            return original.call(stack, world, player);
        } finally {
            playersVisibleOnMap = previous;
        }
    }
}
