package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.world.level.saveddata.maps.MapId;

import net.minecraft.Block;
import org.moddedmite.fishloader.builtin.highway.game.item.NativeItemDefaults;
import net.minecraft.EnumQuality;
import org.moddedmite.fishloader.builtin.highway.game.item.StackPayloads;
import net.minecraft.util.Unit;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import java.util.Objects;
import net.minecraft.core.component.*;
import static net.minecraft.core.component.DataComponents.*;
import static net.minecraft.core.component.MiteDataComponents.*;
import org.moddedmite.fishloader.builtin.highway.game.item.StackTags;
import net.minecraft.Item;
import net.minecraft.Items;
import net.minecraft.core.Holder;
import net.minecraft.ItemMonsterPlacer;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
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
public abstract class ItemStackMixin implements MutableDataComponentHolder, NativeItemDefaults.Variant {
    @Shadow public int itemID;
    @Unique private Holder<Item> highway$item;

    @Inject(method = "<init>(Lnet/minecraft/core/Holder;I)V", at = @At("RETURN"), remap = false)
    private void highway$initializeHolder(Holder<Item> item, int count, CallbackInfo ci) {
        highway$item = item;
        highway$initialized = true;
        // Project the prototype before importing any native tags from this new stack.
        highway$loading = true;
        try {
            highway$project(highway$mutable());
        } finally {
            highway$loading = false;
        }
    }

    @Unique
    private Item highway$rawItem() {
        if (highway$item != null && highway$item.value().itemID == itemID) return highway$item.value();
        return itemID >= 0 && itemID < Item.itemsList.length ? Item.itemsList[itemID] : null;
    }

    @Inject(method = "getItem", at = @At("HEAD"), cancellable = true)
    private void highway$emptyItem(CallbackInfoReturnable<Item> cir) {
        if (((ItemStack)(Object)this).isEmpty()) cir.setReturnValue(Items.AIR);
    }

    public Holder<Item> typeHolder() {
        if (((ItemStack)(Object)this).isEmpty()) return Items.AIR.builtInRegistryHolder();
        if (highway$item != null && highway$item.value().itemID == itemID) return highway$item;
        return highway$rawItem().builtInRegistryHolder();
    }

    @Inject(method = "isEnchantable", at = @At("RETURN"), cancellable = true)
    private void highway$preventReroll(CallbackInfoReturnable<Boolean> ci) {
        if (ci.getReturnValueZ() && !getOrDefault(ENCHANTMENTS, ItemEnchantments.EMPTY).levels().isEmpty())
            ci.setReturnValue(false);
    }
    @Unique private PatchedDataComponentMap highway$components;
    @Unique private int highway$componentItem;

    @Unique private DataComponentMap highway$nativeVariant;
    @Override public DataComponentMap highway$nativeDefaults() {
        var item = ((ItemStack)(Object)this).getItem();
        var nativeMap = NativeItemDefaults.nativeValues(item);
        if (highway$resolving || subtype == 0 || item instanceof net.minecraft.ItemMap || (!item.getHasSubtypes() && !(item instanceof net.minecraft.ItemPotion))
                || nativeMap.isEmpty()) return nativeMap;
        highway$defaults();
        return highway$nativeVariant;
    }

    @Unique private DataComponentMap highway$variantBase;
    @Unique private DataComponentMap highway$variantDefaults;
    @Unique private int highway$variantId;
    @Unique private boolean highway$resolving;
    @Unique private boolean highway$initialized;

    // Native item methods read the candidate subtype from the stack during validation.
    // The stack itself is only committed after every component has passed validation.
    @Unique private DataComponentMap highway$prototypeFor(DataComponentMap candidate) {
        int previous = subtype;
        try {
            subtype = candidate.getOrDefault(SUBTYPE, 0);
            return highway$defaults();
        } finally {
            subtype = previous;
        }
    }

