package org.moddedmite.fishloader.builtin.highway.game.registry;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.OverworldBiomes;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentReport;
import org.moddedmite.fishloader.builtin.highway.game.block.state.RuntimeStates;
import org.moddedmite.fishloader.builtin.highway.game.client.creativetab.ClientCreativeTabs;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntitySlots;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;
import org.moddedmite.fishloader.builtin.highway.game.entity.LegacyEntityBindings;
import org.moddedmite.fishloader.builtin.highway.game.entity.LivingAttributes;
import org.moddedmite.fishloader.builtin.highway.game.entity.VanillaEntityBindings;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import org.moddedmite.fishloader.builtin.highway.game.reload.DatapackRegistries;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles;
import org.moddedmite.fishloader.builtin.highway.game.resources.StartupTags;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.data.loading.DatagenModLoader;
import net.neoforged.neoforge.common.NeoForgeEventHandler;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;
import net.minecraft.Block;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.minecraft.resources.ResourceKey;
import java.util.*;
import net.minecraft.Entity;
import org.moddedmite.fishloader.api.event.ModEvents;
import net.neoforged.fml.event.lifecycle.*;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.ModifyRegistriesEvent;
import net.neoforged.neoforge.registries.RegistryManager;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.NeoForgeRegistryCallbacks;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.Item;
import net.minecraft.TileEntity;
import net.minecraft.core.Registry;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.Fluids;
import net.xiaoyu233.fml.LifecyclePhase;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.builtin.highway.api.LegacyBindings;
import org.moddedmite.fishloader.builtin.highway.api.LegacyTypes;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryLayout;
import org.moddedmite.fishloader.builtin.highway.game.serialization.StatSerialization;

import java.util.concurrent.atomic.AtomicBoolean;

/** One lifecycle per game class loader. Numeric constructors may run before either table exists. */
public final class RegistryBootstrap {
    private enum State { UNINITIALIZED, BOOTSTRAPPING, REGISTERING, CREATING, DISPATCHING, FREEZING, FROZEN, FAILED }

    private static final AtomicBoolean WRITING = new AtomicBoolean();
    private static volatile State state = State.UNINITIALIZED;
    private static Throwable failure;

    private RegistryBootstrap() {}

    private static volatile HolderLookup.Provider clientTables = HolderLookup.Provider.EMPTY;

    /** Client registries stay outside the common lookup used for server data. */
    public static <T> Registry<T> getBuiltinRegistry(ResourceKey<? extends Registry<T>> key) {
        return clientTables.lookupRegistry(key).orElseGet(() ->
                HolderLookup.Provider.builtins().lookupRegistry(key).orElse(null));
    }

    private static final Map<DeferredRegister<?>, String> plans = new LinkedHashMap<>();

    public static boolean acceptingDeclarations() {
        return state == State.UNINITIALIZED || state == State.BOOTSTRAPPING || state == State.REGISTERING;
    }

    public static boolean started() {
        return state != State.UNINITIALIZED;
    }

    public static void track(DeferredRegister<?> plan, IEventBus bus) {
        if (!acceptingDeclarations()) throw new IllegalStateException("Late register during " + state);
        plans.put(plan, ModEvents.owner(bus));
    }

    private static final Map<Identifier, Registry<?>> custom = new TreeMap<>(Identifier::compareNamespaced);

    public static <T> void addRegistry(Registry<T> registry) {
        if (state != State.CREATING) throw new IllegalStateException("Expected NewRegistryEvent during registry creation");
        var key = registry.key();
        if (!key.equals(ResourceKey.createRegistryKey(key.identifier())))
            throw new IllegalArgumentException("Invalid registry key " + key);
        if (key.equals(NeoForgeRegistries.Keys.CONDITION_CODECS)
                || HolderLookup.Provider.builtins().lookupRegistry(key).isPresent()
                || custom.putIfAbsent(key.identifier(), registry) != null)
            throw new IllegalArgumentException("Duplicate registry " + key);
    }

