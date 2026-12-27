package net.minecraft.world.item;

import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

import java.util.*;
import java.util.function.Supplier;

/** Common registration data. Icons and contents are evaluated lazily on the client. */
public final class CreativeModeTab {
    public enum TabVisibility { PARENT_AND_SEARCH_TABS, PARENT_TAB_ONLY, SEARCH_TAB_ONLY }

    public record ItemDisplayParameters(HolderLookup.Provider holders) {}

    @FunctionalInterface
    public interface DisplayItemsGenerator {
        void accept(ItemDisplayParameters parameters, Output output);
    }

    @FunctionalInterface
    public interface Output {
        void accept(ItemStack stack, TabVisibility visibility);

        default void accept(ItemStack stack) { accept(stack, TabVisibility.PARENT_AND_SEARCH_TABS); }
        default void accept(Item item) { accept(new ItemStack(item)); }
        default void accept(Item item, TabVisibility visibility) { accept(new ItemStack(item), visibility); }
        default void accept(Block block) { accept(block, TabVisibility.PARENT_AND_SEARCH_TABS); }
        default void accept(Block block, TabVisibility visibility) {
            accept(Highway.getBlockItem(block).orElseThrow(() ->
                    new IllegalArgumentException("Creative block has no item form: " + block.blockID)), visibility);
        }
        default void acceptAll(Collection<ItemStack> stacks) { stacks.forEach(this::accept); }
        default void acceptAll(Collection<ItemStack> stacks, TabVisibility visibility) {
            stacks.forEach(stack -> accept(stack, visibility));
        }
    }

    private final String title;
    private final Supplier<ItemStack> icon;
    private final DisplayItemsGenerator generator;
    private final List<Identifier> before, after;

    private CreativeModeTab(Builder builder) {
        title = Objects.requireNonNull(builder.title, "Missing creative tab translation key");
        icon = Objects.requireNonNull(builder.icon, "Missing creative tab icon");
        generator = builder.generator;
        before = List.copyOf(builder.before);
        after = List.copyOf(builder.after);
    }

    public static Builder builder() { return new Builder(); }
    public String getDisplayName() { return title; }
    public ItemStack getIconItem() { return Objects.requireNonNull(icon.get(), "Null creative tab icon").copy(); }
    public List<Identifier> getTabsBefore() { return before; }
    public List<Identifier> getTabsAfter() { return after; }
    public void displayItems(ItemDisplayParameters parameters, Output output) { generator.accept(parameters, output); }

    public static final class Builder {
        private String title;
        private Supplier<ItemStack> icon;
        private DisplayItemsGenerator generator = (parameters, output) -> {};
        private final List<Identifier> before = new ArrayList<>(), after = new ArrayList<>();

        private Builder() {}
        public Builder title(String translationKey) {
            if (translationKey.isBlank()) throw new IllegalArgumentException("Empty creative tab title");
            title = translationKey;
            return this;
        }
        public Builder icon(Supplier<ItemStack> icon) { this.icon = icon; return this; }
        public Builder displayItems(DisplayItemsGenerator generator) {
            this.generator = Objects.requireNonNull(generator);
            return this;
        }
        /** These tabs precede the new tab, following NeoForge's naming convention. */
        public Builder withTabsBefore(Identifier... ids) { before.addAll(List.of(ids)); return this; }
        public Builder withTabsAfter(Identifier... ids) { after.addAll(List.of(ids)); return this; }
        @SafeVarargs public final Builder withTabsBefore(ResourceKey<CreativeModeTab>... keys) {
            for (var key : keys) before.add(key.identifier());
            return this;
        }
        @SafeVarargs public final Builder withTabsAfter(ResourceKey<CreativeModeTab>... keys) {
            for (var key : keys) after.add(key.identifier());
            return this;
        }
        public CreativeModeTab build() { return new CreativeModeTab(this); }
    }
}
