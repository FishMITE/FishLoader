package net.neoforged.neoforge.transfer.fluid;

import java.util.*;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.fluids.FluidInstance;
import net.neoforged.neoforge.transfer.ItemAccessResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.item.ItemResource;

/** Explicit peers prevent treating stone buckets or unrelated vessels as liquid containers. */
public final class BucketResourceHandler extends ItemAccessResourceHandler<FluidResource> {
    private record Family(Item empty, Item water, Item lava, Item milk) {
        Item filled(Fluid fluid) {
            if (fluid == Fluids.WATER) return water;
            if (fluid == Fluids.LAVA) return lava;
            if (fluid == Fluids.MILK) return milk;
            return null;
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
        if (original.isArtifact()) replacement.setAsArtifact();
        return ItemResource.of(replacement).withMergedPatch(owner.getComponentsPatch());
    }

    protected int getCapacity(int index, FluidResource resource) { return FluidInstance.BUCKET_VOLUME; }
}
