package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import net.neoforged.neoforge.client.event.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.lwjgl.opengl.GL11;

@Mixin(GuiIngame.class)
public abstract class HudEvents {
    @Unique private static java.util.List<RegisterHudLayersEvent.Entry> fish$layers;

    @WrapMethod(method="renderGameOverlay")
    private void fish$overlay(float tick, boolean screen, int x, int y, Operation<Void> original) {
        var gui = (GuiIngame)(Object)this;
        if (fish$layers == null) fish$layers = RegisterHudLayersEvent.collect((g, t) -> {});
        if (EVENT_BUS.post(new RenderHudEvent.Pre(gui, tick)).isCanceled()) return;
        for (var entry : fish$layers) {
            String id = entry.name();
            if (EVENT_BUS.post(new RenderHudLayerEvent.Pre(gui, tick, id)).isCanceled()) continue;
            if (RegisterHudLayersEvent.VANILLA.equals(id)) {
                original.call(tick, screen, x, y);
            } else {
                GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
                GL11.glMatrixMode(GL11.GL_MODELVIEW);
                GL11.glPushMatrix();
                try {
                    entry.layer().render(gui, tick);
                } finally {
                    GL11.glMatrixMode(GL11.GL_MODELVIEW);
                    GL11.glPopMatrix();
                    GL11.glPopAttrib();
                }
            }
            EVENT_BUS.post(new RenderHudLayerEvent.Post(gui, tick, id));
        }
        EVENT_BUS.post(new RenderHudEvent.Post(gui, tick));
    }
}
