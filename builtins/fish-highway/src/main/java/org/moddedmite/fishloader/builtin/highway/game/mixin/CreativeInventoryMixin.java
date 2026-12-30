package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.events.TooltipContext;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjglx.opengl.Display;
import org.moddedmite.fishloader.builtin.highway.game.client.creativetab.ClientCreativeTabs;
import org.moddedmite.fishloader.builtin.highway.game.client.creativetab.CreativeTabStrip;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

import static org.moddedmite.fishloader.builtin.highway.game.client.creativetab.CreativeTabStrip.*;

@Mixin(GuiContainerCreative.class)
public abstract class CreativeInventoryMixin extends InventoryEffectRenderer {
    @Shadow private static int selectedTabIndex;
    @Shadow private GuiTextField searchField;
    @Shadow protected abstract void updateCreativeSearch();
    @Unique private long highway$tagGeneration;

    @Inject(method = "updateScreen", at = @At("TAIL"))
    private void highway$refreshTags(CallbackInfo ci) {
        if (highway$tagGeneration == ClientCreativeTabs.tagGeneration()) return;
        highway$tagGeneration = ClientCreativeTabs.tagGeneration();
        highway$catalogue = ClientCreativeTabs.current();
        if (selectedTabIndex == CreativeTabs.tabAllSearch.getTabIndex()) updateCreativeSearch();
    }

    // Match the lifetime of vanilla's selected tab, without carrying a drag or animation across screens.
    @Unique private static double highway$savedTabOffset;
    @Unique private ClientCreativeTabs highway$catalogue;
    @Unique private CreativeTabStrip highway$tabs;
    @Unique private long highway$lastFrame;
    @Unique private int highway$hover;

    protected CreativeInventoryMixin(Container container) { super(container); }

    @Unique private static boolean highway$fixed(CreativeTabs tab) {
        return tab == CreativeTabs.tabAllSearch || tab == CreativeTabs.tabInventory;
    }

    @Inject(method = "initGui", at = @At("HEAD"))
    private void highway$init(CallbackInfo ci) {
        var next = ClientCreativeTabs.current();
        if (next == highway$catalogue) return;
        highway$catalogue = next;
        highway$tabs = next.strip(highway$tabs == null ? highway$savedTabOffset : highway$tabs.offset());
        selectedTabIndex = next.restore(selectedTabIndex);
    }

    @Redirect(method = "setCurrentCreativeTab", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/CreativeTabs;displayAllReleventItems(Ljava/util/List;)V"))
    private void highway$populate(CreativeTabs tab, List<ItemStack> items) {
        if (highway$fixed(tab)) tab.displayAllReleventItems(items);
        else highway$catalogue.populate(tab, items);
    }

    // Replace only the two enumeration loops. Vanilla still matches localized tooltips and resets scroll.
    @Redirect(method = "updateCreativeSearch", at = @At(value = "INVOKE", target = "Ljava/util/List;clear()V"))
    private void highway$search(List<ItemStack> items) {
        items.clear();
        highway$catalogue.populateSearch(items);
        var query = searchField.getText().toLowerCase(java.util.Locale.ROOT);
        if (query.startsWith("#")) {
            var filter = query.substring(1);
            items.removeIf(stack -> net.minecraft.core.registries.BuiltInRegistries.ITEM.wrapAsHolder(stack.getItem())
                    .tags().noneMatch(key -> key.location().toString().contains(filter)));
        }
    }

    @ModifyExpressionValue(method = "updateCreativeSearch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/GuiTextField;getText()Ljava/lang/String;"))
    private String highway$tagSearch(String query) {
        return query.startsWith("#") ? "" : query;
    }

    @ModifyExpressionValue(method = "updateCreativeSearch", at = @At(value = "FIELD",
            target = "Lnet/minecraft/Item;itemsList:[Lnet/minecraft/Item;"))
    private Item[] highway$skipItems(Item[] original) { return new Item[0]; }

