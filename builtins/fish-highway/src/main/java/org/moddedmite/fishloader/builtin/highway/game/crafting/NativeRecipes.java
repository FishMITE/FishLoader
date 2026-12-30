package org.moddedmite.fishloader.builtin.highway.game.crafting;

import java.util.*;
import net.minecraft.world.item.crafting.*;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;
import net.minecraft.CraftingManager;
import net.minecraft.FurnaceRecipes;
import net.minecraft.IRecipe;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.resources.Identifier;

/** Journal the R196 RecipeHelper writes. Only the server thread may switch the installed set. */
public final class NativeRecipes {
    public interface Shape { int highway$width(); }

    // R196 recipe descriptors may specify zero consumption while still identifying an item.
    public static Item descriptorItem(ItemStack descriptor) {
        return Objects.requireNonNull(Item.itemsList[descriptor.itemID], "Missing native recipe item " + descriptor.itemID);
    }

    // Freeze the native inputs once, before publishing the first data generation.
    private static final class Catalog {
        static final Map<Identifier,Recipe<?>> entries = new LinkedHashMap<>();
        static final Map<Integer,ItemStack> furnace = new HashMap<>();
        static final Map<Integer,Identifier> slots = new HashMap<>();
        static {
            entries.put(Identifier.parse("minecraft:native/repair"), CraftingRecipe.REPAIR);
            var books = new BookCopyRecipe();
            entries.put(Identifier.parse("minecraft:native/book_cloning"), new CraftingRecipe(books, 0, books.getComponents()));
            for (Object obj : CraftingManager.getInstance().getRecipeList()) {
                var recipe = (IRecipe)obj;
                add(entries, recipe);
            }
            for (Object obj : FurnaceRecipes.smelting().getSmeltingList().entrySet()) {
                var entry = (Map.Entry<?,?>)obj;
                furnace.put((Integer)entry.getKey(), (ItemStack)entry.getValue());
            }
            var inputs = new TreeSet<>(furnace.keySet());
            inputs.add(net.minecraft.Block.sand.blockID);
            for (int slot : inputs) {
                var source = new ItemStack(ITEM.byId(slot));
                var id = Identifier.parse("minecraft:native/smelting/" + key(source));
                slots.put(slot, id);
                var output = furnace.get(slot);
                entries.put(id, new SmeltingRecipe(source, output == null ? new ItemStack(net.minecraft.Block.glass) : output));
            }
        }
        static void add(Map<Identifier,Recipe<?>> target, IRecipe recipe) {
            int width = recipe instanceof Shape shape ? shape.highway$width() : 0;
            var parts = recipe.getComponents();
            if (parts == null) parts = new ItemStack[0];
            var output = recipe.getRecipeOutput();
            String path = output == null ? "special" : key(output);
            StringBuilder signature = new StringBuilder(recipe.getClass().getName()).append('/').append(width);
            append(signature, output);
            for (var part : parts) append(signature, part);
            String base = "minecraft:native/crafting/" + path + "/" +
                    UUID.nameUUIDFromBytes(signature.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var id = Identifier.parse(base);
            for (int n = 2; target.containsKey(id); n++) id = Identifier.parse(base + "_" + n);
            target.put(id, new CraftingRecipe(recipe, width, parts));
        }
        static String key(ItemStack stack) {
            var id = ITEM.getKeyOrNull(descriptorItem(stack));
            return id.getNamespace() + "/" + id.getPath();
        }
        static void append(StringBuilder builder, ItemStack stack) {
            builder.append('|');
            if (stack != null) builder.append(key(stack)).append(':').append(stack.getItemSubtype())
                    .append(':').append(stack.getItemDamage()).append(':').append(stack.stackSize);
        }
    }
    public static final ScopedValue<Boolean> REPAIR_ONLY = ScopedValue.newInstance();

    public static net.minecraft.CraftingResult repair(CraftingInput input, net.minecraft.World world) {
        var raw=ScopedValue.where(REPAIR_ONLY,true).call(() -> CraftingManager.getInstance()
                .findMatchingRecipe(input.grid(),world,input.player()));
        if (raw==null || !raw.isRepair() || raw.item_stack==null) return raw;
        ItemStack base=null, material=null;
        for (int i=0;i<input.size();i++) {
            var stack=input.getItem(i);
            if (stack==null) continue;
            if (base==null && stack.itemID==raw.item_stack.itemID) base=stack;
            else material=stack;
        }
        if (base==null || material==null) return raw;
        var context=new MiteRules.Repair(base,material,input.player(),null);
        if (base.itemID != material.itemID && !context.material(true)) return null;
        if (!context.skills(true)) return null;
        var output=context.finish(raw.item_stack);
        if (output==null || output.stackSize!=1) return null;
        raw.item_stack=output;
        return raw;
    }

    public static Map<Identifier,Recipe<?>> catalog() { return Collections.unmodifiableMap(Catalog.entries); }
    // Native mods can append recipes after startup. Include them on the next
    // reload, excluding the generated projections belonging to the active pack.
    Map<Identifier,Recipe<?>> inputs() {
        var all = new LinkedHashMap<>(Catalog.entries);
        var known = Collections.newSetFromMap(new IdentityHashMap<IRecipe,Boolean>());
        for (var value : all.values()) if (value instanceof CraftingRecipe c) known.add(c.nativeRecipe());
        for (Object entry : CraftingManager.getInstance().getRecipeList()) {
            var recipe = (IRecipe)entry;
            if (!generatedIds.containsKey(recipe) && known.add(recipe)) Catalog.add(all, recipe);
        }
        return all;
    }

