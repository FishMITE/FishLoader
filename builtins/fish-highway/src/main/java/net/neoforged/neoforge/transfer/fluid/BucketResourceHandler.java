package net.neoforged.neoforge.transfer.fluid;

import java.util.*;
import net.minecraft.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.fluids.SharedBucketItem;
import net.minecraft.ItemStack;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.fluids.FluidInstance;
import net.neoforged.neoforge.transfer.ItemAccessResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.item.ItemResource;

/** Explicit peers prevent treating stone buckets or unrelated vessels as liquid containers. */
public final class BucketResourceHandler extends ItemAccessResourceHandler<FluidResource> {
    private record Pair(Item empty, Fluid fluid) {}
    private static final Map<Pair,Item> EXTRA = new LinkedHashMap<>();
    private static final Map<Item,Fluid> CONTENTS = new LinkedHashMap<>();
    private static final Map<Item,SharedBucketItem> SHARED = new LinkedHashMap<>();
    private static boolean frozen;

    static void bind(Item empty, Fluid fluid, Item filled) {
        if (filled instanceof SharedBucketItem || empty instanceof SharedBucketItem
                || fluid==null || empty==null || filled==null
                || filled instanceof net.neoforged.neoforge.fluids.FluidBucketItem b
                && b.fluid.get()!=fluid) throw new IllegalArgumentException("Inconsistent bucket mapping");
        if (frozen) throw new IllegalStateException("Frozen bucket registry");
        var family = FAMILIES.computeIfAbsent(empty,k -> new Family(k,null,null,null));
        if (family.empty != empty || family.filled(fluid)!=null || FAMILIES.containsKey(filled)
                || fluid.isEmpty())
            throw new IllegalArgumentException("Invalid or duplicate bucket mapping");
        EXTRA.put(new Pair(empty,fluid),filled);
        CONTENTS.put(filled,fluid);
        FAMILIES.put(filled,family);
    }

    public static void initialize() {
        org.moddedmite.fishloader.api.event.ModEvents.broadcast(RegisterFluidBucketsEvent::new);
        for (var item : BuiltInRegistries.ITEM) {
            if (!(item instanceof SharedBucketItem shared)) continue;
            var empty = Objects.requireNonNull(shared.empty.get());
            var family = FAMILIES.computeIfAbsent(empty, k -> new Family(k,null,null,null));
            if (empty instanceof SharedBucketItem || family.empty != empty || SHARED.putIfAbsent(empty,shared) != null)
                throw new IllegalArgumentException("Invalid or duplicate shared bucket for " + BuiltInRegistries.ITEM.getKey(empty));
            FAMILIES.put(shared,family);
            net.minecraft.BlockDispenser.dispenseBehaviorRegistry.putObject(shared,shared.getDispenserBehavior());
        }
        frozen = true;
        for (var item:CONTENTS.keySet()) {
            if (item instanceof net.neoforged.neoforge.fluids.FluidBucketItem)
                net.minecraft.BlockDispenser.dispenseBehaviorRegistry.putObject(item,item.getDispenserBehavior());
        }
    }
    public static List<String> layout() {
        var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var fluids = net.minecraft.core.registries.BuiltInRegistries.FLUID;
        var explicit = EXTRA.entrySet().stream().map(entry -> Objects.requireNonNull(items.getKey(entry.getKey().empty))
                + "/" + Objects.requireNonNull(fluids.getKey(entry.getKey().fluid))
                + "/" + Objects.requireNonNull(items.getKey(entry.getValue())));
        var shared = SHARED.entrySet().stream().map(entry -> Objects.requireNonNull(items.getKey(entry.getKey()))
                + "/*/" + Objects.requireNonNull(items.getKey(entry.getValue())));
        return java.util.stream.Stream.concat(explicit,shared).sorted().toList();
    }
    static boolean empty(Item item) {
        var family = FAMILIES.get(item);
        return family != null && family.empty == item;
    }
    static Fluid contents(ItemStack stack) {
        return stack.getItem() instanceof SharedBucketItem shared ? shared.fluid(stack) : CONTENTS.get(stack.getItem());
    }

