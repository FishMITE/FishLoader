package smoke;

import net.minecraft.CreativeTabs;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import org.moddedmite.fishloader.builtin.highway.game.client.creativetab.ClientCreativeTabs;
import org.moddedmite.fishloader.builtin.highway.game.client.creativetab.CreativeTabOrder;
import org.moddedmite.fishloader.builtin.highway.game.client.creativetab.CreativeTabStrip;

import java.util.ArrayList;
import java.util.List;

import static net.minecraft.core.registries.BuiltInRegistries.*;
import static org.moddedmite.fishloader.builtin.highway.game.client.creativetab.CreativeTabStrip.*;

final class CreativeTabChecks {
    static void verify() {
        verifyOrder();
        verifyCatalogue();
        var tabs = new CreativeTabStrip(12, 5, 11, 0);
        checkWindow(tabs, 0, 1, 2, 3, 4);
        if (tabs.hit(-WIDTH, TOP) != NONE || tabs.hit(0, TOP) != NONE || tabs.hit(-10, BOTTOM) != NONE
                || tabs.scroll(10, TOP, -120) != -120 || tabs.scroll(-10, TOP, -60) != 0)
            throw new AssertionError("Creative tab bounds or wheel routing");
        tabs.advance(16);
        if (tabs.y(0) >= TOP || tabs.y(0) <= TOP - PITCH / 2) throw new AssertionError("Wheel did not ease");
        var reopened = new CreativeTabStrip(12, 5, 11, tabs.offset());
        reopened.advance(250);
        if (reopened.offset() != tabs.offset() || reopened.thumbY() != tabs.thumbY())
            throw new AssertionError("Reopening resumed the previous wheel animation");
        tabs.advance(250);
        if (tabs.hit(-10, TOP + PITCH / 2 - 1) != 0 || tabs.hit(-10, TOP + PITCH / 2) != 1)
            throw new AssertionError("Fractional scroll hit mismatch");
        tabs.scroll(-10, TOP, -60);
        tabs.advance(250);
        checkWindow(tabs, 1, 2, 3, 4, 6);

        if (!tabs.press(-10, 100, 0) || !tabs.drag(83, 0) || tabs.y(1) != TOP - 17
                || tabs.hit(-10, 83) != NONE || !tabs.consumeRelease(-10, 100, 0))
            throw new AssertionError("Dragging a category should not select it");
        if (!tabs.press(-10, 100, 0) || tabs.consumeRelease(-10, 99, 0))
            throw new AssertionError("Click lost to small pointer movement");

        tabs.press(-WIDTH, tabs.thumbY() + 4, 0);
        if (!tabs.consumeRelease(5, BOTTOM + 5, 0) || tabs.thumbY() + tabs.thumbHeight() != BOTTOM)
            throw new AssertionError("Scrollbar release outside the strip");
        tabs.reveal(5);
        tabs.reveal(11);
        checkWindow(tabs, 6, 7, 8, 9, 10);
        tabs.reveal(0);
        checkWindow(tabs, 0, 1, 2, 3, 4);

        var extra = new CreativeTabStrip(19, 5, 11, 0);
        extra.scroll(-10, TOP, -2400);
        extra.advance(250);
        checkWindow(extra, 14, 15, 16, 17, 18);
        checkWindow(new CreativeTabStrip(12, 5, 11, extra.offset()), 6, 7, 8, 9, 10);
    }

