package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.client.model.*;
import net.neoforged.neoforge.client.event.RenderEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(RenderManager.class)
abstract class SceneEntity {
    @WrapMethod(method="renderEntityWithPosYaw")
    private void highway$entity(Entity entity,double x,double y,double z,float yaw,float tick,Operation<Void> original) {
        Runnable draw=()->RenderEvent.isolated(()->original.call(entity,x,y,z,yaw,tick));
        RenderEvent.render(new RenderEvent.Context(RenderEvent.Stage.ENTITY,entity,x,y,z,yaw,tick),()->{
            if (entity instanceof EntityPlayer)
                RenderEvent.render(new RenderEvent.Context(RenderEvent.Stage.PLAYER,entity,x,y,z,yaw,tick),draw);
            else draw.run();
        });
    }
}