    private static volatile Map<ResourceKey<Registry<?>>, Map<Identifier, DataMapType<?, ?>>> dataMaps = Map.of();

    public static Map<ResourceKey<Registry<?>>, Map<Identifier, DataMapType<?, ?>>> dataMaps() {
        return dataMaps;
    }

    private static void registerDataMaps(HolderLookup.Provider lookup) {
        var types = new LinkedHashMap<ResourceKey<Registry<?>>, Map<Identifier, DataMapType<?, ?>>>();
        var owner = Thread.currentThread();
        var open = new AtomicBoolean(true);
        try {
            java.util.function.Consumer<DataMapType<?, ?>> register = type -> {
                if (Thread.currentThread() != owner || !open.get())
                    throw new IllegalStateException("Data map registration is closed");
                var id = type.registryKey().identifier();
                boolean world = id.getNamespace().equals("minecraft") && (id.getPath().equals("dimension")
                        || id.getPath().equals("dimension_type") || id.getPath().startsWith("worldgen/"));
                boolean dynamic = DatapackRegistries.INSTANCE.contains(type.registryKey());
                if (!world && !dynamic && lookup.lookupRegistry(type.registryKey()).isEmpty())
                    throw new IllegalArgumentException("Unknown registry " + type.registryKey() + " for " + type.id());
                if ((world || dynamic && !DatapackRegistries.INSTANCE.synced(type.registryKey())) && type.networkCodec() != null)
                    throw new UnsupportedOperationException("Data map sync is unavailable for " + type.id());
                @SuppressWarnings("unchecked")
                var key = (ResourceKey<Registry<?>>) (ResourceKey<?>) type.registryKey();
                var entries = types.computeIfAbsent(key, ignored -> new LinkedHashMap<>());
                if (entries.putIfAbsent(type.id(), type) != null)
                    throw new IllegalArgumentException("Duplicate data map " + type.id() + " in " + key);
            };
            MiteDataMaps.TYPES.forEach(register);
            register.accept(NeoForgeDataMaps.FLAMMABLE);
            register.accept(NeoForgeDataMaps.FLUID_TEMPERATURES);
            register.accept(NeoForgeDataMaps.MONSTER_ROOM_MOBS);
            ModEvents.broadcast(() -> new RegisterDataMapTypesEvent(register));
        } finally {
            open.set(false);
        }
        types.replaceAll((key, entries) -> Map.copyOf(entries));
        dataMaps = Map.copyOf(types);
    }

    private static <T> void bindInitialTags(Registry<T> registry, StartupTags tags) {
        if (registry instanceof net.minecraft.core.MappedRegistry<T> mapped)
            tags.load(mapped).apply();
    }

