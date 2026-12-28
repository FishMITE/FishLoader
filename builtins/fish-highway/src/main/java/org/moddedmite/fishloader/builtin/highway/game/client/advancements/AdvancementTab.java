package org.moddedmite.fishloader.builtin.highway.game.client.advancements;

import java.util.*;
import net.minecraft.*;
import static net.minecraft.AchievementList.*;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition.Frame;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementPacks;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementSync;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** Both kinds of nodes share the canvas, but only MITE nodes use the legacy stat store. */
public record AdvancementTab(String title, List<Node> nodes, Node focus, ItemStack icon, Identifier background, Block tile) {
    public record Node(int x, int y, ItemStack icon, Achievement legacy, Identifier id, int total, List<Node> parents) {
        public Frame frame() {
            if (legacy != null) return legacy.getSpecial() ? Frame.CHALLENGE : Frame.TASK;
            return AdvancementPacks.definitions().get(id).display().frame();
        }

        public String title() {
            return legacy != null ? I18n.getString(legacy.getName()) : AdvancementPacks.definitions().get(id).title();
        }

        public String description() {
            return legacy != null ? legacy.getDescription() : AdvancementPacks.definitions().get(id).description();
        }
    }

    private record Category(String key, String en, String zh, ItemStack icon, String background, Block tile,
                            List<Achievement> starts) {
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
                new Category("story", "Minecraft", "Minecraft", new ItemStack(Block.grass), "stone", Block.stone,
                        List.of(openInventory)),
                new Category("nether", "Nether", "下界", new ItemStack(Block.netherBrick), "nether", Block.netherrack,
                        List.of(portalToNether)),
                new Category("end", "The End", "末地", new ItemStack(Block.whiteStone), "end", Block.whiteStone,
                        List.of(theEnd)),
                new Category("adventure", "Adventure", "冒险", new ItemStack(Item.emptyMap), "adventure", Block.cobblestoneMossy,
                        List.of(buildClub, explorer, seaworthy, wellRested, onARail, runegate, overkill)),
                new Category("husbandry", "Husbandry", "农牧业", new ItemStack(Block.hay), "husbandry", Block.dirt,
                        List.of(buildHoe, seeds, fishingRod, fineDining, killCow)));
        var owner = new IdentityHashMap<Achievement,Category>();
        for (var category : categories) for (var start : category.starts) owner.put(start, category);
        var branches = new IdentityHashMap<Achievement,List<Achievement>>();
        var rootsByPage = new LinkedHashMap<Category,List<Achievement>>();
        for (var category : categories) rootsByPage.put(category, new ArrayList<>());
        for (Object value : achievementList) {
            var a = (Achievement)value;
            if (!owner.containsKey(a)) owner.put(a, owner.getOrDefault(a.parentAchievement, categories.getFirst()));
        }
        for (Object value : achievementList) {
            var a = (Achievement)value;
            if (owner.get(a.parentAchievement) == owner.get(a))
                branches.computeIfAbsent(a.parentAchievement, k -> new ArrayList<>()).add(a);
            else rootsByPage.get(owner.get(a)).add(a);
        }
        var nativeNodes = new IdentityHashMap<Achievement,Node>();
        rootsByPage.forEach((category, starts) -> {
            if (starts.isEmpty()) return;
            var nodes = new ArrayList<Node>();
            for (var cell : AdvancementLayout.layout(starts, branches)) {
                var a = cell.key();
                var node = new Node(cell.x(), cell.y(), a.theItemStack, a, null, 1, new ArrayList<>());
                nodes.add(node);
                nativeNodes.put(a, node);
            }
            var focus = nativeNodes.getOrDefault(category.starts.getFirst(), nodes.getFirst());
            pages.add(new AdvancementTab(category.title(chinese), List.copyOf(nodes), focus,
                    category.icon, backgroundId(category.background), category.tile));
        });
        // Cross-page prerequisites still drive the native tooltip and unlock rules.
        nativeNodes.forEach((a, node) -> {
            if (nativeNodes.containsKey(a.parentAchievement)) node.parents.add(nativeNodes.get(a.parentAchievement));
            if (nativeNodes.containsKey(a.getSecondParent())) node.parents.add(nativeNodes.get(a.getSecondParent()));
        });

        var children = new HashMap<Identifier,List<Identifier>>();
        var roots = new ArrayList<Identifier>();
        AdvancementPacks.definitions().forEach((id, def) -> {
            // Exclude the whole unrevealed branch before layout, including its hitboxes and lines.
            if (def.display().hidden() && (progress == null || !progress.completed(id))) return;
            if (def.parent().isEmpty()) roots.add(id);
            else children.computeIfAbsent(def.parent().get(), key -> new ArrayList<>()).add(id);
        });
        for (var root : roots) pages.add(tree(root, children));
        return List.copyOf(pages);
    }

    public static ItemStack icon(Identifier id) {
        var def = AdvancementPacks.definitions().get(id);
        if (def.display().icon().isPresent()) return new ItemStack(ITEM.getValueOrThrow(def.display().icon().get()));
        var criterion = def.criteria().values().iterator().next();
        return new ItemStack(criterion.trigger().equals("minecraft:inventory_changed")
                ? ITEM.getValueOrThrow(criterion.target()) : CraftingPacks.result(criterion.target()));
    }

    private static AdvancementTab tree(Identifier root, Map<Identifier,List<Identifier>> children) {
        var nodes = new LinkedHashMap<Identifier,Node>();
        for (var cell : AdvancementLayout.layout(List.of(root), children)) {
            var id = cell.key();
            var def = AdvancementPacks.definitions().get(id);
            var parent = def.parent().map(nodes::get).orElse(null);
            nodes.put(id, new Node(cell.x(), cell.y(), icon(id),
                    null, id, def.requirements().size(), parent == null ? List.of() : List.of(parent)));
        }
        return new AdvancementTab(nodes.get(root).title(), List.copyOf(nodes.values()), nodes.get(root),
                nodes.get(root).icon(), AdvancementPacks.definitions().get(root).display().background()
                        .orElseGet(() -> backgroundId("stone")), Block.stone);
    }
}
