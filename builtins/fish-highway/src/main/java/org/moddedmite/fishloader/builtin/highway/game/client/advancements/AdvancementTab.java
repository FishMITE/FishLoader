package org.moddedmite.fishloader.builtin.highway.game.client.advancements;

import java.util.*;
import net.minecraft.*;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.resources.Identifier;
import net.minecraft.advancements.AdvancementType;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementData;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementSync;
import org.moddedmite.fishloader.builtin.highway.game.advancements.MiteAdvancements;

/** Personal progress and layout use advancement IDs. Only world-first records need native achievements. */
public record AdvancementTab(String title, List<Node> nodes, Node focus, ItemStack icon, Identifier background, Block tile) {
    public record Node(int x, int y, ItemStack icon, Achievement legacy, Identifier id, int total, List<Node> parents) {
        public AdvancementType frame() {
            return AdvancementData.current().entries().get(id).display().orElseThrow().type();
        }

        public String title() {
            return localized(AdvancementData.current().entries().get(id).display().orElseThrow().title());
        }

        public String description() {
            return localized(AdvancementData.current().entries().get(id).display().orElseThrow().description());
        }
    }

    private record Category(String key, String en, String zh, ItemStack icon, String background, Block tile,
                            String focus) {
        String title(boolean chinese) {
            String keyName = "advancements." + key + ".root.title";
            String localized = I18n.getString(keyName);
            return keyName.equals(localized) ? (chinese ? zh : en) : localized;
        }
    }

    public static List<AdvancementTab> create(boolean chinese) {
        return create(chinese, null);
    }

    private static Identifier backgroundId(String name) {
        return Identifier.withDefaultNamespace("gui/advancements/backgrounds/" + name);
    }

    public static List<AdvancementTab> create(boolean chinese, AdvancementSync progress) {
        var pages = new ArrayList<AdvancementTab>();
        var categories = List.of(
                new Category("story", "Minecraft", "Minecraft", new ItemStack(Block.grass), "stone", Block.stone, "open_inventory"),
                new Category("nether", "Nether", "下界", new ItemStack(Block.netherBrick), "nether", Block.netherrack, "portal_to_nether"),
                new Category("end", "The End", "末地", new ItemStack(Block.whiteStone), "end", Block.whiteStone, "the_end"),
                new Category("adventure", "Adventure", "冒险", new ItemStack(Item.emptyMap), "adventure", Block.cobblestoneMossy, "build_club"),
                new Category("husbandry", "Husbandry", "农牧业", new ItemStack(Block.hay), "husbandry", Block.dirt, "build_hoe"));
        var data = AdvancementData.current();
        var queue = new ArrayList<AdvancementNode>();
        data.manager().tree().roots().forEach(queue::add);
        var visible = new HashMap<Identifier,Identifier>();
        var parents = new HashMap<Identifier,Identifier>();
        var owners = new HashMap<Identifier,String>();
        var roots = new LinkedHashMap<String,List<Identifier>>();
        var children = new HashMap<Identifier,List<Identifier>>();
        for (int i = 0; i < queue.size(); i++) {
            var node = queue.get(i);
            var id = node.holder().id();
            var display = node.advancement().display();
            if (display.isPresent() && display.get().hidden() && (progress == null || !progress.completed(id))) continue;
            node.children().forEach(queue::add);
            var parent = node.advancement().parent().map(visible::get).orElse(null);
            if (display.isEmpty()) {
                if (parent != null) visible.put(id, parent);
                continue;
            }
            visible.put(id, id);
            String page = MiteAdvancements.migrated(id) ? id.getPath().split("/", 2)[0]
                    : parent == null ? id.toString() : owners.get(parent);
            owners.put(id, page);
            if (parent != null) parents.put(id, parent);
            if (page.equals(owners.get(parent))) children.computeIfAbsent(parent, k -> new ArrayList<>()).add(id);
            else roots.computeIfAbsent(page, k -> new ArrayList<>()).add(id);
        }
        roots.values().forEach(list -> list.sort(null));
        children.values().forEach(list -> list.sort(null));
        var nodes = new HashMap<Identifier,Node>();
        for (var category : categories) {
            var starts = roots.remove(category.key);
            if (starts == null) continue;
            var group = layout(starts, children, nodes);
            var focus = nodes.getOrDefault(Identifier.parse("mite:" + category.key + "/" + category.focus), group.getFirst());
            pages.add(new AdvancementTab(category.title(chinese), group, focus, category.icon, backgroundId(category.background), category.tile));
        }
        for (var starts : roots.values()) {
            var group = layout(starts, children, nodes);
            var root = group.getFirst();
            var background = data.entries().get(root.id).display().orElseThrow().background()
                    .map(net.minecraft.core.ClientAsset::id).orElseGet(() -> backgroundId("stone"));
            pages.add(new AdvancementTab(root.title(), group, root, root.icon, background, Block.stone));
        }
        parents.forEach((id, parent) -> nodes.get(id).parents.add(nodes.get(parent)));
        var table = nodes.get(Identifier.parse("mite:story/enchantments"));
        var emerald = nodes.get(Identifier.parse("mite:story/emeralds"));
        if (table != null && emerald != null && !table.parents.contains(emerald)) {
            // A pack can reparent emeralds under the table. Never add a cycle to the tooltip graph.
            var cursor = emerald.id;
            while (cursor != null && !cursor.equals(table.id)) cursor = parents.get(cursor);
            if (cursor == null) table.parents.add(emerald);
        }
        return List.copyOf(pages);
    }

    private static List<Node> layout(List<Identifier> starts, Map<Identifier,List<Identifier>> children, Map<Identifier,Node> nodes) {
        var result = new ArrayList<Node>();
        for (var cell : AdvancementLayout.layout(starts, children)) {
            var id = cell.key();
            var node = new Node(cell.x(), cell.y(), icon(id), MiteAdvancements.worldAchievement(id), id,
                    AdvancementData.current().entries().get(id).requirements().size(), new ArrayList<>());
            nodes.put(id, node);
            result.add(node);
        }
        return List.copyOf(result);
    }

    static String localized(net.minecraft.network.chat.Component text) {
        return text.getString(I18n::getString, AdvancementTab::keybind);
    }

    private static String keybind(String name) {
        var mc = Minecraft.getMinecraft();
        if (mc != null && mc.gameSettings != null && mc.gameSettings.keyBindings != null) {
            for (var binding : mc.gameSettings.keyBindings) {
                if (binding != null && name.equals(binding.keyDescription))
                    return GameSettings.getKeyDisplayString(binding.keyCode);
            }
        }
        return name;
    }

    public static ItemStack icon(Identifier id) {
        return AdvancementData.current().entries().get(id).display().orElseThrow().icon().create();
    }
}
