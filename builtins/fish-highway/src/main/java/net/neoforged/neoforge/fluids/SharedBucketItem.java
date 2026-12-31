package net.neoforged.neoforge.fluids;

import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.FlowingFluid;
import net.neoforged.neoforge.client.extensions.common.IClientFluidExtensions;
import net.neoforged.neoforge.transfer.fluid.FluidDispenser;

/** One filled item per empty bucket. The item texture is a white liquid surface on transparency. */
public class SharedBucketItem extends Item {
    private static final String KEY = "neoforge:bucket_fluid";
    public final Supplier<? extends Item> empty;

    public SharedBucketItem(Supplier<? extends Item> empty, Item$Properties properties) {
        super(properties.stacksTo(1));
        this.empty = Objects.requireNonNull(empty);
    }

    public FlowingFluid fluid(ItemStack stack) {
        if (stack.getItem() != this || stack.stackTagCompound == null) return null;
        var id = Identifier.tryParse(stack.stackTagCompound.getString(KEY));
        return id != null && BuiltInRegistries.FLUID.getValue(id) instanceof FlowingFluid fluid ? fluid : null;
    }

    public void setFluid(ItemStack stack, FlowingFluid fluid) {
        if (stack.getItem() != this) throw new IllegalArgumentException("Wrong bucket");
        var id = Objects.requireNonNull(BuiltInRegistries.FLUID.getKey(fluid));
        if (stack.stackTagCompound == null) stack.stackTagCompound = new NBTTagCompound();
        stack.stackTagCompound.setString(KEY, id.toString());
    }

    public void clearFluid(ItemStack stack) {
        if (stack.stackTagCompound == null) return;
        stack.stackTagCompound.removeTag(KEY);
        if (stack.stackTagCompound.hasNoTags()) stack.stackTagCompound = null;
    }

    @Override public IBehaviorDispenseItem getDispenserBehavior() { return new FluidDispenser(); }
    @Override public boolean requiresMultipleRenderPasses() { return true; }
    @Override public Icon getIconFromSubtype(int subtype) { return empty.get().getIconFromSubtype(0); }
    @Override public Icon getIconFromSubtypeForRenderPass(int subtype, int pass) {
        return pass == 0 ? getIconFromSubtype(subtype) : itemIcon;
    }
    @Override public int getColorFromItemStack(ItemStack stack, int pass) {
        var fluid = pass == 1 ? fluid(stack) : null;
        return fluid == null ? 0xffffff : IClientFluidExtensions.of(fluid).getTintColor(fluid);
    }
    @Override public String getItemDisplayName(ItemStack stack) {
        var fluid = fluid(stack);
        var name = super.getItemDisplayName(stack);
        if (fluid == null) return name;
        String key = fluid.block().getDescriptionId();
        String label = StatCollector.func_94522_b(key) ? StatCollector.translateToLocal(key)
                : BuiltInRegistries.FLUID.getKey(fluid).toString();
        return name + " (" + label + ")";
    }
}
