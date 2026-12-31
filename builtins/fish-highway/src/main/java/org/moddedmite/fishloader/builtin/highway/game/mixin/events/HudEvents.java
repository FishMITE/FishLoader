package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.resources.Identifier;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import java.util.Map;
import net.minecraft.FontRenderer;
import net.minecraft.GuiIngame;
import net.minecraft.Minecraft;
import net.minecraft.Team;
import org.moddedmite.fishloader.builtin.highway.game.network.TabNames;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import net.minecraft.GuiNewChat;
import net.minecraft.ScoreObjective;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.event.RenderHudEvent;
import org.lwjgl.opengl.GL11;
import org.moddedmite.fishloader.builtin.highway.game.events.HudFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static net.neoforged.neoforge.client.gui.VanillaGuiLayers.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(GuiIngame.class)
public abstract class HudEvents {
    @Shadow @Final private Minecraft mc;

    @WrapOperation(method = "renderGameOverlay", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ScorePlayerTeam;formatPlayerName(Lnet/minecraft/Team;Ljava/lang/String;)Ljava/lang/String;"))
    private String highway$tabName(Team team, String username, Operation<String> format) {
        String fallback = format.call(team, username);
        return mc.getNetHandler() instanceof TabNames.Connection connection
                ? connection.highway$tabNames().format(username, fallback) : fallback;
    }

    @Unique private static Map<Identifier, List<RegisterHudLayersEvent.Entry>> fish$layers;
    @Unique private HudFrame highway$frame;

    @WrapMethod(method = "renderGameOverlay")
    private void fish$overlay(float tick, boolean screen, int x, int y, Operation<Void> original) {
        var gui = (GuiIngame)(Object)this;
        if (fish$layers == null) fish$layers = RegisterHudLayersEvent.collectLayers();
        if (EVENT_BUS.post(new RenderHudEvent.Pre(gui, tick)).isCanceled()) return;
        var previous = highway$frame;
        highway$frame = new HudFrame(gui, tick, fish$layers, entry -> highway$custom(entry, gui, tick));
        try {
            highway$frame.draw(RegisterHudLayersEvent.VANILLA, () -> {
                highway$frame.start(CAMERA_OVERLAYS);
                original.call(tick, screen, x, y);
            });
        } finally {
            highway$frame = previous;
        }
        EVENT_BUS.post(new RenderHudEvent.Post(gui, tick));
    }

    @Unique
    private static void highway$custom(RegisterHudLayersEvent.Entry entry, GuiIngame gui, float tick) {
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

    @WrapOperation(method = "renderGameOverlay", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiIngame;renderVignette(FII)V"))
    private void highway$vignette(GuiIngame gui, float brightness, int w, int h, Operation<Void> draw) {
        if (highway$frame.visible()) draw.call(gui, brightness, w, h);
    }

    @WrapOperation(method = "renderGameOverlay", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiIngame;renderPumpkinBlur(II)V"))
    private void highway$pumpkin(GuiIngame gui, int w, int h, Operation<Void> draw) {
        if (highway$frame.visible()) draw.call(gui, w, h);
    }

    @WrapOperation(method = "renderGameOverlay", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiIngame;renderVisionDim(IIF)V"))
    private void highway$dim(GuiIngame gui, int w, int h, float dim, Operation<Void> draw) {
        if (highway$frame.visible()) draw.call(gui, w, h, dim);
    }

    @WrapOperation(method = "renderGameOverlay", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiIngame;renderRunegateEffect(II)V"))
    private void highway$runegate(GuiIngame gui, int w, int h, Operation<Void> draw) {
        if (highway$frame.visible()) draw.call(gui, w, h);
    }

    @WrapOperation(method = "renderGameOverlay", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/GuiIngame;func_96136_a(Lnet/minecraft/ScoreObjective;IILnet/minecraft/FontRenderer;)V"))
    private void highway$score(GuiIngame gui, ScoreObjective score, int h, int w, FontRenderer font, Operation<Void> draw) {
        highway$frame.draw(SCOREBOARD_SIDEBAR, () -> draw.call(gui, score, h, w, font));
    }

    @Inject(method = "renderGameOverlay", at = @At(value = "FIELD", target = "Lnet/minecraft/GuiIngame;widgetsTexPath:Lnet/minecraft/ResourceLocation;"))
    private void highway$hotbar(CallbackInfo ci) {
        highway$frame.finish();
        highway$frame.draw(AFTER_CAMERA_DECORATIONS, () -> {});
        highway$frame.start(HOTBAR);
    }

    @Inject(method = "renderGameOverlay", at = @At(value = "FIELD", target = "Lnet/minecraft/GuiIngame;icons:Lnet/minecraft/ResourceLocation;", ordinal = 0))
    private void highway$crosshair(CallbackInfo ci) { highway$frame.crosshair(); }

    // These profiler calls are present even when profiling is disabled.
    @ModifyArg(method = {"renderGameOverlay", "func_110327_a"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Profiler;startSection(Ljava/lang/String;)V"))
    private String highway$start(String name) {
        highway$frame.section(name);
        return name;
    }

    @ModifyArg(method = "func_110327_a", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Profiler;endStartSection(Ljava/lang/String;)V"))
    private String highway$next(String name) {
        highway$frame.section(name);
        return name;
    }

    @Inject(method = {"renderGameOverlay", "func_110327_a"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Profiler;endSection()V"))
    private void highway$end(CallbackInfo ci) { highway$frame.endSection(); }

    // The player list section has no endSection in R196.
    @Inject(method = "renderGameOverlay", at = @At("RETURN"))
    private void highway$finish(CallbackInfo ci) { highway$frame.finish(); }

    @Inject(method = "renderGameOverlay", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glPushMatrix()V", ordinal = 2))
    private void highway$chatStart(CallbackInfo ci) { highway$frame.start(CHAT); }

    @Inject(method = "renderGameOverlay", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glPopMatrix()V", ordinal = 2, shift = At.Shift.AFTER))
    private void highway$chatEnd(CallbackInfo ci) { highway$frame.finish(); }

    @WrapWithCondition(method = "renderGameOverlay", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiNewChat;drawChat(I)V"))
    private boolean highway$chat(GuiNewChat chat, int counter) {
        return highway$frame.visible();
    }

    @WrapWithCondition(method = "renderGameOverlay", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiIngame;renderInventorySlot(IIIF)V"))
    private boolean highway$item(GuiIngame gui, int slot, int x, int y, float tick) {
        return highway$frame.visible();
    }

    @WrapWithCondition(method = {"renderGameOverlay", "func_110327_a", "renderBossHealth"}, expect = 30, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/GuiIngame;drawTexturedModalRect(IIIIII)V"))
    private boolean highway$icon(GuiIngame gui, int x, int y, int u, int v, int w, int h) {
        return highway$frame.visible();
    }

    @WrapWithCondition(method = "renderGameOverlay", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiIngame;drawRect(IIIII)V"))
    private boolean highway$rect(int x, int y, int right, int bottom, int color) {
        return highway$frame.visible();
    }

    @WrapOperation(method = "renderGameOverlay", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/FontRenderer;drawString(Ljava/lang/String;III)I"))
    private int highway$text(FontRenderer font, String text, int x, int y, int color, Operation<Integer> draw) {
        return highway$frame.visible() ? draw.call(font, text, x, y, color) : 0;
    }

    @WrapOperation(method = {"renderGameOverlay", "renderBossHealth"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/FontRenderer;drawStringWithShadow(Ljava/lang/String;III)I"))
    private int highway$shadow(FontRenderer font, String text, int x, int y, int color, Operation<Integer> draw) {
        return highway$frame.visible() ? draw.call(font, text, x, y, color) : 0;
    }
}