    @ModifyExpressionValue(method = "updateCreativeSearch", at = @At(value = "FIELD",
            target = "Lnet/minecraft/Enchantment;enchantmentsList:[Lnet/minecraft/Enchantment;"))
    private Enchantment[] highway$skipBooks(Enchantment[] original) { return new Enchantment[0]; }

    @WrapMethod(method = "drawItemStackTooltip(Lnet/minecraft/ItemStack;II)V")
    private void highway$creativeTooltip(ItemStack stack, int x, int y, Operation<Void> original) {
        ((TooltipContext)this).highway$withItem(stack, null, () -> original.call(stack, x, y));
    }

    @ModifyExpressionValue(method = "drawItemStackTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Item;getCreativeTab()Lnet/minecraft/CreativeTabs;"))
    private CreativeTabs highway$category(CreativeTabs original, ItemStack stack, int x, int y) {
        return highway$catalogue.category(stack);
    }

    @Inject(method = "onGuiClosed", at = @At("HEAD"))
    private void highway$rememberScroll(CallbackInfo ci) {
        if (highway$tabs != null) highway$savedTabOffset = highway$tabs.offset();
    }

    @Inject(method = "setCurrentCreativeTab", at = @At("HEAD"))
    private void highway$reveal(CreativeTabs tab, CallbackInfo ci) {
        // initGui temporarily sets the index to -1 while restoring the previous selection.
        if (selectedTabIndex >= 0) highway$tabs.reveal(tab.getTabIndex());
    }

    @ModifyExpressionValue(method = "handleMouseInput", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/input/Mouse;getEventDWheel()I"))
    private int highway$scroll(int delta) {
        if (delta == 0) return 0;
        int x = Mouse.getEventX() * width / mc.displayWidth;
        int y = height - 1 - Mouse.getEventY() * height / mc.displayHeight;
        return highway$tabs.scroll(x - guiLeft, y - guiTop, delta);
    }

    // Vanilla calls this with container-relative coordinates on both press and release.
    @Inject(method = "func_74232_a", at = @At("HEAD"), cancellable = true)
    private void highway$hit(CreativeTabs tab, int x, int y, CallbackInfoReturnable<Boolean> result) {
        if (highway$fixed(tab)) return;
        result.setReturnValue(highway$tabs.hit(x, y) == tab.getTabIndex());
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void highway$press(int x, int y, int button, CallbackInfo ci) {
        // Clicks on the strip must not drop carried stacks outside the container.
        if (highway$tabs.press(x - guiLeft, y - guiTop, button)) ci.cancel();
    }

    @Override protected void mouseClickMove(int x, int y, int button, long time) {
        if (!highway$tabs.drag(y - guiTop, button)) super.mouseClickMove(x, y, button, time);
    }

    @Inject(method = "mouseMovedOrUp", at = @At("HEAD"), cancellable = true)
    private void highway$release(int x, int y, int button, CallbackInfo ci) {
        if (highway$tabs.consumeRelease(x - guiLeft, y - guiTop, button)) ci.cancel();
    }

    @Inject(method = "renderCreativeInventoryHoveringText", at = @At("HEAD"), cancellable = true)
    private void highway$tooltip(CreativeTabs tab, int x, int y, CallbackInfoReturnable<Boolean> result) {
        if (highway$fixed(tab)) return;
        boolean hovered = highway$tabs.hit(x - guiLeft, y - guiTop) == tab.getTabIndex();
        if (hovered) drawCreativeTabHoveringText(highway$catalogue.tooltip(tab), x, y);
        result.setReturnValue(hovered);
    }

    @Inject(method = "drawGuiContainerBackgroundLayer", at = @At("HEAD"))
    private void highway$hover(float partial, int x, int y, CallbackInfo ci) {
        long now = Minecraft.getSystemTime();
        highway$tabs.advance(Math.clamp(now - highway$lastFrame, 0, 250));
        highway$lastFrame = now;
        highway$hover = highway$tabs.hit(x - guiLeft, y - guiTop);
    }

    @Inject(method = "renderCreativeTab", at = @At("HEAD"), cancellable = true)
    private void highway$drawTab(CreativeTabs tab, CallbackInfo ci) {
        if (highway$fixed(tab)) return;
        ci.cancel();
        int index = tab.getTabIndex();
        int top = highway$tabs.y(index);
        if (top + PITCH <= TOP || top >= BOTTOM) return;
        boolean clip = top < TOP || top + PITCH > BOTTOM;
        if (clip) {
            int w = Display.isVulkan() ? Display.getWidth() : Display.getFramebufferWidth();
            int h = Display.isVulkan() ? Display.getHeight() : Display.getFramebufferHeight();
            int low = Math.round((height - guiTop - BOTTOM) * (float) h / height);
            int high = Math.round((height - guiTop - TOP) * (float) h / height);
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(0, low, w, high - low);
        }
        try {
            highway$drawIcon(tab, guiTop + top, index == selectedTabIndex);
        } finally {
            if (clip) GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }

    @Unique private void highway$drawIcon(CreativeTabs tab, int y, boolean active) {
        int x = guiLeft - TAB_WIDTH + (active ? 0 : 2);
        int top = y + 1, bottom = y + PITCH - 1;
        int right = guiLeft + (active ? 1 : 0);
        int face = active ? 0xffc6c6c6 : highway$hover == tab.getTabIndex() ? 0xffaeaeae : 0xff8b8b8b;
        GL11.glDisable(GL11.GL_LIGHTING);
        drawRect(x + 1, top, right, bottom, 0xff000000);
        drawRect(x, top + 1, right, bottom - 1, 0xff000000);
        drawRect(x + 1, top + 1, right, bottom - 1, 0xff555555);
        drawRect(x + 1, top + 1, right, bottom - 2, 0xffffffff);
        drawRect(x + 2, top + 2, right, bottom - 2, face);
        if (active) drawRect(right, top + 2, guiLeft + 3, bottom - 1, face);

        GL11.glColor4f(1, 1, 1, 1);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        float previous = itemRenderer.zLevel;
        try {
            itemRenderer.zLevel = 100;
            var icon = highway$catalogue.icon(tab.getTabIndex());
            int iconX = x + (TAB_WIDTH - 16) / 2;
            int iconY = y + (PITCH - 16) / 2;
            itemRenderer.renderItemAndEffectIntoGUI(fontRenderer, mc.getTextureManager(), icon, iconX, iconY);
            itemRenderer.renderItemOverlayIntoGUI(fontRenderer, mc.getTextureManager(), icon, iconX, iconY);
        } finally {
            itemRenderer.zLevel = previous;
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glColor4f(1, 1, 1, 1);
        }
    }

    @Inject(method = "drawGuiContainerBackgroundLayer", at = @At("RETURN"))
    private void highway$scrollbar(float partial, int x, int y, CallbackInfo ci) {
        if (highway$tabs.thumbHeight() == HEIGHT) return;
        int left = guiLeft - WIDTH;
        int top = guiTop + highway$tabs.thumbY();
        int bottom = top + highway$tabs.thumbHeight();
        GL11.glDisable(GL11.GL_LIGHTING);
        drawRect(left, guiTop + TOP, left + TRACK, guiTop + BOTTOM, 0xff111111);
        drawRect(left + 1, guiTop + TOP + 1, left + TRACK - 1, guiTop + BOTTOM - 1, 0xff474747);
        drawRect(left + 1, top + 1, left + TRACK - 1, bottom - 1, 0xffbcbcbc);
        drawRect(left + 1, top + 1, left + 2, bottom - 2, 0xffeeeeee);
        GL11.glColor4f(1, 1, 1, 1);
    }
}