    static boolean suppressed(int slot, RecipeManager manager) {
        var id = Catalog.slots.get(slot);
        return id != null && manager.byKey(id).map(h -> h.value() != Catalog.entries.get(id)).orElse(true);
    }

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
    private final Map<IRecipe,Identifier> generatedIds = new IdentityHashMap<>();
    private final Map<CraftingRecipe,IRecipe> projections = new IdentityHashMap<>();
    IRecipe projection(CraftingRecipe recipe) { return projections.get(recipe); }

    private final Map<Integer,ItemStack> furnace = new HashMap<>();
    private final Map<Item,Delta> changes = new IdentityHashMap<>();
    private final List<IRecipe> ordered = new ArrayList<>();
    int repairPosition = -1;
    private boolean constructed;
    private final Map<Item,IRecipe[]> unfiltered = new IdentityHashMap<>();
    private final Set<IRecipe> removed = Collections.newSetFromMap(new IdentityHashMap<>());

    void exclude(IRecipe recipe) { removed.add(recipe); }

    private void filter(Item item) {
        int count = item.num_recipes;
        unfiltered.put(item, Arrays.copyOf(item.recipes, count));
        int n = 0;
        for (int i = 0; i < count; i++) if (!removed.contains(item.recipes[i])) item.recipes[n++] = item.recipes[i];
        Arrays.fill(item.recipes, n, count, null);
        item.num_recipes = n;
    }

    private void restoreHidden(Item item, IRecipe[] before) {
        for (int i = 0; i < before.length; i++) {
            if (!removed.contains(before[i])) continue;
            reserve(item, 1);
            int at = Math.min(i, item.num_recipes);
            System.arraycopy(item.recipes, at, item.recipes, at + 1, item.num_recipes - at);
            item.recipes[at] = before[i];
            item.num_recipes++;
        }
    }

    private static void reserve(Item item, int count) {
        int needed = item.num_recipes + count;
        if (needed > item.recipes.length)
            item.recipes = Arrays.copyOf(item.recipes, Math.max(needed, item.recipes.length * 2));
    }

    @SuppressWarnings("unchecked")
    public static void switchTo(CraftingPacks.State old, CraftingPacks.State next, Runnable publish) {
        if (old != null && old.nativeRecipes() == next.nativeRecipes()) {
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
            var hidden = Collections.newSetFromMap(new IdentityHashMap<Item,Boolean>());
            for (var r : incoming.removed) {
                var output = r.getRecipeOutput();
                if (output != null) hidden.add(output.getItem());
            }
            hidden.forEach(item -> restore.computeIfAbsent(item, Before::capture));
            previous.unfiltered.keySet().forEach(item -> restore.computeIfAbsent(item, Before::capture));
            previous.unfiltered.forEach(previous::restoreHidden);
            manager.removeIf(previous.generatedIds::containsKey);
            previous.changes.forEach((item, delta) -> delta.remove(item, previous.generatedIds));
            previous.furnace.forEach((slot, value) -> {
                if (smelting.get(slot) == value) smelting.remove(slot);
            });
            if (!incoming.constructed) incoming.construct(next, touched);
            else incoming.changes.forEach((item, delta) -> delta.attach(item));
            hidden.forEach(incoming::filter);
            var late = new ArrayList<>(manager);
            manager.clear();
            var generated = new HashMap<Identifier,IRecipe>();
            incoming.ordered.forEach(r -> generated.put(incoming.identities.get(r), r));
            for (var holder : next.manager().getAllRecipesFor(RecipeType.CRAFTING)) {
                if (holder.value() == CraftingRecipe.REPAIR) {
                    incoming.repairPosition = manager.size();
                    continue;
                }
                var recipe = holder.value().nativeRecipe();
                if (recipe == null) recipe = Objects.requireNonNull(generated.get(holder.id()));
                incoming.identities.put(recipe, holder.id());
                incoming.projections.put(holder.value(), recipe);
                manager.add(recipe);
            }
            // Restoring an older generation must retain later independent writes.
            for (var recipe : late)
                if (!incoming.identities.containsKey(recipe) && !incoming.removed.contains(recipe)) manager.add(recipe);
            Catalog.slots.forEach((slot, id) -> {
                if (suppressed(slot, next.manager())) smelting.remove(slot);
                else if (Catalog.furnace.containsKey(slot)) smelting.put(slot, Catalog.furnace.get(slot));
            });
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

    private void construct(CraftingPacks.State state, Set<Item> touched) {
        var before = new IdentityHashMap<Item,Before>();
        touched.forEach(item -> before.put(item, Before.capture(item)));
        for (var variant : state.variants()) {
            var item = variant.output().getItem();
            reserve(item, 1);
            int index = item.num_recipes;
            var recipe = variant.construct();
            if (item.num_recipes != index + 1 || item.recipes[index] != recipe)
                throw new IllegalStateException("Native recipe was suppressed " + variant.id());
            generatedIds.put(recipe, variant.id());
            identities.put(recipe, variant.id());
            ordered.add(recipe);
        }
        before.forEach((item, snapshot) -> changes.put(item, Delta.capture(item, snapshot)));
        // Only project unconditional winners into the legacy ID-only index.
        state.furnaceInputs().forEach((slot, candidates) -> {
            var first = candidates.getFirst().value();
            if (first.input().isSimple() && !first.isNative() && (!Catalog.furnace.containsKey(slot) || suppressed(slot, state.manager())) && slot != net.minecraft.Block.sand.blockID)
                furnace.put(slot, first.result());
        });
        constructed = true;
    }
}
