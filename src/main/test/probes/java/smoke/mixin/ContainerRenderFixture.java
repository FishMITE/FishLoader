package smoke.mixin;

import net.minecraft.GuiContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Keep the game's container layout and tooltip code, dropping only hardware state changes. */
@Mixin(value = GuiContainer.class, priority = 900)
public abstract class ContainerRenderFixture {
    private static final String TOOLTIP = "func_102021_a(Ljava/util/List;IIZ)V";

    @Redirect(method = {"drawScreen", TOOLTIP}, at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glDisable(I)V"))
    private void skipDisable(int cap) {}
    @Redirect(method = {"drawScreen", TOOLTIP}, at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glEnable(I)V"))
    private void skipEnable(int cap) {}
    @Redirect(method = {"drawScreen", TOOLTIP}, at = @At(value = "INVOKE", target = "Lnet/minecraft/RenderHelper;disableStandardItemLighting()V"))
    private void skipLightingOff() {}
    @Redirect(method = {"drawScreen", TOOLTIP}, at = @At(value = "INVOKE", target = "Lnet/minecraft/RenderHelper;enableStandardItemLighting()V"))
    private void skipLightingOn() {}
    @Redirect(method = "drawScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/RenderHelper;enableGUIStandardItemLighting()V"))
    private void skipGuiLighting() {}
    @Redirect(method = "drawScreen", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glPushMatrix()V"))
    private void skipPush() {}
    @Redirect(method = "drawScreen", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glPopMatrix()V"))
    private void skipPop() {}
    @Redirect(method = "drawScreen", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glTranslatef(FFF)V"))
    private void skipTranslate(float x, float y, float z) {}
    @Redirect(method = "drawScreen", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glColor4f(FFFF)V"))
    private void skipColor(float r, float g, float b, float a) {}
    @Redirect(method = "drawScreen", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glGetBoolean(I)Z"))
    private boolean skipQuery(int cap) { return false; }
    @Redirect(method = "drawScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/OpenGlHelper;setLightmapTextureCoords(IFF)V"))
    private void skipLightmap(int unit, float x, float y) {}
}