    @Unique
    private DataComponentMap highway$defaults() {
        Item item = highway$rawItem();
        if (item == null) return DataComponentMap.EMPTY;
        var base = highway$item != null && highway$item.value() == item
                ? highway$item.components() : item.getComponents();
        if (highway$resolving || subtype == 0 || item instanceof net.minecraft.ItemMap || (!item.getHasSubtypes() && !(item instanceof net.minecraft.ItemPotion))) return base;
        if (highway$variantBase == base && highway$variantId == subtype) return highway$variantDefaults;
        highway$resolving = true;
        try {
            var nativeMap = NativeItemDefaults.nativeValues(item);
            if (nativeMap.isEmpty()) return base;
            var types = VARIANT_COMPONENTS;
            var variant = DataComponentMap.builder().addAll(nativeMap);
            for (var type : types) variant.remove(type);
            DataComponents.addVariantDefaults(variant, item, (ItemStack)(Object)this, subtype);
            highway$nativeVariant = variant.build();
            var builder = DataComponentMap.builder().addAll(base);
            for (var type : types) {
                if (NativeItemDefaults.inheritsVariant(item, type))
                    highway$inherit(builder, type, highway$nativeVariant);
            }
            highway$variantDefaults = builder.build();
            highway$variantBase = base;
            highway$variantId = subtype;
            return highway$variantDefaults;
        } finally { highway$resolving = false; }
    }

    @Unique private static <T> void highway$inherit(DataComponentMap.Builder builder, DataComponentType<T> type, DataComponentMap source) {
        var value = source.get(type);
        if (value == null) builder.remove(type);
        else builder.set(type, value);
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
        highway$projectVariant(map, map.has(MAP_ID) ? map.get(MAP_ID).id() : map.getOrDefault(SUBTYPE, 0));
    }

    @Unique
    private void highway$projectVariant(DataComponentMap map, int variant) {
        damage = map.getOrDefault(DAMAGE, 0);
        subtype = variant;
        quality = map.get(QUALITY);
        is_artifact = map.has(ARTIFACT);
        if (StackPayloads.changed(map, highway$payloads(map))
                || !Objects.equals(map.get(CUSTOM_NAME), StackTags.name(stackTagCompound, map.get(CUSTOM_NAME)))
                || !Objects.equals(map.get(CUSTOM_DATA), StackTags.data(stackTagCompound))
                || highway$changed(map, ENCHANTMENTS, "ench") != null
                || highway$changed(map, STORED_ENCHANTMENTS, "StoredEnchantments") != null)
            stackTagCompound = StackTags.compose(map, Item.itemsList[itemID] instanceof net.minecraft.ItemPotion ? subtype : -1, Item.itemsList[itemID]);
    }

    @Unique
    private ItemEnchantments highway$changed(DataComponentMap map, DataComponentType<ItemEnchantments> type, String key) {
        var current = map.getOrDefault(type, ItemEnchantments.EMPTY);
        if (current.levels().isEmpty() && (stackTagCompound == null || !stackTagCompound.hasKey(key))) return null;
        var imported = StackTags.read(stackTagCompound, key, current);
        return imported == current ? null : imported;
    }

    @Unique
    private static <T> void highway$change(DataComponentPatch.Builder changes, DataComponentType<T> type, T value) {
        if (value == null) changes.remove(type);
        else changes.set(type, value);
    }

    @Unique
    private void highway$importTags(PatchedDataComponentMap map) {
        var active = highway$changed(map, ENCHANTMENTS, "ench");
        var stored = highway$changed(map, STORED_ENCHANTMENTS, "StoredEnchantments");
        var data = StackTags.data(stackTagCompound);
        var name = StackTags.name(stackTagCompound, map.get(CUSTOM_NAME));
        var payloads = highway$payloads(map);
        if (!StackPayloads.changed(map, payloads) && active == null && stored == null && Objects.equals(data, map.get(CUSTOM_DATA))
                && Objects.equals(name, map.get(CUSTOM_NAME))) return;
        var patch = DataComponentPatch.builder();
        StackPayloads.importInto(patch, map, payloads);
        if (active != null) patch.set(ENCHANTMENTS, active);
        if (stored != null) highway$change(patch, STORED_ENCHANTMENTS,
                stored.isEmpty() && highway$rawItem() != Item.enchantedBook ? null : stored);
        highway$change(patch, CUSTOM_DATA, data);
        highway$change(patch, CUSTOM_NAME, name);
        highway$importing = true;
        try { map.applyPatch(patch.build()); }
        finally { highway$importing = false; }
    }

