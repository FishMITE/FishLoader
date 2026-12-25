package smoke;

import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.StatList;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;
import org.moddedmite.fishloader.builtin.HighwayExports;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.RegistryBootstrap;

public final class HighwayProbe {
    private HighwayProbe() {}

    public static void main(String[] args) throws Exception {
        Bootstrap.launch("smoke.HighwayProbe$Target", args, "server".equals(args[0]));
    }

    public static final class Target {
        public static void main(String[] args) throws Exception {
            if (args.length > 1 && "automatic".equals(args[1])) {
                checkAutomaticFreeze(args[0]);
                return;
            }
            if (args.length > 1 && "failure".equals(args[1])) {
                checkFactoryFailure();
                return;
            }
            // No prior game field access or legacy events should be required.
            if (BuiltInRegistries.BLOCK.getValue(Identifier.parse("stone")) == null) {
                throw new AssertionError("Empty registry on first lookup");
            }
            checkLoaders();
            checkGameSlots();
            reject(BuiltInRegistries::freeze);
            reject(BuiltInRegistries.BLOCK::freeze);
            // This JVM exits here. Exercise registration after bootstrap without modifying a world.
            if (Item.itemsList[5000] != null) throw new AssertionError("Occupied probe slot");
            var key = ResourceKey.create(Registries.ITEM, Identifier.parse("probe:custom_item"));
            ProbeItem item = Registry.register(BuiltInRegistries.ITEM, key, new ProbeItem());
            if (BuiltInRegistries.ITEM.byId(5000) != item || BuiltInRegistries.ITEM.getValue(key) != item
                    || BuiltInRegistries.ITEM.getId(item) != 5000) {
                throw new AssertionError("Incorrect custom item slot");
            }
            System.out.println("Highway custom item verified");
            if ("server".equals(args[0])) ModEntrypoints.initializeServer();
            else ModEntrypoints.initializeClient();
            StatList.nopInit();
            checkGameSlots();
            if (args.length > 1 && "corrupt".equals(args[1])) {
                Item.itemsList[5000] = null;
                try {
                    RegistryBootstrap.finish();
                    throw new AssertionError("Accepted a removed item");
                } catch (IllegalStateException expected) {
                    if (!expected.getMessage().contains("probe:custom_item")) throw expected;
                }
                Item.itemsList[5000] = item;
                reject(RegistryBootstrap::finish);
                reject(() -> new ProbeItem(6001));
                if (BuiltInRegistries.isFrozen()) throw new AssertionError("Published failed registry");
                System.out.println("Highway rejected corrupted registry");
                return;
            }
            checkSafeguards();
        }
    }

    /** Fixtures stop the actual game methods immediately after the expected freeze point. */
    public static final class StartupBoundary extends Error {}

    private static void checkAutomaticFreeze(String side) {
        try {
            if ("server".equals(side)) {
                net.minecraft.server.MinecraftServer.main(new String[0]);
            } else {
                ModEntrypoints.initializeClient();
                var dir = new java.io.File(".");
                new net.minecraft.Minecraft(new net.minecraft.Session("Probe", "test"), 800, 600, false,
                        false, dir, dir, dir, java.net.Proxy.NO_PROXY, "probe");
            }
            throw new AssertionError("Missing startup boundary fixture");
        } catch (StartupBoundary expected) {
            if (!BuiltInRegistries.isFrozen()) throw new AssertionError("Automatic registry freeze missing");
            checkGameSlots();
            reject(() -> new ProbeItem(6001));
            System.out.println("Highway automatic freeze verified on " + side);
        }
    }

    private static void checkFactoryFailure() {
        var first = Identifier.parse("probe:first");
        var second = Identifier.parse("probe:second");
        var batch = Highway.batch();
        var handle = batch.item(first, AutoItem::new);
        var failure = new IllegalStateException("Test factory failure");
        batch.item(second, () -> {
            new AutoItem();
            throw failure;
        });
        try {
            batch.register();
            throw new AssertionError("Failed construction was accepted");
        } catch (IllegalStateException expected) {
            if (expected != failure) throw expected;
        }
        if (BuiltInRegistries.ITEM.containsKey(first) || BuiltInRegistries.ITEM.containsKey(second)) {
            throw new AssertionError("Published a partial batch");
        }
        reject(handle::get);
        reject(AutoItem::new);
        reject(() -> Highway.registerItem(first, AutoItem::new));
        reject(RegistryBootstrap::finish);
        reject(() -> new ProbeItem(6001));
        System.out.println("Highway failed batch isolated");
    }

