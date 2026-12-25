package example;

import net.fabricmc.api.ModInitializer;
import net.minecraft.Block;
import net.minecraft.BlockConstants;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.ItemStack;
import net.minecraft.Material;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** Compiled only against the packaged loader and the local enhanced game jar. */
public final class HighwayMod implements ModInitializer {
    private static final Identifier ORE = Identifier.parse("example:copper_ore");
    private static final CopperOre COPPER_ORE = Highway.registerBlock(ORE, CopperOre::new);
    private static final Identifier INGOT = Identifier.parse("example:copper_ingot");
    private static final Ingot COPPER_INGOT = Highway.registerItem(INGOT, Ingot::new);

    @Override
    public void onInitialize() {
        if (BLOCK.getValue(ORE) != COPPER_ORE || !COPPER_ORE.initialized
                || !(ITEM.getValue(ORE) instanceof ItemBlock form) || form.getBlock() != COPPER_ORE
                || ITEM.getValue(INGOT) != COPPER_INGOT || new ItemStack(COPPER_ORE).getItem() != form
                || new ItemStack(COPPER_INGOT).getItem() != COPPER_INGOT) {
            throw new AssertionError("Wrong immediate bindings");
        }
        var batch = Highway.batch();
        var zinc = batch.item(Identifier.parse("example:zinc"), Zinc::new);
        var tin = batch.item(Identifier.parse("example:tin"), Tin::new);
        var coal = batch.item(Identifier.parse("example:coal"), Coal::new);
        var salt = batch.block(Identifier.parse("example:salt"), CopperOre::new, SaltItem::new);
        batch.register();
        if (!(ITEM.getValue(BLOCK.getKey(salt.get())) instanceof SaltItem)
                || ITEM.getValue(Identifier.parse("example:coal")) != coal.get()
                || ITEM.getValue(Identifier.parse("example:tin")) != tin.get()
                || ITEM.getValue(Identifier.parse("example:zinc")) != zinc.get()) {
            throw new AssertionError("Wrong batch or paired item");
        }
        System.out.println("Highway external mod verified");
    }

    private static final class CopperOre extends Block {
        boolean initialized;

        CopperOre() {
            super(Material.stone, new BlockConstants());
        }

        @Override
        protected void initializeBlock() {
            if (initialized) throw new AssertionError("Repeated block initialization");
            initialized = true;
        }
    }

    private static final class SaltItem extends ItemBlock {
        SaltItem(CopperOre block) {
            super(block);
        }
    }

    private static final class Ingot extends Item {
        Ingot() { super("copper_ingot", 1); }
    }

    private static final class Coal extends Item {
        Coal() { super("coal"); }
    }

    private static final class Tin extends Item {
        Tin() { super(Material.stone, "tin"); }
    }

    private static final class Zinc extends Item {
        Zinc() { super(new Material[]{Material.stone}, "zinc"); }
    }
}