    @Override
    public DataComponentMap highway$view() {
        if (((ItemStack)(Object)this).isEmpty()) return DataComponentMap.EMPTY;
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
            Item item = highway$rawItem();
            boolean variants = item != null && !(item instanceof net.minecraft.ItemMap)
                    && (item.getHasSubtypes() || item instanceof net.minecraft.ItemPotion);
            highway$components = new PatchedDataComponentMap(defaults, map -> DataComponents.validate(item, map),
                    variants ? VARIANT_COMPONENTS : java.util.Set.of(), variants ? this::highway$prototypeFor : null);
            highway$componentItem = itemID;
            var initial = DataComponentPatch.builder();
            if (subtype != 0) {
                if (item instanceof net.minecraft.ItemMap) initial.set(MAP_ID, new MapId(subtype));
                else initial.set(SUBTYPE, subtype);
            }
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
        highway$initialized = true;
        if (defaults.isEmpty()) return;
        if (variant > 0) highway$projectVariant(defaults, variant);
        else highway$project(defaults);
    }

    @Inject(method = "setItemSubtype", at = @At("HEAD"), cancellable = true)
    private void highway$variant(int value, CallbackInfoReturnable<ItemStack> ci) {
        if (!highway$initialized || highway$loading || highway$resolving) return;
        int variant = Math.max(0, value);
        var item = Item.itemsList[itemID];
        // Block validation constructs anvils and sets damage before item defaults are bound.
        if (item == null || NativeItemDefaults.nativeValues(item).isEmpty()) return;
        if (highway$components == null && !item.getHasSubtypes()
                && !(item instanceof net.minecraft.ItemPotion) && !(item instanceof net.minecraft.ItemMap)) return;
        int loss = damage;
        var map = highway$mutable();
        if (item instanceof net.minecraft.ItemMap) map.set(MAP_ID, new MapId(variant));
        else if (item instanceof net.minecraft.ItemAnvilBlock && map.has(MAX_DAMAGE)) {
            // R196's setItemDamage calls setItemSubtype before the damage hook returns.
            int capacity = DataComponents.capacity(map.get(MAX_DAMAGE), quality);
            map.applyPatch(DataComponentPatch.builder().set(SUBTYPE, variant).set(DAMAGE, Math.min(loss, capacity)).build());
        } else map.set(SUBTYPE, variant);
        ci.setReturnValue((ItemStack)(Object)this);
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
        if (highway$defaults().has(MAX_STACK_SIZE) && damage > 0) {
            // R196 checks for breakage after writing the loss, including overshoot.
            var map = highway$components == null ? highway$defaults() : highway$components;
            int base = map.getOrDefault(MAX_DAMAGE, 0);
            damage = Math.min(damage, DataComponents.capacity(base, quality));
        }
        if (highway$components != null && highway$components.has(MAX_DAMAGE))
            highway$mutable().set(DAMAGE, damage);
    }

    @Inject(method = "setQuality", at = @At("RETURN"))
    private void highway$quality(EnumQuality value, CallbackInfoReturnable<ItemStack> ci) {
        if (highway$loading || quality == null) return;
        var map = highway$components == null ? highway$defaults() : highway$components;
        if (map.has(MAX_DAMAGE)) damage = Math.min(damage, DataComponents.capacity(map.get(MAX_DAMAGE), quality));
        if (highway$components != null) {
            var patch = DataComponentPatch.builder().set(QUALITY, quality);
            if (map.has(DAMAGE)) patch.set(DAMAGE, damage);
            highway$mutable().applyPatch(patch.build());
        }
    }

