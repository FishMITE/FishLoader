package org.moddedmite.fishloader.builtin.highway.game.registry;

import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.block.BlockInitialization;

import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.resources.Identifier;

import java.util.BitSet;
import java.util.function.Supplier;

/** The constructor hooks are called from transformed MITE classes, including during vanilla bootstrap. */
public final class ConstructionContext {
    private enum Step { TAKE_BLOCK, TAKE_ITEM, WRITE_BLOCK, EXPECT_FORM, WRITE_ITEM, DONE }

    private static final ThreadLocal<ConstructionContext> CURRENT = new ThreadLocal<>();
    private static volatile BitSet claimed = new BitSet();
    private static volatile BitSet blockOnly = new BitSet();
    private final Identifier name;
    private final int slot;
    private final int itemSlot;
    private static volatile BitSet claimedBlocks = new BitSet();
    private static int[] forms = new int[RuntimeSlots.BLOCK_COUNT];

    public static int formId(Block block) {
        int id = block.blockID;
        return forms[id] == 0 ? id : forms[id];
    }

    int itemSlot() { return itemSlot; }

    public static int formArgument(int argument) {
        var context = CURRENT.get();
        if (context != null && context.step == Step.WRITE_ITEM && context.slot == argument + RuntimeSlots.ITEM_OFFSET) {
            return context.itemSlot - RuntimeSlots.ITEM_OFFSET;
        }
        return argument;
    }
    private Step step;

    ConstructionContext(Identifier name, int slot, boolean block) {
        this(name, slot, block, slot);
    }

    ConstructionContext(Identifier name, int slot, boolean block, int itemSlot) {
        this.itemSlot = itemSlot;
        this.name = name;
        this.slot = slot;
        step = block ? Step.TAKE_BLOCK : Step.TAKE_ITEM;
    }

    int slot() {
        return slot;
    }

    static void claim(BitSet reservations, BitSet unpaired, BitSet blocks) {
        if (blocks.length() > forms.length) {
            forms = java.util.Arrays.copyOf(forms, RuntimeSlots.grow(forms.length, blocks.length(), RuntimeSlots.BLOCK_LIMIT));
        }
        var pending = (BitSet) claimedBlocks.clone();
        pending.or(blocks);
        claimedBlocks = pending;
        var next = (BitSet) claimed.clone();
        next.or(reservations);
        claimed = next;
        if (!unpaired.isEmpty()) {
            var updated = (BitSet) blockOnly.clone();
            updated.or(unpaired);
            blockOnly = updated;
        }
    }

    static boolean claimedItem(int slot) {
        return claimed.get(slot);
    }

    static boolean claimed(int slot) {
        return claimedBlocks.get(slot);
    }

    <T> T construct(Supplier<T> factory) {
        checkRegistryMutation();
        CURRENT.set(this);
        try {
            T value = factory.get();
            if (step != Step.DONE) throw new IllegalStateException("Incomplete construction of " + name + " at " + step);
            return value;
        } finally {
            CURRENT.remove();
        }
    }

    public static void checkRegistryMutation() {
        var context = CURRENT.get();
        if (context != null) throw new IllegalStateException("Registry mutation while constructing " + context.name);
    }

    public static boolean isConstructing() { return CURRENT.get() != null; }

    private void advance(Step expected, Step next) {
        if (step != expected) throw new IllegalStateException("Unexpected " + expected + " for " + name + " at " + step);
        step = next;
    }

    public static boolean isBlockOnly(int slot) {
        return slot > 0 && blockOnly.get(slot);
    }

    void finishBlockOnly() {
        advance(Step.EXPECT_FORM, Step.DONE);
    }

    void expectBlockItem() {
        advance(Step.EXPECT_FORM, Step.WRITE_ITEM);
        forms[slot] = itemSlot;
    }

    private static ConstructionContext current() {
        var context = CURRENT.get();
        if (context == null) throw new IllegalStateException("Use Highway registration for ID-free constructors");
        return context;
    }

    public static Identifier currentName() {
        return current().name;
    }

    public static String defaultName() {
        return current().name.toLanguageKey().replace('/', '.');
    }

    public static String defaultTexture(String explicit) {
        return explicit == null ? current().name.toString() : explicit;
    }

    public static String description(Block block, String key) {
        return key == null ? block.getUnlocalizedName() : key;
    }

    public static String description(Item item, String key) {
        if (item instanceof ItemBlock form && form.getBlock() != null) {
            return ((BlockInitialization) form.getBlock()).getDescriptionId();
        }
        return key == null ? item.getUnlocalizedName() : key;
    }

    public static int takeBlockId() {
        var context = current();
        context.advance(Step.TAKE_BLOCK, Step.WRITE_BLOCK);
        return context.slot;
    }

    public static int takeItemId() {
        var context = current();
        context.advance(Step.TAKE_ITEM, Step.WRITE_ITEM);
        return context.slot - RuntimeSlots.ITEM_OFFSET;
    }

    public static void checkBlockWrite(int slot) {
        if (slot <= 0 || slot >= RuntimeSlots.BLOCK_LIMIT || (slot >= RuntimeSlots.BLOCK_COUNT && CURRENT.get() == null)) {
            throw new IllegalArgumentException("Invalid block slot " + slot);
        }
        checkWrite(slot, Step.WRITE_BLOCK, Step.EXPECT_FORM);
    }

    public static void checkItemWrite(int argument) {
        if (argument < -RuntimeSlots.ITEM_OFFSET || argument >= RuntimeSlots.ITEM_LIMIT - RuntimeSlots.ITEM_OFFSET) {
            throw new IllegalArgumentException("Invalid item constructor argument " + argument);
        }
        if (argument >= RuntimeSlots.ITEM_COUNT - RuntimeSlots.ITEM_OFFSET && CURRENT.get() == null) {
            throw new IllegalArgumentException("Extended item slots require Highway registration");
        }
        checkWrite(argument + RuntimeSlots.ITEM_OFFSET, Step.WRITE_ITEM, Step.DONE);
    }

    private static void checkWrite(int slot, Step expected, Step next) {
        RegistryBootstrap.checkNumericWrite(slot);
        var context = CURRENT.get();
        if (context != null) {
            if ((expected == Step.WRITE_BLOCK ? context.slot : context.itemSlot) != slot) throw new IllegalStateException("Unexpected slot " + slot + " for " + context.name);
            context.advance(expected, next);
        } else if ((expected == Step.WRITE_BLOCK ? claimedBlocks : claimed).get(slot)) {
            throw new IllegalStateException("Highway already reserved slot " + slot);
        }
    }
}
