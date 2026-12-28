package net.neoforged.neoforge.capabilities;

import java.util.*;
import net.minecraft.Block;
import net.minecraft.Entity;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.TileEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

public final class RegisterCapabilitiesEvent extends Event implements IModBusEvent {
    final org.moddedmite.fishloader.builtin.highway.game.transfer.CapabilityReport report =
            new org.moddedmite.fishloader.builtin.highway.game.transfer.CapabilityReport();
    private String mod;

    RegisterCapabilitiesEvent forMod(String id) {
        mod = id;
        return this;
    }

    private Thread owner = Thread.currentThread();

    RegisterCapabilitiesEvent() {}
    void close() { owner = null; }

    private void checkOpen() {
        if (Thread.currentThread() != owner)
            throw new IllegalStateException("Capability registration outside RegisterCapabilitiesEvent");
    }

    private <K, P> void add(BaseCapability<?, ?> cap, Map<K, List<P>> providers, P provider, Collection<K> targets) {
        checkOpen();
        Objects.requireNonNull(provider);
        if (targets.isEmpty()) throw new IllegalArgumentException("Missing capability targets");
        targets.forEach(Objects::requireNonNull);
        for (K target : targets) {
            var chain = providers.computeIfAbsent(target, ignored -> new ArrayList<>());
            chain.add(provider);
            report.record(cap, target, mod, chain.size());
        }
    }

    public <T, C> void registerBlock(BlockCapability<T, C> cap, IBlockCapabilityProvider<T, C> provider, Block... blocks) {
        add(cap, cap.providers, provider, Arrays.asList(blocks));
    }

    public <T, C, B extends TileEntity> void registerBlockEntity(BlockCapability<T, C> cap,
            BlockEntityType<B> type, ICapabilityProvider<? super B, C, T> provider) {
        Objects.requireNonNull(provider);
        add(cap, cap.providers, (level, pos, state, tile, context) -> {
            if (tile == null || Highway.getBlockEntityType(tile.getClass()).orElse(null) != type) return null;
            @SuppressWarnings("unchecked") B bound = (B) tile;
            return provider.getCapability(bound, context);
        }, type.getValidBlocks());
    }

    public <T, C, E extends Entity> void registerEntity(EntityCapability<T, C> cap,
            EntityType<E> type, ICapabilityProvider<? super E, C, T> provider) {
        Objects.requireNonNull(provider);
        add(cap, cap.providers, (entity, context) -> {
            // Dispatch selects providers by the entity's exact registered type.
            @SuppressWarnings("unchecked") E bound = (E) entity;
            return provider.getCapability(bound, context);
        }, List.of(type));
    }

    public <T, C> void registerItem(ItemCapability<T, C> cap, ICapabilityProvider<ItemStack, C, T> provider, Item... items) {
        add(cap, cap.providers, provider, Arrays.asList(items));
    }

    public boolean isBlockRegistered(BlockCapability<?, ?> cap, Block block) { return cap.providers.containsKey(block); }
    public boolean isEntityRegistered(EntityCapability<?, ?> cap, EntityType<?> type) { return cap.providers.containsKey(type); }
    public boolean isItemRegistered(ItemCapability<?, ?> cap, Item item) { return cap.providers.containsKey(item); }

    public void setProxyable(BlockCapability<?, ?> cap) {
        checkOpen();
        cap.allowProxy();
    }

    public void setNonProxyable(BlockCapability<?, ?> cap) {
        checkOpen();
        cap.denyProxy();
    }
}