    @Inject(method = "setAsArtifact", at = @At("RETURN"))
    private void highway$artifact(CallbackInfoReturnable<ItemStack> ci) {
        if (!highway$loading && highway$components != null) highway$mutable().set(ARTIFACT, Unit.INSTANCE);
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
        ci.setReturnValue(DataComponents.capacity(base, grade));
    }

    @Inject(method = "getDisplayName", at = @At("HEAD"), cancellable = true)
    private void highway$name(CallbackInfoReturnable<String> ci) {
        var map = highway$view();
        var name = map.getOrDefault(CUSTOM_NAME, map.get(ITEM_NAME));
        if (name != null) ci.setReturnValue(name.getString());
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
        var root = result.getReturnValue();
        // R196 reads damage before quality and before a stack can supply its own capacity.
        // Store these together, so only the final combination is validated.
        root.removeTag("damage");
        root.removeTag("quality");
        root.removeTag("is_artifact");
        // The runtime tag is a mutable projection, never a second saved source.
        root.removeTag("tag");
        ComponentSerialization.write(root, ItemStackSerialization.payload((ItemStack)(Object)this));
    }

    @Inject(method = "readFromNBT", at = @At("RETURN"), require = 1)
    private void highway$readComponents(NBTTagCompound tag, CallbackInfo ci) {
        highway$initialized = true;
        highway$components = null;
        try {
            var patch = ComponentSerialization.read(tag);
            ItemStackSerialization.validateHeader(subtype, patch);
            var defaults = highway$defaults();
            var changes = DataComponentPatch.builder();
            if (tag.hasKey("damage") && (damage != 0 || defaults.has(DAMAGE))) changes.set(DAMAGE, damage);
            if (tag.hasKey("quality") && quality != null) changes.set(QUALITY, quality);
            if (is_artifact) changes.set(ARTIFACT, Unit.INSTANCE);
            if (stackTagCompound != null) {
                changes.set(highway$nativePayloads());
                var name = StackTags.name(stackTagCompound);
                var data = StackTags.data(stackTagCompound);
                if (name != null) changes.set(CUSTOM_NAME, name);
                if (data != null) changes.set(CUSTOM_DATA, data);
                if (stackTagCompound.hasKey("ench"))
                    changes.set(ENCHANTMENTS, StackTags.read(stackTagCompound, "ench", ItemEnchantments.EMPTY));
                if (stackTagCompound.hasKey("StoredEnchantments"))
                    changes.set(STORED_ENCHANTMENTS, StackTags.read(stackTagCompound, "StoredEnchantments", ItemEnchantments.EMPTY));
            }
            damage = defaults.getOrDefault(DAMAGE, 0);
            quality = defaults.get(QUALITY);
            is_artifact = defaults.has(ARTIFACT);
            stackTagCompound = null;
            var merged = changes.addAll(patch).build();
            if (merged.isEmpty()) highway$projectVariant(defaults, subtype);
            else highway$mutable().applyPatch(merged);
        } finally { highway$loading = false; }
    }

    @Unique
    private void highway$copyInto(ItemStack target) {
        highway$view();
        var destination = (ItemStackMixin) (Object) target;
        destination.highway$item = highway$item;
        destination.highway$componentItem = itemID;
        destination.highway$components = highway$components == null || highway$componentItem != itemID
                ? null : highway$components.copy(destination::highway$prototypeFor);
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

    @Unique
    private DataComponentMap highway$nativePayloads() {
        return StackPayloads.read(stackTagCompound, Item.itemsList[itemID] instanceof net.minecraft.ItemPotion ? subtype : -1);
    }

    @Unique
    private DataComponentMap highway$payloads(DataComponentMap map) {
        var nativeTags = highway$nativePayloads();
        var potion = map.get(POTION_CONTENTS);
        if (Item.itemsList[itemID] instanceof net.minecraft.ItemPotion && !nativeTags.has(POTION_CONTENTS)
                && potion != null && potion.isBase(subtype))
            return DataComponentMap.builder().addAll(nativeTags).set(POTION_CONTENTS, potion).build();
        return nativeTags;
    }
}
