package smoke;

import net.fabricmc.api.ModInitializer;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.properties.*;
import org.moddedmite.fishloader.builtin.highway.game.BlockInitialization;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

import java.nio.file.Path;

/** Disposable loopback world only. The two processes deliberately allocate different lamp slots. */
public final class HighwayLive implements ModInitializer {
    public static final Path DIR = Path.of(System.getProperty("probe.liveDir"));
    public static final IntegerProperty COLOR = IntegerProperty.create("color", 0, 31);
    public static final net.minecraft.tags.TagKey<Block> LAMPS = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.BLOCK, Identifier.parse("live:lamps"));
    public static Block lamp;
    public static volatile int renderedColor = -1;

    private static final class Lamp extends Block {
        @Override public Icon getBlockTexture(IBlockAccess view, int x, int y, int z, int side) {
            if (this == lamp) {
                var state = Highway.getBlockState(view, x, y, z);
                if (state.getBlock() == this) {
                    int color = state.getValue(COLOR);
                    renderedColor = color;
                    return (color == 23 ? Block.cloth : Block.stone).getIcon(side, color & 15);
                }
            }
            return super.getBlockTexture(view, x, y, z, side);
        }

        Lamp() {
            super(Material.stone, new BlockConstants());
            setTextureName("stone");
            setUnlocalizedName("probe_lamp");
            setCreativeTab(CreativeTabs.tabBlock);
            setHardness(1);
        }
    }

    @Override public void onInitialize() {
        boolean reverse = Boolean.getBoolean("probe.reverse");
        var slots = org.moddedmite.fishloader.builtin.highway.api.LegacyBindings.of(Block.class);
        for (int i = 256; i < 4096; i++) slots.reserveSlot(i);
        var other = Identifier.parse("live:other");
        if (reverse) Highway.registerBlock(other, Lamp::new);
        lamp = Highway.registerBlock(Identifier.parse("live:lamp"), Lamp::new);
        if (!reverse) Highway.registerBlock(other, Lamp::new);
        var init = (BlockInitialization) lamp;
        init.highway$stateDefinition(new Property<?>[]{IntegerProperty.create("facing", 0, 7)}, new Property<?>[]{COLOR});
        init.registerDefaultState(init.defaultBlockState().setValue(COLOR, 7));
        Highway.preserveOnItem(lamp, COLOR);
        if (!lamp.isValidMetadata(6) || lamp.isValidMetadata(8) || lamp.isValidMetadata(-1))
            throw new AssertionError("Invalid metadata range");
        System.out.println("Live lamp slot=" + lamp.blockID);
    }
}
