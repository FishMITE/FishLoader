package example;

import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Shared with the Loom main source set. Loading names never constructs game objects. */
public final class ExampleContent {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("example");
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("example");
    public static final Identifier ORE = BLOCKS.registerSimpleBlock("copper_ore").getId();
    public static final Identifier INGOT = ITEMS.registerSimpleItem("copper_ingot").key().identifier();
    public static final Identifier COPPER = ITEMS.createTagKey("copper").identifier();

    private ExampleContent() {}
}