    private record Family(Item empty, Item water, Item lava, Item milk) {
        Item filled(Fluid fluid) {
            if (EXTRA.containsKey(new Pair(empty, fluid))) return EXTRA.get(new Pair(empty, fluid));
            if (fluid == Fluids.WATER) return water;
            if (fluid == Fluids.LAVA) return lava;
            if (fluid == Fluids.MILK) return milk;
            return fluid instanceof FlowingFluid && BuiltInRegistries.FLUID.getKey(fluid) != null ? SHARED.get(empty) : null;
        }
    }

    private static final Map<Item, Family> FAMILIES = new LinkedHashMap<>();
    static {
        add(new Family(Item.bucketIronEmpty, Item.bucketIronWater, Item.bucketIronLava, Item.bucketIronMilk));
        add(new Family(Item.bucketCopperEmpty, Item.bucketCopperWater, Item.bucketCopperLava, Item.bucketCopperMilk));
        add(new Family(Item.bucketSilverEmpty, Item.bucketSilverWater, Item.bucketSilverLava, Item.bucketSilverMilk));
        add(new Family(Item.bucketGoldEmpty, Item.bucketGoldWater, Item.bucketGoldLava, Item.bucketGoldMilk));
        add(new Family(Item.bucketMithrilEmpty, Item.bucketMithrilWater, Item.bucketMithrilLava, Item.bucketMithrilMilk));
        add(new Family(Item.bucketAdamantiumEmpty, Item.bucketAdamantiumWater, Item.bucketAdamantiumLava, Item.bucketAdamantiumMilk));
        add(new Family(Item.bucketAncientMetalEmpty, Item.bucketAncientMetalWater, Item.bucketAncientMetalLava, Item.bucketAncientMetalMilk));
    }

    private static void add(Family family) {
        for (Item item : List.of(family.empty, family.water, family.lava, family.milk)) FAMILIES.put(item, family);
    }

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.Fluid.ITEM, (stack, access) -> new BucketResourceHandler(access),
                FAMILIES.keySet().toArray(Item[]::new));
    }

    public BucketResourceHandler(ItemAccess access) { super(access, 1); }

    protected FluidResource getResourceFrom(ItemResource owner, int index) {
        var family = FAMILIES.get(owner.getItem());
        if (family == null || owner.is(family.empty)) return FluidResource.EMPTY;
        if (owner.getItem() instanceof SharedBucketItem shared) {
            var fluid = shared.fluid(owner.toStack());
            return fluid == null ? FluidResource.EMPTY : FluidResource.of(fluid);
        }
        if (CONTENTS.containsKey(owner.getItem())) return FluidResource.of(CONTENTS.get(owner.getItem()));
        return FluidResource.of(owner.is(family.water) ? Fluids.WATER : owner.is(family.lava) ? Fluids.LAVA : Fluids.MILK);
    }

    protected int getAmountFrom(ItemResource owner, int index) {
        return getResourceFrom(owner, index).isEmpty() ? 0 : FluidInstance.BUCKET_VOLUME;
    }

    public boolean isValid(int index, FluidResource resource) {
        Objects.checkIndex(index, size());
        var family = FAMILIES.get(itemAccess.getResource().getItem());
        return family != null && resource.isComponentsPatchEmpty() && family.filled(resource.value()) != null;
    }

    protected ItemResource update(ItemResource owner, int index, FluidResource resource, int amount) {
        var family = FAMILIES.get(owner.getItem());
        if (family == null || (amount != 0 && amount != FluidInstance.BUCKET_VOLUME)) return ItemResource.EMPTY;
        var replacement = new ItemStack(amount == 0 ? family.empty : family.filled(resource.value()));
        var original = owner.toStack();
        replacement.stackTagCompound = original.stackTagCompound;
        if (replacement.getItem() instanceof SharedBucketItem shared)
            shared.setFluid(replacement, (FlowingFluid) resource.value());
        else if (owner.getItem() instanceof SharedBucketItem shared)
            shared.clearFluid(replacement);
        if (original.isArtifact()) replacement.setAsArtifact();
        return ItemResource.of(replacement).withMergedPatch(owner.getComponentsPatch());
    }

    protected int getCapacity(int index, FluidResource resource) { return FluidInstance.BUCKET_VOLUME; }
}
