package smoke;

import net.minecraft.*;
import java.nio.ByteBuffer;
import net.minecraft.resources.Identifier;
import net.minecraft.advancements.AdvancementType;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementData;
import org.moddedmite.fishloader.builtin.highway.game.client.advancements.AdvancementToast;
import org.moddedmite.fishloader.builtin.highway.game.client.advancements.AdvancementTab;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementSync;

final class AdvancementScreenChecks extends GuiAchievements {
    AdvancementScreenChecks() { super(null); }
    // No live client player in the probe. Supply the visible multiplayer mode button.
    @Override public void updateViewModeButtonState() {
        for (Object b : buttonList) if (((GuiButton)b).id == 2) ((GuiButton)b).drawButton = true;
    }

    static void verify() {
        if (!AdvancementSync.Connection.class.isAssignableFrom(NetClientHandler.class))
            throw new AssertionError("Missing connection progress");
        new GuiAchievement(null);
        var tabs = AdvancementTab.create(false);
        var nativeTree = tabs.getFirst();
        var nativeNodes = tabs.subList(0, 5).stream().flatMap(t -> t.nodes().stream()).toList();
        if (tabs.size() != 6 || !tabs.subList(0, 5).stream().map(t -> t.nodes().size()).toList().equals(java.util.List.of(27, 7, 2, 9, 17))
                || nativeNodes.stream().map(AdvancementTab.Node::id).filter(java.util.Objects::nonNull).distinct().count() != 62
                || nativeNodes.stream().map(AdvancementTab.Node::legacy).distinct().count() != nativeNodes.size()
                || !nativeTree.focus().id().equals(Identifier.parse("mite:story/open_inventory"))) throw new AssertionError("MITE page");
        int dual = 0;
        for (var tab : tabs.subList(0, 5)) {
            if (tab.icon() == null || tab.nodes().isEmpty() || tab.nodes().stream().map(n -> n.x() + "," + n.y())
                    .distinct().count() != tab.nodes().size()) throw new AssertionError("Tab layout " + tab.title());
        }
        for (var node : nativeNodes) {
            var a = node.legacy();
            if (a.hasSecondParent()) dual++;
            if (!java.util.Objects.equals(node.id(), org.moddedmite.fishloader.builtin.highway.game.advancements.MiteAdvancements.id(a))
                    || node.icon().getItem() != a.theItemStack.getItem() || node.x() % 28 != 0
                    || node.parents().size() != (a.parentAchievement == null ? 0 : 1) + (a.hasSecondParent() ? 1 : 0))
                throw new AssertionError("Lost MITE node " + a.getName());
        }
        if (dual != 1 || !nativeNodes.stream().filter(n -> n.id().getPath().equals("story/enchantments"))
                .findFirst().orElseThrow().parents().stream().map(n -> n.id().getPath()).toList()
                .equals(java.util.List.of("story/diamonds", "story/emeralds"))) throw new AssertionError("Table paths");
        var mod = tabs.getLast();
        if (mod.nodes().size() != 1 || !mod.background().toString().equals("example:block/copper_ore")
                || mod.icon().getItem() != Item.ingotIron || mod.focus().frame() != AdvancementType.GOAL)
            throw new AssertionError("Custom tab or hidden node");
        var sync = new AdvancementSync();
        int root = AdvancementData.current().ids().indexOf(Identifier.parse("example:copper"));
        int child = AdvancementData.current().ids().indexOf(Identifier.parse("example:craft"));
        sync.receive(new Packet250CustomPayload("fish:advancements", ByteBuffer.allocate(16)
                .putInt(root).putInt(Integer.MIN_VALUE | 1).putInt(child).putInt(1).array()));
        if (AdvancementTab.create(false, sync).getLast().nodes().size() != 1) throw new AssertionError("Partial reveal");
        var toast = new AdvancementToast();
        if (!toast.update(sync, 100) || !toast.update(sync, 4900) || toast.update(sync, 5100))
            throw new AssertionError("Toast lifetime");
        sync.receive(new Packet250CustomPayload("fish:advancements", ByteBuffer.allocate(8).putInt(child).putInt(2).array()));
        mod = AdvancementTab.create(false, sync).getLast();
        if (toast.update(sync, 5200) || mod.nodes().getLast().frame() != AdvancementType.CHALLENGE
                || mod.nodes().size() != 2 || !mod.title().equals("Copper") || mod.nodes().getLast().parents().getFirst() != mod.focus()
                || mod.nodes().getLast().total() != 2 || mod.nodes().getLast().icon().getItem() != Item.diamond)
            throw new AssertionError("Mod page");
        var gui = new AdvancementScreenChecks();
        for (int width : new int[]{320, 854}) {
            gui.width = width;
            gui.height = 240;
            gui.initGui();
            var done = (GuiButton)gui.buttonList.get(0);
            var mode = (GuiButton)gui.buttonList.get(1);
            if (mode.xPosition != width / 2 - 142 || !done.drawButton || !mode.drawButton
                    || done.xPosition != mode.xPosition + 84 || done.yPosition != 214 || mode.yPosition != 214)
                throw new AssertionError("MITE controls");
            gui.updateScreen();
            int left = (width - 252) / 2;
            for (int i = 1; i < 5; i++) {
                gui.mouseClicked(left + 14 + 32 * i, 35, 0);
                if (!mode.drawButton) throw new AssertionError("Native mode missing on tab " + i);
            }
            gui.mouseClicked(left + 14 + 32 * 5, 35, 0);
            if (mode.drawButton || done.xPosition != width / 2 - 100 || !done.drawButton
                    || !done.mousePressed(null, done.xPosition + 199, 233) || done.mousePressed(null, done.xPosition + 200, 233))
                throw new AssertionError("Mod view should have a centered Done button");
            gui.mouseClicked(width / 2, 100, 0);
            gui.mouseClickMove(-1000, 1000, 0, 10);
            gui.mouseMovedOrUp(-1000, 1000, 0);
            gui.mouseClicked(left + 14, 35, 0);
            if (!mode.drawButton) throw new AssertionError("Return to MITE");
        }
        System.out.println("Unified achievements verified " + nativeNodes.size() + " dual " + dual);
    }
}