    private static void verifyOrder() {
        var registry = new MappedRegistry<>(Registries.CREATIVE_MODE_TAB);
        CreativeModeTabs.bootstrap(registry);
        Registry.register(registry, "test:last", CreativeModeTab.builder()
                .title("last").icon(() -> new ItemStack(Item.stick)).build());
        Registry.register(registry, "test:first", CreativeModeTab.builder()
                .title("first").icon(() -> new ItemStack(Item.diamond))
                .withTabsAfter(CreativeModeTabs.BUILDING_BLOCKS).build());
        var order = CreativeTabOrder.sort(registry);
        if (order.getFirst() != 13 || order.getLast() != 12) throw new AssertionError("Tab order " + order);
        Registry.register(registry, "test:cycle", CreativeModeTab.builder()
                .title("cycle").icon(() -> new ItemStack(Item.stick))
                .withTabsBefore(CreativeModeTabs.COMBAT).withTabsAfter(CreativeModeTabs.TOOLS_AND_UTILITIES).build());
        try {
            CreativeTabOrder.sort(registry);
            throw new AssertionError("Accepted cyclic tab order");
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().contains("test:cycle")) throw expected;
        }
    }

    private static void verifyCatalogue() {
        var chip = ITEM.getValueOrThrow(Identifier.parse("example:new_chip"));
        var salt = ITEM.getValueOrThrow(Identifier.parse("example:salt_crystal"));
        var rock = ITEM.getValueOrThrow(Identifier.parse("example:new_rock"));
        int id = CREATIVE_MODE_TAB.getIdOrThrow(CREATIVE_MODE_TAB.getValueOrThrow(Identifier.parse("example:machines")));
        var nativeTabs = CreativeTabs.creativeTabArray;
        if (id < 12 || nativeTabs.length != CREATIVE_MODE_TAB.size() || nativeTabs[5] != CreativeTabs.tabAllSearch
                || nativeTabs[11] != CreativeTabs.tabInventory || nativeTabs[id].getTabIconItem() != chip)
            throw new AssertionError("Creative tab binding");
        var catalogue = ClientCreativeTabs.current();
        var strip = catalogue.strip(Double.MAX_VALUE);
        checkWindow(strip, 7, id, 8, 9, 10);
        if (strip.y(id + 1) + PITCH > TOP || catalogue.restore(id + 1) != 0)
            throw new AssertionError("Search-only tab must be hidden");
        var stacks = new ArrayList<ItemStack>();
        catalogue.populate(nativeTabs[id], stacks);
        var ore = ITEM.getValueOrThrow(Identifier.parse("example:new_ore"));
        if (!stacks.stream().map(ItemStack::getItem).toList().equals(List.of(Item.diamond, chip, ore, salt, chip, chip))
                || stacks.get(4).stackTagCompound.getInteger("sample") != 1)
            throw new AssertionError("Creative event order, block form or NBT snapshot " + stacks);
        stacks.get(1).stackSize = 0;
        stacks.clear();
        catalogue.populate(nativeTabs[id], stacks);
        if (stacks.get(1).stackSize != 1) throw new AssertionError("Slot mutated cached creative item");
        stacks.clear();
        catalogue.populate(CreativeTabs.tabTools, stacks);
        if (stacks.stream().noneMatch(s -> s.getItem() == chip)) throw new AssertionError("Missing tools contribution");
        stacks.clear();
        catalogue.populateSearch(stacks);
        if (stacks.stream().filter(s -> s.getItem() == chip).count() != 3
                || stacks.stream().anyMatch(s -> s.getItem() == salt || s.stackSize != 1)
                || stacks.stream().noneMatch(s -> s.getItem() == rock)
                || stacks.stream().noneMatch(s -> s.getItem() == Item.enchantedBook))
            throw new AssertionError("Creative search visibility or deduplication");
        if (ClientCreativeTabs.current() != catalogue) throw new AssertionError("Lost creative cache");
        ClientCreativeTabs.invalidate();
        if (ClientCreativeTabs.current() == catalogue) throw new AssertionError("Stale creative cache");
    }

    private static void checkWindow(CreativeTabStrip tabs, int... indices) {
        if (indices.length * PITCH != HEIGHT) throw new AssertionError("Unexpected number of visible tabs");
        for (int row = 0; row < indices.length; row++) {
            int y = TOP + row * PITCH;
            if (tabs.y(indices[row]) != y || tabs.hit(-10, y + 10) != indices[row])
                throw new AssertionError("Creative tab hit mismatch at row " + row);
        }
    }
}
