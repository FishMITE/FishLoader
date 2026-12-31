package net.neoforged.neoforge.common.extensions;

import java.util.Collection;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.capabilities.EntityCapability;

import net.minecraft.core.component.*;
import org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents;

public interface IEntityExtension extends MutableDataComponentHolder, net.minecraft.core.TypedInstance<net.minecraft.world.entity.EntityType<?>> {
    @Override
    default net.minecraft.core.Holder<net.minecraft.world.entity.EntityType<?>> typeHolder() {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(((Entity)this).getType());
    }

    default void collectImplicitComponents(DataComponentMap.Builder output) {}
    default void applyImplicitComponents(DataComponentMap input) {}
    /** Call after directly changing a field exposed by collectImplicitComponents. */
    default void syncImplicitComponents() {
        ((WorldComponents.Carrier)this).highway$worldComponents().syncImplicitComponents();
    }
    default boolean canApplyComponent(DataComponentType<?> type) { return type.worldWritable(); }

    @Override default DataComponentMap highway$view() {
        return ((WorldComponents.Carrier)this).highway$worldComponents().view();
    }
    @Override default PatchedDataComponentMap highway$mutable() {
        return ((WorldComponents.Carrier)this).highway$worldComponents().mutable();
    }

    default boolean isInFluid(net.minecraft.world.level.material.Fluid fluid) {
        return getFluidHeight(fluid)>0;
    }
    default boolean isInFluid(net.minecraft.tags.TagKey<net.minecraft.world.level.material.Fluid> tag) {
        return net.neoforged.neoforge.fluids.FluidContact.matches((Entity)this,tag);
    }
    default double getFluidHeight(net.minecraft.world.level.material.Fluid fluid) {
        return net.neoforged.neoforge.fluids.FluidContact.depth((Entity)this,fluid);
    }
    default net.minecraft.world.level.material.Fluid getEyeInFluid() {
        return net.neoforged.neoforge.fluids.FluidContact.eye((Entity)this);
    }
    default <T, C> T getCapability(EntityCapability<T, C> capability, C context) {
        return capability.getCapability((Entity) this, context);
    }

    default <T> T getCapability(EntityCapability<T, Void> capability) {
        return capability.getCapability((Entity) this, null);
    }

    default boolean shouldRiderSit() { return true; }
    default boolean canRiderInteract() { return true; }

    default NBTTagCompound getPersistentData() {
        return ((org.moddedmite.fishloader.builtin.highway.game.attachment.PersistentData)this).highway$persistentData();
    }
    private org.moddedmite.fishloader.builtin.highway.game.events.LevelMembership membership() {
        return (org.moddedmite.fishloader.builtin.highway.game.events.LevelMembership)this;
    }
    default Collection<EntityItem> captureDrops() { return membership().highway$drops(); }
    /** Swap the drop sink. Restore the returned collection in a finally block. */
    default Collection<EntityItem> captureDrops(Collection<EntityItem> drops) { return membership().highway$drops(drops); }
    default boolean isAddedToLevel() { return membership().highway$added(); }
    default void onAddedToLevel() {}
    default void onRemovedFromLevel() {}
    default void copyAttachmentsFrom(Entity source, boolean death) {
        org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentStorage.copy(source, this, death);
    }
    Entity[] getParts();
    default boolean isMultipartEntity() { return getParts() != null; }
    default boolean canTrample(BlockState state, BlockPos pos, float distance, World level) { return true; }
    default boolean isPushedByFluid(Fluid fluid) { return ((Entity)this).isPushedByWater(); }
    default boolean canFluidExtinguish(Fluid fluid) { return Fluids.WATER.isSame(fluid) || fluid.settings.extinguishes(); }
    default double getFluidMotionScale(Fluid fluid) { return fluid.settings.push(); }
    default Fluid getFirstEyeInFluid() { return getEyeInFluid(); }
    default boolean isEyeInFluid(Fluid fluid) { return !fluid.isEmpty() && getEyeInFluid() == fluid; }
    default boolean isInFluidMatching(InFluidPredicate<Entity> predicate) {
        return isInFluidMatching((Entity)this, predicate);
    }
    default <T extends Entity> boolean isInFluidMatching(T entity, InFluidPredicate<T> predicate) {
        return !FluidContact.highest(entity, predicate, true).isEmpty();
    }
    default boolean isEyeInFluidMatching(InFluidPredicate<Entity> predicate) {
        return isEyeInFluidMatching((Entity)this, predicate);
    }
    default <T extends Entity> boolean isEyeInFluidMatching(T entity, InFluidPredicate<T> predicate) {
        var fluid = FluidContact.eye(entity);
        return !fluid.isEmpty() && predicate.test(entity,
                net.minecraft.core.registries.BuiltInRegistries.FLUID.wrapAsHolder(fluid), FluidContact.depth(entity, fluid));
    }
    default Fluid getMaxHeightFluid() { return getMaxHeightFluidMatching((e, f, h) -> true); }
    default Fluid getMaxHeightFluid(net.minecraft.tags.TagKey<Fluid> tag) {
        return getMaxHeightFluidMatching((e, f, h) -> f.is(tag));
    }
    default Fluid getMaxHeightFluidMatching(InFluidPredicate<Entity> predicate) {
        return FluidContact.highest((Entity)this, predicate, false);
    }
    default boolean isInShallowLiquid() {
        var eye = getEyeInFluid();
        return isInFluidMatching((e, f, h) -> f.is(net.minecraft.tags.FluidTags.SWIMMABLE) && f.value() != eye);
    }

    default net.minecraft.world.entity.MobCategory getClassification(boolean forSpawnCount) {
        return org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings.classification((Entity)this,forSpawnCount);
    }

    default boolean dismountsUnderFluid(Fluid fluid, Entity rider) {
        return this instanceof EntityLivingBase && (Fluids.WATER.isSame(fluid) || fluid.settings.drowns());
    }
}
