package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.client.model.*;
import net.neoforged.neoforge.client.event.RenderEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(TileEntityRenderer.class)
abstract class SceneTile {
    @WrapMethod(method="renderTileEntityAt")
    private void highway$tile(TileEntity tile,double x,double y,double z,float tick,Operation<Void> original) {
        RenderEvent.render(new RenderEvent.Context(RenderEvent.Stage.BLOCK_ENTITY,tile,x,y,z,0,tick),
                ()->RenderEvent.isolated(()->original.call(tile,x,y,z,tick)));
    }
}
