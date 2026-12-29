package net.minecraft.world.level.levelgen.structure.templatesystem;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.InlineTypes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.resources.Identifier;

/** Per-loader structure processor definitions. Resolve state IDs during reload, before publishing the snapshot. */
public final class StructureProcessorTypes<S> {
    public interface Definition<S> {
        MapCodec<? extends Definition<S>> codec();
        StructureTemplate.Processor<S> compile(Function<Identifier,S> states);
    }

    private final InlineTypes<Definition<S>> types = new InlineTypes<>("structure processor",
            Set.of("minecraft:block_ignore", "minecraft:nop", "minecraft:block_rot",
                    "minecraft:protected_blocks", "minecraft:gravity", "minecraft:rule"),
            Definition::codec,"processor_type");

    public StructureProcessorTypes<S> register(Identifier id, MapCodec<? extends Definition<S>> codec) {
        types.register(id,codec);
        return this;
    }

    public boolean supports(Identifier id) { return types.supports(id); }

    public Codec<Definition<S>> freeze() { return types.freeze(); }
}
