package org.moddedmite.fishloader.builtin.highway.game;

import net.minecraft.Block;
import org.moddedmite.fishloader.builtin.highway.game.serialization.PreviewReport;
import net.minecraft.Entity;
import org.moddedmite.fishloader.api.event.ModEvents;
import net.neoforged.fml.event.lifecycle.*;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.minecraft.Item;
import net.minecraft.TileEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.xiaoyu233.fml.LifecyclePhase;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.builtin.highway.api.LegacyBindings;
import org.moddedmite.fishloader.builtin.highway.api.LegacyTypes;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryLayout;
import org.moddedmite.fishloader.builtin.highway.game.serialization.StatSerialization;

import java.util.concurrent.atomic.AtomicBoolean;

/** One lifecycle per game class loader. Numeric constructors may run before either table exists. */
public final class RegistryBootstrap {
    private enum State { UNINITIALIZED, BOOTSTRAPPING, REGISTERING, DISPATCHING, FREEZING, FROZEN, FAILED }

    private static final AtomicBoolean WRITING = new AtomicBoolean();
    private static volatile State state = State.UNINITIALIZED;
    private static Throwable failure;

    private RegistryBootstrap() {}

    public static void initialize(Registry<Block> blocks, Registry<Item> items) {
        if (state != State.UNINITIALIZED) throw new IllegalStateException("Registry bootstrap during " + state);
        state = State.BOOTSTRAPPING;
        try {
            // Attach both tables before Block.<clinit> can re-enter the legacy recipe events.
            LegacyBindings.of(Block.class).attach(blocks, ConstructionContext::claimed);
            LegacyBindings.of(Item.class).attach(items, ConstructionContext::claimedItem);
            VanillaBindings.bootstrap(blocks, items);
            VanillaEntityBindings.bootstrap();
            VanillaEffectBindings.bootstrap();
            EntitySlots.attach(BuiltInRegistries.ENTITY_TYPE);
            LegacyEntityBindings.attach();
            checkWritable();
            state = State.REGISTERING;
        } catch (RuntimeException | Error error) {
            fail(error);
            throw error;
        }
    }

    public static boolean freezing() {
        return state == State.FREEZING;
    }

    public static boolean frozen() {
        return state == State.FROZEN;
    }

    static void fail(Throwable error) {
        if (state != State.FAILED) {
            failure = error;
            state = State.FAILED;
            closeLegacy();
        }
    }

    private static void closeLegacy() {
        LegacyTypes.of(Entity.class).close();
        LegacyTypes.of(TileEntity.class).close();
        LegacyBindings.of(Block.class).close();
        LegacyBindings.of(Item.class).close();
    }

    public static void checkWritable() {
        ConstructionContext.checkRegistryMutation();
        checkNumericWrite(-1);
    }

    static void beginWrite() {
        if (!WRITING.compareAndSet(false, true)) throw new IllegalStateException("Nested or concurrent registration");
    }

    static void endWrite() {
        WRITING.set(false);
    }

    static void checkNumericWrite(int slot) {
        var current = state;
        if (current == State.FREEZING || current == State.FROZEN || current == State.FAILED) {
            throw new IllegalStateException("Registry write during " + current
                    + (slot < 0 ? "" : " at slot " + slot), failure);
        }
    }

    /** Called only at the two game startup boundaries, never on arbitrary StatList calls. */
    public static void finish() {
        if (frozen()) return;
        checkWritable();
        var loader = Loader.getInstance();
        if (loader.getLifecyclePhase() != LifecyclePhase.INITIALIZED) {
            throw new IllegalStateException("Cannot freeze during " + loader.getLifecyclePhase());
        }
        BuiltInRegistries.bootStrap();
        if (state != State.REGISTERING) throw new IllegalStateException("Cannot freeze during " + state);
        state = State.DISPATCHING;
        // Listener factories acquire Highway's write guard themselves.
        try {
            for (Registry<?> registry : java.util.List.of(BuiltInRegistries.DATA_COMPONENT_TYPE,
                    BuiltInRegistries.BLOCK, BuiltInRegistries.ITEM, BuiltInRegistries.ENTITY_TYPE,
                    BuiltInRegistries.BLOCK_ENTITY_TYPE, BuiltInRegistries.POTION, BuiltInRegistries.ENCHANTMENT)) {
                ModEvents.broadcast(() -> new RegisterEvent(registry));
            }
        } catch (RuntimeException | Error failure) {
            fail(failure);
            throw failure;
        }
        beginWrite();
        try {
            checkWritable();
            if (loader.hasMod("fish-legacy") && (!LegacyBindings.of(Block.class).eventsComplete()
                    || !LegacyBindings.of(Item.class).eventsComplete())) {
                throw new IllegalStateException("Legacy item and block events did not complete before freeze");
            }
            if (loader.hasMod("fish-legacy")) LegacyEntityBindings.initializeEvents();
            LegacyBindings.of(Block.class).applyConfigured();
            LegacyBindings.of(Item.class).applyConfigured();
            state = State.FREEZING;
            closeLegacy();
            var report = RegistryReport.validate();
            BuiltInRegistries.BLOCK.freeze();
            BuiltInRegistries.ITEM.freeze();
            BuiltInRegistries.DATA_COMPONENT_TYPE.freeze();
            BuiltInRegistries.ENTITY_TYPE.freeze();
            BuiltInRegistries.BLOCK_ENTITY_TYPE.freeze();
            BuiltInRegistries.POTION.freeze();
            BuiltInRegistries.ENCHANTMENT.freeze();
            var tags = new TagLoader.Startup();
            BuiltInRegistries.bindStartupTags(tags);
            LootPacks.install();
            CraftingPacks.install();
            AdvancementPacks.install();
            StatSerialization.initialize();
            RuntimeStates.initialize();
            RegistryLayout.initialize();
            state = State.FROZEN;
            report.publish(tags);
        } catch (RuntimeException | Error error) {
            fail(error);
            throw error;
        } finally {
            endWrite();
        }
        ModEvents.broadcast(FMLCommonSetupEvent::new);
        if (loader.getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT)
            ModEvents.broadcast(FMLClientSetupEvent::new);
        else ModEvents.broadcast(FMLDedicatedServerSetupEvent::new);
        ModEvents.broadcast(FMLLoadCompleteEvent::new);
        PreviewReport.requested();
    }
}