    private static void preflight(List<Registry<?>> registries) {
        var seen = new HashMap<ResourceKey<?>, DeferredHolder<?, ?>>();
        RegistrationDiagnostics.begin(registries);
        plans.forEach((plan, owner) -> plan.getEntries().forEach(holder -> RegistrationDiagnostics.declare(owner, holder)));
        for (var plan : plans.keySet()) {
            var registry = registries.stream().filter(r -> r.key().equals(plan.getRegistryKey())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Unsupported registry " + plan.getRegistryKey()));
            for (var holder : plan.getEntries()) {
                var previous = seen.putIfAbsent(holder.key(), holder);
                if (previous != null || registry.keySet().contains(holder.getId()))
                    throw new IllegalArgumentException("Duplicate registration " + holder.key() + " between "
                            + RegistrationDiagnostics.describe(previous) + " and " + RegistrationDiagnostics.describe(holder));
            }
        }
        plans.clear();
    }

    private static boolean itemStatsReady;
    private static boolean blockStatsPending;

    public static void initBreakableStats() {
        if (itemStatsReady) net.minecraft.StatList.initBreakableStats();
        else blockStatsPending = true;
    }

    public static void initStats() {
        net.minecraft.StatList.initStats();
        itemStatsReady = true;
        if (blockStatsPending) {
            blockStatsPending = false;
            net.minecraft.StatList.initBreakableStats();
        }
    }

    // Legacy recipe events can run inside Block.<clinit>, before the loader starts the Mod entrypoints.
    public static void attach(Registry<Block> blocks, Registry<Item> items) {
        items.addCallback(NeoForgeRegistryCallbacks.ItemCallbacks.INSTANCE);
        LegacyBindings.of(Block.class).attach(blocks, ConstructionContext::claimed);
        LegacyBindings.of(Item.class).attach(items, ConstructionContext::claimedItem);
    }

    public static void initialize(Registry<Block> blocks, Registry<Item> items) {
        if (state == State.FAILED) throw new IllegalStateException("Registry bootstrap failed", failure);
        if (state != State.UNINITIALIZED) return;
        state = State.BOOTSTRAPPING;
        try {
            net.minecraft.SharedConstants.tryDetectVersion();
            Registry.register(blocks, "minecraft:air", net.minecraft.Blocks.AIR);
            LegacyBindings.of(Block.class).markOriginal(0);
            Registry.register(items, "minecraft:air", net.minecraft.Items.AIR);
            LegacyBindings.of(Item.class).markOriginal(0);
            VanillaBindings.bootstrap(blocks, items);
            net.minecraft.world.item.CreativeModeTabs.bootstrap(BuiltInRegistries.CREATIVE_MODE_TAB);
            VanillaEntityBindings.bootstrap();
            VanillaEffectBindings.bootstrap();
            Registry.register(BuiltInRegistries.FLUID, "minecraft:empty", Fluids.EMPTY);
            Registry.register(BuiltInRegistries.FLUID, "minecraft:water", Fluids.WATER);
            Registry.register(BuiltInRegistries.FLUID, "minecraft:lava", Fluids.LAVA);
            Registry.register(BuiltInRegistries.FLUID, "neoforge:milk", Fluids.MILK);
            Registry.register(BuiltInRegistries.FLUID, "minecraft:flowing_water", Fluids.FLOWING_WATER);
            Registry.register(BuiltInRegistries.FLUID, "minecraft:flowing_lava", Fluids.FLOWING_LAVA);
            Registry.register(BuiltInRegistries.FLUID, "neoforge:flowing_milk", Fluids.FLOWING_MILK);
            EntitySlots.attach(BuiltInRegistries.ENTITY_TYPE);
            LegacyEntityBindings.attach();
            checkWritable();
            HolderLookup.Provider.bindBuiltins(() -> HolderLookup.Provider.create(
                    BuiltInRegistries.MATERIAL, blocks, items, BuiltInRegistries.ENTITY_TYPE,
                    BuiltInRegistries.BLOCK_ENTITY_TYPE, BuiltInRegistries.MOB_EFFECT, BuiltInRegistries.POTION, BuiltInRegistries.NATIVE_ENCHANTMENT,
                    BuiltInRegistries.CURSE, BuiltInRegistries.DATA_COMPONENT_TYPE,
                    BuiltInRegistries.DATA_COMPONENT_PREDICATE_TYPE, BuiltInRegistries.FLUID));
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

    /** Called in Knot after discovery, before any mod entrypoint or generator runs. */
    public static void beginDataGeneration() {
        beginDataGeneration(() -> {});
    }

    public static void beginDataGeneration(Runnable registerListeners) {
        if (Loader.getInstance().getLifecyclePhase() != LifecyclePhase.READY)
            throw new IllegalStateException("Data generation requires a fresh loader");
        DatagenModLoader.beginDataGeneration();
        BuiltInRegistries.bootStrap();
        net.xiaoyu233.fml.relaunch.ModEntrypoints.initializeData();
        registerListeners.run();
        begin();
    }

    /** Called only at the two game startup boundaries, never on arbitrary StatList calls. */
    public static void finish() {
        if (DatagenModLoader.isRunningDataGen()) throw new IllegalStateException("Game startup during data generation");
        if (frozen()) return;
        begin();
    }

    // The verifier can resolve ClientRegistryManager when merging the two branches of a conditional.
    private static final class Client {
        static RegistryManager manager() {
            return net.neoforged.neoforge.client.registries.ClientRegistryManager.INSTANCE;
        }

        static void initializeRegistries() {
            ModEvents.broadcast(net.neoforged.neoforge.client.event.InitializeClientRegistriesEvent::new);
        }
    }

    private static void begin() {
        checkWritable();
        var loader = Loader.getInstance();
        if (loader.getLifecyclePhase() != LifecyclePhase.INITIALIZED) {
            throw new IllegalStateException("Cannot freeze during " + loader.getLifecyclePhase());
        }
        BuiltInRegistries.bootStrap();
        if (state != State.REGISTERING) throw new IllegalStateException("Cannot freeze during " + state);
        net.neoforged.fml.config.ModConfig.freeze();
        state = State.CREATING;
        try {
            boolean client = loader.getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT;
            RegistryManager manager = client ? Client.manager() : RegistryManager.INSTANCE;
            manager.postNewRegistryEvent();
            manager.validateRegistries();
            manager.postRegisterEvents();
            var report = RegistryReport.validate();
            RuntimeStates.initialize();
            net.neoforged.neoforge.common.crafting.RecipePropertySetManager.init();
            state = State.FROZEN;
            if (!DatagenModLoader.isRunningDataGen()) startGame(report);
            if (client) Client.initializeRegistries();
            RegistrationDiagnostics.finish(state.name(), null);
        } catch (RuntimeException | Error error) {
            if (!DatagenModLoader.isRunningDataGen()) DataFiles.REPORT.finish(error, new com.google.gson.Gson()::toJson);
            RegistrationDiagnostics.finish(state.name(), error);
            fail(error);
            throw error;
        }
    }

    public static List<Registry<?>> createRegistries() {
        if (state != State.CREATING) throw new IllegalStateException("Registry creation during " + state);
        addRegistry(BuiltInRegistries.ENCHANTMENT_EFFECT_COMPONENT_TYPE);
        addRegistry(BuiltInRegistries.ENCHANTMENT_LEVEL_BASED_VALUE_TYPE);
        addRegistry(BuiltInRegistries.ENCHANTMENT_VALUE_EFFECT_TYPE);
        addRegistry(BuiltInRegistries.ENCHANTMENT_ENTITY_EFFECT_TYPE);
        addRegistry(BuiltInRegistries.ENCHANTMENT_LOCATION_BASED_EFFECT_TYPE);
        addRegistry(BuiltInRegistries.ENCHANTMENT_PROVIDER_TYPE);
        net.minecraft.world.item.enchantment.EnchantmentEffectComponents.bootstrap();
        net.minecraft.core.component.DataComponents.bootstrap();
        net.minecraft.core.component.predicates.DataComponentPredicates.bootstrap();
        addRegistry(BuiltInRegistries.CREATIVE_MODE_TAB);
        addRegistry(BuiltInRegistries.MENU);
        addRegistry(BuiltInRegistries.PARTICLE_TYPE);
        addRegistry(BuiltInRegistries.MEMORY_MODULE_TYPE);
        net.minecraft.world.entity.ai.memory.MemoryModuleType.bootstrap();
        addRegistry(BuiltInRegistries.SENSOR_TYPE);
        net.minecraft.world.entity.ai.sensing.SensorType.bootstrap();
        addRegistry(BuiltInRegistries.ACTIVITY);
        net.minecraft.world.entity.schedule.Activity.bootstrap();
        org.moddedmite.fishloader.builtin.highway.game.advancements.MiteAdvancements.bootstrap();
        addRegistry(BuiltInRegistries.POINT_OF_INTEREST_TYPE);
        net.minecraft.world.entity.ai.village.poi.PoiTypes.registerBuiltins();
        addRegistry(BuiltInRegistries.ATTRIBUTE_TYPE);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, "minecraft:dripping_dripstone_water",
                net.minecraft.core.particles.ParticleTypes.DRIPPING_DRIPSTONE_WATER);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, "minecraft:dripping_dripstone_lava",
                net.minecraft.core.particles.ParticleTypes.DRIPPING_DRIPSTONE_LAVA);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, "minecraft:flame", net.minecraft.core.particles.ParticleTypes.FLAME);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, "minecraft:smoke", net.minecraft.core.particles.ParticleTypes.SMOKE);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, "minecraft:crit", net.minecraft.core.particles.ParticleTypes.CRIT);
        net.minecraft.world.attribute.AttributeTypes.bootstrap();
        addRegistry(BuiltInRegistries.ENVIRONMENT_ATTRIBUTE);
        net.minecraft.world.attribute.EnvironmentAttributes.bootstrap();
        addRegistry(BuiltInRegistries.ATTRIBUTE);
        net.minecraft.world.entity.ai.attributes.Attributes.bootstrap();
        addRegistry(BuiltInRegistries.WORKBENCH_TIER);
        addRegistry(BuiltInRegistries.SOUND_EVENT);
        addRegistry(BuiltInRegistries.CUSTOM_STAT);
        addRegistry(BuiltInRegistries.RECIPE_TYPE);
        addRegistry(BuiltInRegistries.RECIPE_SERIALIZER);
        addRegistry(BuiltInRegistries.TRIGGER_TYPES);
        addRegistry(BuiltInRegistries.LOOT_POOL_ENTRY_TYPE);
        addRegistry(BuiltInRegistries.LOOT_CONDITION_TYPE);
        addRegistry(BuiltInRegistries.LOOT_FUNCTION_TYPE);
        addRegistry(BuiltInRegistries.LOOT_NUMBER_PROVIDER_TYPE);
        net.minecraft.world.level.storage.loot.LootRegistries.bootstrap();
        addRegistry(BuiltInRegistries.COMMAND_ARGUMENT_TYPE);
        net.minecraft.commands.arguments.SerializableArgumentTypes.bootstrap();
        addRegistry(BuiltInRegistries.COMMAND_SUGGESTION_TYPE);
        net.minecraft.commands.suggestions.SerializableSuggestionTypes.bootstrap();
        addRegistry(BuiltInRegistries.PERMISSION_TYPE);
        net.minecraft.server.permissions.PermissionTypes.bootstrap();
        addRegistry(BuiltInRegistries.PERMISSION_CHECK_TYPE);
        net.minecraft.server.permissions.PermissionCheckTypes.bootstrap();
        addRegistry(NeoForgeRegistries.BIOME_MODIFIER_SERIALIZERS);
        addRegistry(NeoForgeRegistries.STRUCTURE_MODIFIER_SERIALIZERS);
        net.neoforged.neoforge.common.world.BiomeModifiers.bootstrap();
        net.neoforged.neoforge.common.world.StructureModifiers.bootstrap();
        addRegistry(NeoForgeRegistries.GLOBAL_LOOT_MODIFIER_SERIALIZERS);
        net.neoforged.neoforge.common.loot.NeoForgeLootModifiers.bootstrap();
        addRegistry(NeoForgeRegistries.HOLDER_SET_TYPES);
        addRegistry(NeoForgeRegistries.INGREDIENT_TYPES);
        addRegistry(NeoForgeRegistries.FLUID_INGREDIENT_TYPES);
        CraftingPacks.bootstrap();
        addRegistry(NeoForgeRegistries.ATTACHMENT_TYPES);
        addRegistry(BuiltInRegistries.DENSITY_FUNCTION_TYPE);
        addRegistry(BuiltInRegistries.BIOME_SOURCE);
        addRegistry(BuiltInRegistries.MATERIAL_CONDITION_TYPE);
        addRegistry(BuiltInRegistries.FLOAT_PROVIDER_TYPE);
        addRegistry(BuiltInRegistries.HEIGHT_PROVIDER_TYPE);
        addRegistry(BuiltInRegistries.INT_PROVIDER_TYPE);
        addRegistry(BuiltInRegistries.CARVER_TYPE);
        addRegistry(BuiltInRegistries.FEATURE_TYPE);
        // Trigger the static registrations before dispatching RegisterEvent.
        java.util.Objects.requireNonNull(net.minecraft.world.level.levelgen.blockpredicates.BlockPredicateType.NOT);
        addRegistry(BuiltInRegistries.BLOCK_PREDICATE_TYPE);
        addRegistry(BuiltInRegistries.BLOCK_STATE_PROVIDER_TYPE);
        addRegistry(BuiltInRegistries.PLACEMENT_MODIFIER_TYPE);
        addRegistry(BuiltInRegistries.STRUCTURE_PROCESSOR);
        addRegistry(BuiltInRegistries.STRUCTURE_PLACEMENT);
        addRegistry(BuiltInRegistries.CHUNK_GENERATOR);
        org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions.flushWorldgenToRegistries();
        var event = new NewRegistryEvent();
        ModEvents.broadcast(() -> event);
        var registries = new ArrayList<>(List.<Registry<?>>of(BuiltInRegistries.ATTRIBUTE,
                BuiltInRegistries.DATA_COMPONENT_TYPE, BuiltInRegistries.PARTICLE_TYPE, BuiltInRegistries.MATERIAL,
                BuiltInRegistries.DATA_COMPONENT_PREDICATE_TYPE, BuiltInRegistries.FLUID, BuiltInRegistries.BLOCK,
                BuiltInRegistries.ITEM, BuiltInRegistries.ENTITY_TYPE, BuiltInRegistries.BLOCK_ENTITY_TYPE,
                BuiltInRegistries.MOB_EFFECT, BuiltInRegistries.POTION, BuiltInRegistries.NATIVE_ENCHANTMENT, BuiltInRegistries.CURSE,
                NeoForgeRegistries.CONDITION_SERIALIZERS));
        custom.values().stream().filter(table -> !registries.contains(table)).forEach(registries::add);
        var commonRegistries = List.copyOf(registries);
        var lookup = HolderLookup.Provider.create(commonRegistries.toArray(Registry<?>[]::new));
        HolderLookup.Provider.bindBuiltins(() -> lookup);
        DatapackRegistries.INSTANCE.collect(commonRegistries);
        ModEvents.broadcast(() -> new ModifyRegistriesEvent(commonRegistries, lookup));
        return commonRegistries;
    }

    public static void bindClientRegistries(List<Registry<?>> registries) {
        if (state != State.CREATING) throw new IllegalStateException("Client registry binding during " + state);
        clientTables = HolderLookup.Provider.create(registries.toArray(Registry<?>[]::new));
    }

    public static void beginRegistration(List<Registry<?>> registries) {
        if (state != State.CREATING) throw new IllegalStateException("Registry dispatch during " + state);
        state = State.DISPATCHING;
        preflight(registries);
    }

    public static void freezeCommonRegistries() {
        if (state != State.DISPATCHING) throw new IllegalStateException("Registry freeze during " + state);
        var loader = Loader.getInstance();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof net.minecraft.world.level.block.WorkbenchBlock bench) bench.tier();
            if (block instanceof net.minecraft.world.level.block.FurnaceBlock furnace) furnace.validatePair();
        }
        LivingAttributes.initialize();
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
            var extendingOpen = new java.util.concurrent.atomic.AtomicBoolean(true);
            EntityBindings.runBlockEntityExtensions(() -> {
                try {
                    ModEvents.broadcast(() -> new net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent(extendingOpen::get));
                } finally {
                    extendingOpen.set(false);
                }
                var strongboxType = BuiltInRegistries.BLOCK_ENTITY_TYPE.getValueOrThrow(Identifier.parse("mite:strongbox"));
                for (Block block : BuiltInRegistries.BLOCK) {
                    if (block instanceof net.minecraft.world.level.block.StrongboxBlock
                            && EntityBindings.blockEntity(block) == null) {
                        EntityBindings.addBlocks(strongboxType, block);
                    }
                }
            });
            state = State.FREEZING;
            OverworldBiomes.freeze();
            closeLegacy();
            HolderLookup.Provider.builtins().listRegistries().forEach(registry -> {
                if (registry instanceof net.minecraft.core.MappedRegistry<?> mapped && !mapped.isFrozen()) mapped.bindAllTagsToEmpty();
            });
            BuiltInRegistries.MATERIAL.freeze();
            BuiltInRegistries.BLOCK.freeze();
            BuiltInRegistries.ITEM.freeze();
            BuiltInRegistries.DATA_COMPONENT_TYPE.freeze();
            BuiltInRegistries.DATA_COMPONENT_PREDICATE_TYPE.freeze();
            BuiltInRegistries.ENTITY_TYPE.freeze();
            BuiltInRegistries.BLOCK_ENTITY_TYPE.freeze();
            BuiltInRegistries.FLUID.freeze();
            BuiltInRegistries.MOB_EFFECT.freeze();
            BuiltInRegistries.POTION.freeze();
            BuiltInRegistries.NATIVE_ENCHANTMENT.freeze();
            BuiltInRegistries.CURSE.freeze();
            NeoForgeRegistries.CONDITION_SERIALIZERS.freeze();
            custom.values().forEach(Registry::freeze);
            org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions.bindWorldgenRegistries();
            net.minecraft.world.entity.ai.village.poi.PoiTypes.bootstrap();
        } finally {
            endWrite();
        }
    }

    private static void startGame(RegistryReport report) {
        var loader = Loader.getInstance();
        net.neoforged.neoforge.common.world.chunk.ForcedChunkManager.init();
        registerDataMaps(HolderLookup.Provider.builtins());
        org.moddedmite.fishloader.builtin.highway.game.item.NativeItemDefaults.initialize(HolderLookup.Provider.builtins());
        if (loader.getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT) {
            net.neoforged.neoforge.event.RegisterTooltipAppendersEvent.install();
            ClientCreativeTabs.install();
        }
        var handler = new NeoForgeEventHandler();
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, handler::onCommandsRegister);
        NeoForge.EVENT_BUS.addListener(TagsUpdatedEvent.ServerDataLoad.class, handler::tagsUpdated);
        var tags = new StartupTags();
        HolderLookup.Provider.builtins().listRegistries().forEach(registry -> {
            if (registry instanceof Registry<?> table) bindInitialTags(table, tags);
        });
        net.neoforged.neoforge.transfer.fluid.BucketResourceHandler.initialize();
        AttachmentReport.install();
        HighwayResourceReload.install(tags);
        HighwayResourceReload.installGame(tags.resources());
        StatSerialization.initialize();
        RegistryLayout.initialize();
        net.neoforged.neoforge.capabilities.CapabilityHooks.init();
        net.neoforged.neoforge.network.registration.NetworkRegistry.init(
                loader.getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT);
        org.moddedmite.fishloader.builtin.highway.game.network.PayloadReport.install();
        report.publish(tags);
        DataFiles.REPORT.finish(null, new com.google.gson.Gson()::toJson);
        net.neoforged.fml.config.ModConfig.loadLocal(loader.getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT);
        ModEvents.broadcast(FMLCommonSetupEvent::new);
        net.neoforged.neoforge.fluids.FluidInteractionRegistry.freeze();
        if (loader.getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT) {
            net.minecraft.client.core.registries.BuiltInClientRegistries.declarations();
            ModEvents.broadcast(FMLClientSetupEvent::new);
        } else ModEvents.broadcast(FMLDedicatedServerSetupEvent::new);
        ModEvents.broadcast(FMLLoadCompleteEvent::new);
    }
}
