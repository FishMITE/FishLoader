package smoke;

import net.minecraft.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

/** Opt-in, headless registration benchmark. No reserved slots or texture loading. */
public final class HighwayCapacityProbe {
    public static void main(String[] args) throws Exception {
        if (Boolean.getBoolean("probe.capacityTags")) {
            int count = Integer.parseInt(args[1]);
            var root = java.nio.file.Files.createTempDirectory(java.nio.file.Path.of("."), "tag-pack-").toAbsolutePath();
            java.nio.file.Files.writeString(root.resolve("fish.mod.json"),
                    """
                    {"schemaVersion":1,"id":"capacity_tags","version":"1.0.0"}
                    """);
            var folder = java.nio.file.Files.createDirectories(root.resolve("data/capacity/tags/item"));
            try (var writer = java.nio.file.Files.newBufferedWriter(folder.resolve("ingots.json"))) {
                writer.write("{\"values\":[");
                for (int i = 0; i < count; i++) {
                    if (i > 0) writer.write(',');
                    writer.write("\"capacity:ingot_" + i + "\"");
                }
                writer.write("]}");
            }
            System.setProperty("fabric.addMods", root.toString());
        }
        Bootstrap.launch("smoke.HighwayCapacityProbe$Target", args, true);
    }

    private static final class Ore extends Block {
        Ore() { super(Material.stone, new BlockConstants()); }
    }

    private static final class Ingot extends Item {
        Ingot() { super("ingot", 1); }
    }

    public static final class Target {
        private static long heap() {
            System.gc();
            return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        }

        private static void register(int blocks, int items) {
            var batch = Highway.batch();
            for (int i = 0; i < blocks; i++) batch.block(Identifier.parse("capacity:ore_" + i), Ore::new);
            for (int i = 0; i < items; i++) batch.item(Identifier.parse("capacity:ingot_" + i), Ingot::new);
            batch.register();
        }

        public static void main(String[] args) {
            int blocks = Integer.parseInt(args[0]), items = Integer.parseInt(args[1]);
            if (blocks < 0 || items < 0) throw new IllegalArgumentException("Negative count");
            ModEntrypoints.initializeServer();
            StatList.nopInit();
            long before = heap();
            long start = System.nanoTime();
            register(blocks, items);
            long registered = System.nanoTime();
            BuiltInRegistries.freeze();
            long frozen = System.nanoTime();
            long after = heap();
            var tag = net.minecraft.tags.TagKey.create(BuiltInRegistries.ITEM.key(), Identifier.parse("capacity:ingots"));
            boolean tagged = Boolean.getBoolean("probe.capacityTags");
            if (tagged && BuiltInRegistries.ITEM.getTag(tag).orElseThrow().size() != items)
                throw new AssertionError("Tag size mismatch");
            if (items > 0) {
                var ref = BuiltInRegistries.ITEM.getHolder(Identifier.parse("capacity:ingot_0")).orElseThrow();
                int hits = 0;
                long query = System.nanoTime();
                for (int i = 0; i < 1_000_000; i++) if (ref.is(tag)) hits++;
                long elapsed = System.nanoTime() - query;
                if (hits != (tagged ? 1_000_000 : 0)) throw new AssertionError("Tag query mismatch");
                System.out.println("Highway tagged=" + tagged + " millionQueriesMs=" + elapsed / 1e6);
            }
            int highest = 0;
            for (int i = 0; i < blocks; i++) {
                var key = Identifier.parse("capacity:ore_" + i);
                var block = BuiltInRegistries.BLOCK.getValue(key);
                var form = Highway.getBlockItem(block).orElseThrow();
                if (!(block instanceof Ore) || Block.blocksList[block.blockID] != block || form.getBlock() != block
                        || BuiltInRegistries.ITEM.getValue(key) != form || Item.itemsList[form.itemID] != form)
                    throw new AssertionError(key);
                highest = Math.max(highest, block.blockID);
            }
            for (int i = 0; i < items; i++) {
                var key = Identifier.parse("capacity:ingot_" + i);
                var item = BuiltInRegistries.ITEM.getValue(key);
                if (!(item instanceof Ingot) || Item.itemsList[item.itemID] != item
                        || BuiltInRegistries.ITEM.wrapAsHolder(item).is(tag) != tagged) throw new AssertionError(key);
            }
            System.out.println(String.format(java.util.Locale.ROOT,
                    "Highway blocks=%d standaloneItems=%d forms=%d highestBlock=%d arrays=%d/%d registerMs=%.2f freezeMs=%.2f heapDeltaMiB=%.2f",
                    blocks, items, blocks, highest, Block.blocksList.length, Item.itemsList.length,
                    (registered - start) / 1e6, (frozen - registered) / 1e6, (after - before) / 1048576.0));
        }
    }
}
