package net.minecraft.world.entity.ai.village.poi;

import java.util.*;
import net.minecraft.Block;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.state.BlockState;
import static net.minecraft.core.registries.BuiltInRegistries.POINT_OF_INTEREST_TYPE;

public final class PoiTypes {
    public static final ResourceKey<PoiType> ARMORER = createKey("armorer");
    public static final ResourceKey<PoiType> BUTCHER = createKey("butcher");
    public static final ResourceKey<PoiType> CARTOGRAPHER = createKey("cartographer");
    public static final ResourceKey<PoiType> CLERIC = createKey("cleric");
    public static final ResourceKey<PoiType> FARMER = createKey("farmer");
    public static final ResourceKey<PoiType> FISHERMAN = createKey("fisherman");
    public static final ResourceKey<PoiType> FLETCHER = createKey("fletcher");
    public static final ResourceKey<PoiType> LEATHERWORKER = createKey("leatherworker");
    public static final ResourceKey<PoiType> LIBRARIAN = createKey("librarian");
    public static final ResourceKey<PoiType> MASON = createKey("mason");
    public static final ResourceKey<PoiType> SHEPHERD = createKey("shepherd");
    public static final ResourceKey<PoiType> TOOLSMITH = createKey("toolsmith");
    public static final ResourceKey<PoiType> WEAPONSMITH = createKey("weaponsmith");
    public static final ResourceKey<PoiType> HOME = createKey("home");
    public static final ResourceKey<PoiType> MEETING = createKey("meeting");
    public static final ResourceKey<PoiType> BEEHIVE = createKey("beehive");
    public static final ResourceKey<PoiType> BEE_NEST = createKey("bee_nest");
    public static final ResourceKey<PoiType> NETHER_PORTAL = createKey("nether_portal");
    public static final ResourceKey<PoiType> LODESTONE = createKey("lodestone");
    public static final ResourceKey<PoiType> LIGHTNING_ROD = createKey("lightning_rod");
    public static final ResourceKey<PoiType> TEST_INSTANCE = createKey("test_instance");

    private static Map<BlockState, Holder<PoiType>> index = Map.of();

    private PoiTypes() {}

    private static ResourceKey<PoiType> createKey(String name) {
        return ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, Identifier.withDefaultNamespace(name));
    }

    public static void registerBuiltins() {
        if (!POINT_OF_INTEREST_TYPE.containsKey(HOME)) {
            var bedHeads = new HashSet<BlockState>();
            for (int meta = 8; meta <= 15; meta++) {
                bedHeads.add(BlockState.of(Block.bed, meta));
            }
            Registry.register(POINT_OF_INTEREST_TYPE, HOME, new PoiType(bedHeads, 1, 1));
        }
        if (!POINT_OF_INTEREST_TYPE.containsKey(NETHER_PORTAL)) {
            var portals = new HashSet<BlockState>();
            for (int meta = 0; meta <= 15; meta++) {
                portals.add(BlockState.of(Block.portal, meta));
            }
            Registry.register(POINT_OF_INTEREST_TYPE, NETHER_PORTAL, new PoiType(portals, 0, 1));
        }
    }

    public static void bootstrap() {
        var next = new HashMap<BlockState, Holder<PoiType>>();
        for (var key : POINT_OF_INTEREST_TYPE.keySet()) {
            var holder = POINT_OF_INTEREST_TYPE.get(key).orElseThrow();
            for (var state : holder.value().matchingStates()) {
                var previous = next.putIfAbsent(state, holder);
                if (previous != null) throw new IllegalStateException("POI state " + state + " used by "
                        + previous.unwrapKey().orElseThrow() + " and " + key);
            }
        }
        index = Map.copyOf(next);
    }

    public static boolean isEmpty() { return index.isEmpty(); }
    public static boolean hasPoi(BlockState state) { return index.containsKey(state); }
    public static Optional<Holder<PoiType>> forState(BlockState state) { return Optional.ofNullable(index.get(state)); }
}
