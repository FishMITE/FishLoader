package example;

import net.minecraft.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import org.moddedmite.fishloader.api.event.ModEvents;

public final class CutterClient implements net.fabricmc.api.ClientModInitializer {
    public void onInitializeClient() {
        var screens = DependentDeferredRegister.createMenuScreens("workshop");
        screens.registerScreen(CutterMenu.TYPE, Screen::new);
        screens.register(ModEvents.get("worldgen_example"));
    }

    static final class Screen extends AbstractContainerScreen<CutterMenu> {
        Screen(CutterMenu menu, InventoryPlayer inv, String title) { super(menu, inv, title); }
        public void initGui() {
            super.initGui();
            buttonList.add(new GuiButton(0, guiLeft + 58, guiTop + 53, 60, 20, "Start"));
        }
        protected void actionPerformed(GuiButton button) { sendMenuButton(button.id); }
        protected void drawGuiContainerBackgroundLayer(float partial, int x, int y) {
            drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ySize, 0xff363b40);
            for (Object value : menu.inventorySlots) {
                Slot slot = (Slot)value;
                int left = guiLeft + slot.xDisplayPosition, top = guiTop + slot.yDisplayPosition;
                drawRect(left - 1, top - 1, left + 17, top + 17, 0xff666b70);
            }
            var data = menu.stock.progress;
            int width = 48 * data.get(0) / Math.max(1, data.get(1));
            drawRect(guiLeft + 64, guiTop + 33, guiLeft + 112, guiTop + 40, 0xff171a1c);
            drawRect(guiLeft + 64, guiTop + 33, guiLeft + 64 + width, guiTop + 40, 0xffdf9348);
            fontRenderer.drawString(title, guiLeft + 8, guiTop + 8, 0xffffff);
        }
    }
}
