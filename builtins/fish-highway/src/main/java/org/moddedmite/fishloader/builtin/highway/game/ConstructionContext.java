package org.moddedmite.fishloader.builtin.highway.game;

import net.minecraft.resources.Identifier;

import java.util.BitSet;
import java.util.function.Supplier;

/** The constructor hooks are called from transformed MITE classes, including during vanilla bootstrap. */
public final class ConstructionContext {
    private enum Step { TAKE_BLOCK, TAKE_ITEM, WRITE_BLOCK, EXPECT_FORM, WRITE_ITEM, DONE }

    private static final ThreadLocal<ConstructionContext> CURRENT = new ThreadLocal<>();
    private static volatile BitSet claimed = new BitSet();
    private final Identifier name;
    private final int slot;
    private Step step;

    ConstructionContext(Identifier name, int slot, boolean block) {
        this.name = name;
        this.slot = slot;
        step = block ? Step.TAKE_BLOCK : Step.TAKE_ITEM;
    }

    int slot() {
        return slot;
    }

    static void claim(BitSet reservations) {
        var next = (BitSet) claimed.clone();
        next.or(reservations);
        claimed = next;
    }

    static boolean claimed(int slot) {
        return claimed.get(slot);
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

    private void advance(Step expected, Step next) {
        if (step != expected) throw new IllegalStateException("Unexpected " + expected + " for " + name + " at " + step);
        step = next;
    }

    void expectBlockItem() {
        advance(Step.EXPECT_FORM, Step.WRITE_ITEM);
    }

    private static ConstructionContext current() {
        var context = CURRENT.get();
        if (context == null) throw new IllegalStateException("Use Highway registration for ID-free constructors");
        return context;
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
        if (slot <= 0 || slot >= RuntimeSlots.BLOCK_COUNT) {
            throw new IllegalArgumentException("Invalid block slot " + slot);
        }
        checkWrite(slot, Step.WRITE_BLOCK, Step.EXPECT_FORM);
    }

    public static void checkItemWrite(int argument) {
        if (argument < -RuntimeSlots.ITEM_OFFSET || argument >= RuntimeSlots.ITEM_COUNT - RuntimeSlots.ITEM_OFFSET) {
            throw new IllegalArgumentException("Invalid item constructor argument " + argument);
        }
        checkWrite(argument + RuntimeSlots.ITEM_OFFSET, Step.WRITE_ITEM, Step.DONE);
    }

    private static void checkWrite(int slot, Step expected, Step next) {
        RegistryBootstrap.checkNumericWrite(slot);
        var context = CURRENT.get();
        if (context != null) {
            if (context.slot != slot) throw new IllegalStateException("Unexpected slot " + slot + " for " + context.name);
            context.advance(expected, next);
        } else if (claimed.get(slot)) {
            throw new IllegalStateException("Highway already reserved slot " + slot);
        }
    }
}
