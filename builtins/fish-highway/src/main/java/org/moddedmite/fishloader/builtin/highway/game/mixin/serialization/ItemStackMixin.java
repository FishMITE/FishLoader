package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.Block;
import net.minecraft.EnumQuality;
import net.minecraft.util.Unit;
import java.util.Objects;
import net.minecraft.core.component.*;
import static net.minecraft.core.component.DataComponents.*;
import static net.minecraft.core.component.MiteDataComponents.*;
import org.moddedmite.fishloader.builtin.highway.game.item.StackTags;
import net.minecraft.Item;
import net.minecraft.ItemMonsterPlacer;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.core.component.DataComponentHolder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.core.component.PatchedDataComponentMap;
import org.moddedmite.fishloader.builtin.highway.game.registry.ConstructionContext;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ComponentSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ItemStackSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.MissingRegistryEntryException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.SpawnSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin implements MutableDataComponentHolder {
    @Shadow public int itemID;

    @Inject(method = "isEnchantable", at = @At("RETURN"), cancellable = true)
    private void highway$preventReroll(CallbackInfoReturnable<Boolean> ci) {
        if (ci.getReturnValueZ() && !net.minecraft.world.item.enchantment.EnchantmentHelper
                .getDataEnchantments((ItemStack)(Object)this, false).levels().isEmpty()) ci.setReturnValue(false);
    }
    @Unique private PatchedDataComponentMap highway$components;
    @Unique private int highway$componentItem;

    @Unique
    private DataComponentMap highway$defaults() {
        Item item = itemID >= 0 && itemID < Item.itemsList.length ? Item.itemsList[itemID] : null;
        return item == null ? DataComponentMap.EMPTY : net.neoforged.neoforge.event.ModifyDefaultComponentsEvent.defaultsFor(item);
    }

    @Shadow private int damage;
    @Shadow private int subtype;
    @Shadow private EnumQuality quality;
    @Shadow private boolean is_artifact;
    @Shadow public NBTTagCompound stackTagCompound;
    @Unique private boolean highway$loading;
    @Unique private boolean highway$importing;

    @Unique
    private void highway$project(DataComponentMap map) {
        if (highway$importing) return;
        damage = map.getOrDefault(DAMAGE, 0);
        subtype = map.getOrDefault(SUBTYPE, 0);
        quality = map.get(QUALITY);
        is_artifact = map.has(ARTIFACT);
        if (!Objects.equals(map.get(CUSTOM_NAME), StackTags.name(stackTagCompound))
                || !Objects.equals(map.get(CUSTOM_DATA), StackTags.data(stackTagCompound)))
            stackTagCompound = StackTags.compose(map.get(CUSTOM_DATA), map.get(CUSTOM_NAME));
    }

    @Unique
    private static <T> void highway$change(DataComponentPatch.Builder changes, DataComponentType<T> type, T value) {
        if (value == null) changes.remove(type);
        else changes.set(type, value);
    }

    @Unique
    private void highway$importTags(PatchedDataComponentMap map) {
        if (stackTagCompound == null && !map.has(CUSTOM_NAME) && !map.has(CUSTOM_DATA)) return;
        var data = StackTags.data(stackTagCompound);
        var name = StackTags.name(stackTagCompound);
        if (Objects.equals(data, map.get(CUSTOM_DATA)) && Objects.equals(name, map.get(CUSTOM_NAME))) return;
        var patch = DataComponentPatch.builder();
        highway$change(patch, CUSTOM_DATA, data);
        highway$change(patch, CUSTOM_NAME, name);
        highway$importing = true;
        try { map.applyPatch(patch.build()); }
        finally { highway$importing = false; }
    }

    @Override
    public DataComponentMap highway$view() {
        if (highway$loading) return highway$defaults();
        if (highway$componentItem != itemID) highway$components = null;
        if (highway$components == null && stackTagCompound == null && subtype == 0 && damage == 0
                && quality == null && !is_artifact) return highway$defaults();
        return highway$mutable();
    }

    @Override
    public PatchedDataComponentMap highway$mutable() {
        var defaults = highway$defaults();
        if (highway$components == null || highway$componentItem != itemID) {
            Item item = Item.itemsList[itemID];
            highway$components = new PatchedDataComponentMap(defaults, map -> DataComponents.validate(item, map));
            highway$componentItem = itemID;
            var initial = DataComponentPatch.builder();
            if (subtype != 0) initial.set(SUBTYPE, subtype);
            if (quality != null) initial.set(QUALITY, quality);
            if (damage != 0) initial.set(DAMAGE, damage);
            if (is_artifact) initial.set(ARTIFACT, Unit.INSTANCE);
            var patch = initial.build();
            if (!patch.isEmpty()) highway$components.applyPatch(patch);
            highway$components.onCommit(this::highway$project);
        } else {
            var next = highway$components.rebase(defaults);
            if (next != highway$components) {
                highway$components = next;
                next.onCommit(this::highway$project);
                highway$project(next);
            }
        }
        if (!highway$loading) highway$importTags(highway$components);
        return highway$components;
    }

    @Inject(method = "<init>(III)V", at = @At("RETURN"))
    private void highway$initialize(int id, int count, int variant, CallbackInfo ci) {
        var defaults = highway$defaults();
        if (defaults.isEmpty()) return;
        highway$project(defaults);
        if (variant > 0) subtype = variant;
    }

    @Inject(method = "setItemSubtype", at = @At("RETURN"))
    private void highway$variant(int value, CallbackInfoReturnable<ItemStack> ci) {
        if (!highway$loading && highway$components != null) highway$components.set(SUBTYPE, subtype);
    }

    @Redirect(method = {"copy", "splitStack", "copyOver"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ItemStack;setItemDamage(I)Lnet/minecraft/ItemStack;"), require = 3)
    private ItemStack highway$copyDamage(ItemStack target, int value) {
        ((ItemStackMixin)(Object)target).damage = value;
        return target;
    }

    @Inject(method = "setItemDamage", at = @At("RETURN"))
    private void highway$wear(int value, CallbackInfoReturnable<ItemStack> ci) {
        if (highway$loading) return;
        if (highway$defaults().has(MAX_STACK_SIZE) && damage > 0)
            damage = Math.min(damage, ((ItemStack)(Object)this).getMaxDamage());
        if (highway$components != null && highway$components.has(MAX_DAMAGE))
            highway$components.set(DAMAGE, damage);
    }

    @Inject(method = "setQuality", at = @At("RETURN"))
    private void highway$quality(EnumQuality value, CallbackInfoReturnable<ItemStack> ci) {
        if (!highway$loading && quality != null && highway$components != null) highway$components.set(QUALITY, quality);
    }

    @Inject(method = "setAsArtifact", at = @At("RETURN"))
    private void highway$artifact(CallbackInfoReturnable<ItemStack> ci) {
        if (!highway$loading && highway$components != null) highway$components.set(ARTIFACT, Unit.INSTANCE);
    }

    @Inject(method = "getMaxDamage", at = @At("HEAD"), cancellable = true)
    private void highway$capacity(CallbackInfoReturnable<Integer> ci) {
        if (highway$loading) return;
        var map = highway$view();
        if (!map.has(MAX_DAMAGE)) {
            if (highway$defaults().has(MAX_STACK_SIZE)) ci.setReturnValue(0);
            return;
        }
        int base = map.get(MAX_DAMAGE);
        var grade = map.get(QUALITY);
        ci.setReturnValue(grade == null || grade.isAverage() ? base : Math.max(1, Math.round(base * grade.getDurabilityModifier())));
    }

    @Inject(method = "getDisplayName", at = @At("HEAD"), cancellable = true)
    private void highway$name(CallbackInfoReturnable<String> ci) {
        var map = highway$view();
        String name = map.getOrDefault(CUSTOM_NAME, map.get(ITEM_NAME));
        if (name != null) ci.setReturnValue(name);
    }

    @Inject(method = "tryDamageItem(Lnet/minecraft/World;IZ)Lnet/minecraft/ItemDamageResult;",
            at = @At("HEAD"), cancellable = true)
    private void highway$unbreakable(CallbackInfoReturnable<net.minecraft.ItemDamageResult> ci) {
        if (has(UNBREAKABLE)) ci.setReturnValue(null);
    }

    @Inject(method = "readFromNBT", at = @At("HEAD"), require = 1)
    private void highway$clearComponents(NBTTagCompound tag, CallbackInfo ci) {
        highway$components = null;
        highway$loading = true;
        damage = subtype = 0;
        quality = null;
        is_artifact = false;
        stackTagCompound = null;
    }

    @Inject(method = "writeToNBT", at = @At("RETURN"), require = 1)
    private void highway$writeComponents(NBTTagCompound tag, CallbackInfoReturnable<NBTTagCompound> result) {
        ComponentSerialization.write(result.getReturnValue(), getComponentsPatch()
                .without(SUBTYPE).without(CUSTOM_DATA).without(CUSTOM_NAME));
    }

    @Inject(method = "readFromNBT", at = @At("RETURN"), require = 1)
    private void highway$readComponents(NBTTagCompound tag, CallbackInfo ci) {
        var patch = ComponentSerialization.read(tag);
        highway$loading = false;
        highway$components = null;
        if (patch.get(DAMAGE) != null) damage = 0;
        if (patch.get(QUALITY) != null) quality = null;
        if (!patch.isEmpty()) applyComponents(patch);
    }

    @Unique
    private void highway$copyInto(ItemStack target) {
        highway$view();
        var destination = (ItemStackMixin) (Object) target;
        destination.highway$componentItem = itemID;
        destination.highway$components = highway$components == null || highway$componentItem != itemID
                ? null : highway$components.copy();
        if (destination.highway$components != null) {
            destination.highway$components.onCommit(destination::highway$project);
            destination.highway$project(destination.highway$components);
        }
    }

    @Inject(method = {"copy", "splitStack"}, at = @At("RETURN"), require = 2)
    private void highway$copyComponents(CallbackInfoReturnable<ItemStack> result) {
        highway$copyInto(result.getReturnValue());
    }

    @Inject(method = "copyOver", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/ItemStack;areItemStackTagsEqual(Lnet/minecraft/ItemStack;Lnet/minecraft/ItemStack;)Z"), require = 1)
    private void highway$overwriteComponents(ItemStack target, CallbackInfoReturnable<ItemStack> result) {
        highway$copyInto(target);
    }

    @Inject(method = "isItemStackEqual", at = @At("RETURN"), cancellable = true, require = 1)
    private void highway$compareComponents(ItemStack other, boolean a, boolean b, boolean c, boolean d,
                                            CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ()) return;
        var left = getComponentsPatch();
        var right = other.getComponentsPatch();
        if (b) { left = left.without(QUALITY); right = right.without(QUALITY); }
        if (c) { left = left.without(DAMAGE); right = right.without(DAMAGE); }
        if (d) {
            left = left.without(CUSTOM_DATA).without(CUSTOM_NAME);
            right = right.without(CUSTOM_DATA).without(CUSTOM_NAME);
        }
        if (!left.equals(right)) result.setReturnValue(false);
    }

    @Redirect(method = {"<init>(Lnet/minecraft/Block;I)V", "<init>(Lnet/minecraft/Block;II)V"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/Block;blockID:I"), require = 2)
    private static int highway$formId(Block block) {
        return ConstructionContext.formId(block);
    }

    @Redirect(method = "writeToNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;setShort(Ljava/lang/String;S)V"), require = 1)
    private void highway$writeItemId(NBTTagCompound tag, String key, short ignored) {
        if (!"id".equals(key)) throw new IllegalStateException("Unexpected stack field " + key);
        tag.setString(key, ItemStackSerialization.name(itemID));
    }

    @Redirect(method = "readFromNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;getShort(Ljava/lang/String;)S"), require = 1)
    private short highway$readItemId(NBTTagCompound tag, String key) {
        if (!"id".equals(key)) throw new IllegalStateException("Unexpected stack field " + key);
        // R196 immediately writes this short to itemID. Resolve the full slot at that write.
        return 0;
    }

    @Redirect(method = "readFromNBT", at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.PUTFIELD,
            target = "Lnet/minecraft/ItemStack;itemID:I", ordinal = 0), require = 1)
    private void highway$restoreItemId(ItemStack stack, int ignored, NBTTagCompound tag) {
        stack.itemID = ItemStackSerialization.readId(tag);
    }

    @Redirect(method = "writeToNBT", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/NBTTagCompound;setShort(Ljava/lang/String;S)V"))
    private void highway$writeSubtype(NBTTagCompound tag, String key, short subtype) {
        if (Item.itemsList[itemID] instanceof ItemMonsterPlacer) {
            int slot = ((ItemStack) (Object) this).getItemSubtype();
            tag.setString(key, SpawnSerialization.entityKey(slot));
        } else {
            tag.setShort(key, subtype);
        }
    }

    @Redirect(method = "readFromNBT", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/NBTTagCompound;getShort(Ljava/lang/String;)S"))
    private short highway$readSubtype(NBTTagCompound tag, String key) {
        return Item.itemsList[itemID] instanceof ItemMonsterPlacer
                ? SpawnSerialization.entitySlot(tag.getString(key)) : tag.getShort(key);
    }

    @Redirect(method = "loadItemStackFromNBT", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/NBTTagCompound;hasKey(Ljava/lang/String;)Z"), require = 1)
    private static boolean highway$checkStack(NBTTagCompound tag, String key) {
        if (tag.hasKey(key)) return true;
        // MITE uses empty compounds for absent equipment.
        if (!tag.hasNoTags()) throw new MissingRegistryEntryException("Nonempty ItemStack without id");
        return false;
    }

    // Keep MITE's quantity, quality, artifact and release-dependent arithmetic intact.
    @Redirect(method = "calcChecksum", at = @At(value = "FIELD", target = "Lnet/minecraft/ItemStack;itemID:I"), require = 1)
    private int highway$stableIdentity(ItemStack stack) {
        return ItemStackSerialization.checksumIdentity(stack);
    }
}