    private static void checkSafeguards() {
        var name = Identifier.parse("example:copper_ore");
        Block ore = BuiltInRegistries.BLOCK.getValue(name);
        Item form = BuiltInRegistries.ITEM.getValue(name);
        Item ingot = BuiltInRegistries.ITEM.getValue(Identifier.parse("example:copper_ingot"));
        if (ore.blockID < 256 || ore.blockID > 4095 || ore.blockID != form.itemID || ingot.itemID < 4096
                || ingot.itemID >= 32000 || ore.getItemStackLimit() != form.getItemStackLimit(0, 0)) {
            throw new AssertionError("Highway runtime slot or stack limit mismatch");
        }
        var items = BuiltInRegistries.ITEM;
        int coal = items.getIdOrThrow(items.getValue(Identifier.parse("example:coal")));
        int tin = items.getIdOrThrow(items.getValue(Identifier.parse("example:tin")));
        int zinc = items.getIdOrThrow(items.getValue(Identifier.parse("example:zinc")));
        if (!(coal < tin && tin < zinc)) throw new AssertionError("Wrong batch order");
        reject(() -> new ProbeItem(form.itemID));
        reject(() -> new ProbeItem(ingot.itemID));
        reject(AutoItem::new);
        reject(() -> Highway.registerItem(name, () -> { throw new AssertionError("Duplicate factory ran"); }));
        var batch = Highway.batch();
        var early = batch.item(Identifier.parse("probe:a"), () -> { throw new AssertionError("Early factory"); });
        reject(early::get);
        batch.item(name, AutoItem::new);
        reject(batch::register);
        if (Item.itemsList[form.itemID] != form || Item.itemsList[ingot.itemID] != ingot) {
            throw new AssertionError("Existing item overwritten");
        }
        var nested = Identifier.parse("probe:nested");
        Highway.registerItem(nested, () -> {
            reject(() -> Highway.registerItem(Identifier.parse("probe:inner"), AutoItem::new));
            reject(BuiltInRegistries.ITEM::freeze);
            reject(RegistryBootstrap::finish);
            reject(() -> Registry.register(BuiltInRegistries.ITEM, nested, ingot));
            var value = new AutoItem();
            reject(AutoItem::new);
            return value;
        });
        if (BuiltInRegistries.isFrozen()) throw new AssertionError("Premature freeze");
        RegistryBootstrap.finish();
        BuiltInRegistries.freeze();
        if (!BuiltInRegistries.isFrozen()) throw new AssertionError("Failed to freeze both registries");
        reject(() -> new ProbeItem(6001));
        reject(ProbeItem::new);
        reject(() -> Registry.register(items, "probe:late", ingot));
        reject(() -> Registry.register(BuiltInRegistries.BLOCK, "probe:late", ore));
        if (Item.itemsList[6001] != null || Item.itemsList[5000] != items.byId(5000)) {
            throw new AssertionError("Late numeric constructor modified a slot");
        }
        reject(() -> Highway.registerBlock(Identifier.parse("probe:frozen"), () -> {
            throw new AssertionError("Block factory ran after ITEM freeze");
        }));
        System.out.println("Highway registration safeguards verified");
    }

    private static void reject(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Expected registration failure");
        } catch (IllegalArgumentException | IllegalStateException expected) {
            // Expected.
        }
    }

    private static final class AutoItem extends Item {
        private AutoItem() { super("probe", 1); }
    }

    private static final class ProbeItem extends Item {
        private ProbeItem() {
            this(5000);
        }

        private ProbeItem(int slot) {
            super(slot - 256, "probe", 1);
        }
    }

    static void checkLoaders() throws ClassNotFoundException {
        ClassLoader game = HighwayProbe.class.getClassLoader();
        for (String name : HighwayExports.names().toList()) {
            var type = Class.forName(name, false, game);
            ClassLoader expected = HighwayExports.PARENT.contains(name) ? HighwayExports.class.getClassLoader() : game;
            if (type.getClassLoader() != expected) throw new AssertionError("Wrong class loader for " + name);
        }
    }

    static void checkGameSlots() {
        if (Block.blocksList.length != 4096 || Block.lightOpacity.length != 4096
                || Block.useNeighborBrightness.length != 4096 || Item.itemsList.length != 32000) {
            throw new AssertionError("Unexpected R196 runtime table capacity");
        }
        if (BuiltInRegistries.BLOCK.key() != Registries.BLOCK || BuiltInRegistries.ITEM.key() != Registries.ITEM) {
            throw new AssertionError("Mismatched registry keys");
        }
        var stone = Identifier.withDefaultNamespace("stone");
        var blocks = BuiltInRegistries.BLOCK;
        var items = BuiltInRegistries.ITEM;
        checkSlots(blocks, Block.blocksList);
        checkSlots(items, Item.itemsList);
        var shovel = ResourceKey.create(Registries.ITEM, Identifier.parse("mite:adamantium_shovel"));
        if (blocks.getValue(stone) != Block.stone || blocks.byId(0) != null
                || !(items.getValue(stone) instanceof ItemBlock form) || form.getBlock() != Block.stone
                || items.getValueOrThrow(shovel) != Item.shovelAdamantium
                || items.getResourceKey(Item.shovelAdamantium).orElseThrow() != shovel
                || items.getValue(Identifier.parse("bed")) != Item.bed
                || items.getValue(Identifier.parse("bed_block")) != Item.itemsList[Block.bed.blockID]) {
            throw new AssertionError("Highway built-in names do not match MITE");
        }
    }

    private static <T> void checkSlots(Registry<T> registry, T[] slots) {
        int count = 0;
        for (int id = 0; id < slots.length; id++) {
            T value = slots[id];
            if (value == null) continue;
            count++;
            var name = registry.getKey(value);
            if (name == null || registry.byId(id) != value || registry.getId(value) != id
                    || registry.getValue(name) != value) {
                throw new AssertionError("Incorrect binding in " + registry.key() + " at slot " + id);
            }
        }
        if (count != registry.size()) throw new AssertionError("Unexpected extra entries in " + registry.key());
        System.out.println("Highway verified " + registry.key().identifier() + " slots=" + count);
    }
}
