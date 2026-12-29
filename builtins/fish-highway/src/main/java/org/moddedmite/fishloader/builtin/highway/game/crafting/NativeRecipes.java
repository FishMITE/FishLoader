package org.moddedmite.fishloader.builtin.highway.game.crafting;

import java.util.*;
import net.minecraft.CraftingManager;
import net.minecraft.FurnaceRecipes;
import net.minecraft.IRecipe;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.resources.Identifier;

/** Journal the R196 RecipeHelper writes. Only the server thread may switch the installed set. */
public final class NativeRecipes {
    NativeRecipes() {}

    public interface Access {
        boolean highway$product();
        float highway$difficulty();
        List<Object> highway$products();
        void highway$restore(boolean product, float difficulty);
    }

    private record Before(IRecipe[] recipes, int count, List<Object> products, boolean product, float difficulty) {
        static Before capture(Item item) {
            var access = (Access)item;
            return new Before(item.recipes.clone(), item.num_recipes, new ArrayList<>(access.highway$products()),
                    access.highway$product(), access.highway$difficulty());
        }

        void restore(Item item) {
            item.recipes = recipes.clone();
            item.num_recipes = count;
            var access = (Access)item;
            access.highway$products().clear();
            access.highway$products().addAll(products);
            access.highway$restore(product, difficulty);
        }
    }

    // Constructors append to both indexes. Save the actual objects, so closing a world can
    // reattach the startup recipes without running constructors or overwriting unrelated writes.
    private record Delta(Before before, List<IRecipe> recipes, List<Object> products, boolean product, float difficulty) {
        static Delta capture(Item item, Before before) {
            var access = (Access)item;
            var products = access.highway$products();
            return new Delta(before, List.of(Arrays.copyOfRange(item.recipes, before.count, item.num_recipes)),
                    List.copyOf(products.subList(before.products.size(), products.size())),
                    access.highway$product(), access.highway$difficulty());
        }

        void remove(Item item, Map<IRecipe,Identifier> owned) {
            int n = 0;
            for (int i = 0; i < item.num_recipes; i++)
                if (!owned.containsKey(item.recipes[i])) item.recipes[n++] = item.recipes[i];
            Arrays.fill(item.recipes, n, item.num_recipes, null);
            item.num_recipes = n;
            var access = (Access)item;
            if (!products.isEmpty()) {
                var added = Collections.newSetFromMap(new IdentityHashMap<Object,Boolean>());
                added.addAll(products);
                access.highway$products().removeIf(added::contains);
            }
            access.highway$restore(n > before.count || product == before.product ? access.highway$product() : before.product,
                    access.highway$difficulty() == difficulty ? before.difficulty : access.highway$difficulty());
        }

        void attach(Item item) {
            reserve(item, recipes.size());
            int index = Math.min(item.num_recipes, before.count);
            System.arraycopy(item.recipes, index, item.recipes, index + recipes.size(), item.num_recipes - index);
            for (var recipe : recipes) item.recipes[index++] = recipe;
            item.num_recipes += recipes.size();
            var access = (Access)item;
            var entries = access.highway$products();
            entries.addAll(Math.min(entries.size(), before.products.size()), products);
            access.highway$restore(product != before.product ? product : access.highway$product(),
                    access.highway$difficulty() == before.difficulty ? difficulty : access.highway$difficulty());
        }
    }

    final Map<IRecipe,Identifier> identities = new IdentityHashMap<>();
    private final Map<Integer,ItemStack> furnace = new HashMap<>();
    private final Map<Item,Delta> changes = new IdentityHashMap<>();
    private final List<IRecipe> ordered = new ArrayList<>();
    private int start = -1;

    private static void reserve(Item item, int count) {
        int needed = item.num_recipes + count;
        if (needed > item.recipes.length)
            item.recipes = Arrays.copyOf(item.recipes, Math.max(needed, item.recipes.length * 2));
    }

    boolean occupied(int slot) {
        var map = FurnaceRecipes.smelting().getSmeltingList();
        return map.containsKey(slot) && (!furnace.containsKey(slot) || furnace.get(slot) != map.get(slot));
    }

    @SuppressWarnings("unchecked")
    public static void switchTo(CraftingPacks.State old, CraftingPacks.State next, Runnable publish) {
        if (old == null ? next.manifest().isEmpty() : old.nativeRecipes() == next.nativeRecipes()) {
            publish.run();
            return;
        }
        var previous = old == null ? new NativeRecipes() : old.nativeRecipes();
        var incoming = next.nativeRecipes();
        List<IRecipe> manager = CraftingManager.getInstance().getRecipeList();
        Map<Integer,ItemStack> smelting = FurnaceRecipes.smelting().getSmeltingList();
        var original = new ArrayList<>(manager);
        var slots = new HashMap<>(smelting);
        var touched = Collections.newSetFromMap(new IdentityHashMap<Item,Boolean>());
        for (var variant : next.variants()) {
            touched.add(variant.output().getItem());
            variant.choices().forEach(touched::addAll);
        }
        var restore = new IdentityHashMap<Item,Before>();
        previous.changes.keySet().forEach(item -> restore.put(item, Before.capture(item)));
        touched.forEach(item -> restore.computeIfAbsent(item, Before::capture));
        try {
            manager.removeIf(previous.identities::containsKey);
            previous.changes.forEach((item, delta) -> delta.remove(item, previous.identities));
            previous.furnace.forEach((slot, value) -> {
                if (smelting.get(slot) == value) smelting.remove(slot);
            });
            if (incoming.start < 0) incoming.construct(next, touched, manager.size());
            else incoming.changes.forEach((item, delta) -> delta.attach(item));
            int first = 0;
            while (first < next.variants().size() && next.variants().get(first).priority() > 0) first++;
            manager.addAll(Math.min(incoming.start, manager.size()), incoming.ordered.subList(first, incoming.ordered.size()));
            manager.addAll(0, incoming.ordered.subList(0, first));
            incoming.furnace.forEach((slot, value) -> {
                if (smelting.putIfAbsent(slot, value) != null) throw new IllegalStateException("Occupied furnace slot " + slot);
            });
            publish.run();
        } catch (RuntimeException | Error failure) {
            restore.forEach((item, state) -> state.restore(item));
            manager.clear();
            manager.addAll(original);
            smelting.clear();
            smelting.putAll(slots);
            throw failure;
        }
    }

    private void construct(CraftingPacks.State state, Set<Item> touched, int position) {
        var before = new IdentityHashMap<Item,Before>();
        touched.forEach(item -> before.put(item, Before.capture(item)));
        for (var variant : state.variants()) {
            var item = variant.output().getItem();
            reserve(item, 1);
            int index = item.num_recipes;
            var recipe = variant.construct();
            if (item.num_recipes != index + 1 || item.recipes[index] != recipe)
                throw new IllegalStateException("Native recipe was suppressed " + variant.id());
            identities.put(recipe, variant.id());
            ordered.add(recipe);
        }
        before.forEach((item, snapshot) -> changes.put(item, Delta.capture(item, snapshot)));
        // Only project unconditional winners into the legacy ID-only index.
        state.furnaceInputs().forEach((slot, candidates) -> {
            var first = candidates.getFirst();
            if (first.input().isSimple() && !occupied(slot) && slot != net.minecraft.Block.sand.blockID)
                furnace.put(slot, first.result());
        });
        start = position;
    }
}
