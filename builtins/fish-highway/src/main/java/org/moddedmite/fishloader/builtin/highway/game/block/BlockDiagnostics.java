package org.moddedmite.fishloader.builtin.highway.game.block;

import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.block.state.RuntimeStates;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState;

import net.minecraft.ExtendedBlockStorage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockStateAccess;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.List;
import java.util.Optional;

/** Read-only descriptions. No chunk lookup or implicit terrain generation. */
public record BlockDiagnostics(Identifier key, Optional<Identifier> item, int stateCount,
                               BlockState defaultState, List<Attribute> attributes, boolean movementRestricted) {
    public record Attribute(String name, int choices, String defaultValue, boolean metadata, boolean keptOnItem) {}
    public record Section(String blocks, String extensions, int extraPayloadBytes) {}

    public static BlockDiagnostics describe(Identifier key) {
        var block = BuiltInRegistries.BLOCK.getValueOrThrow(key);
        var def = StateDefinition.forBlock(block);
        boolean raw = def == null || def.getProperties().isEmpty();
        var state = raw ? BlockState.of(block, 0) : ((BlockStateAccess) block).defaultBlockState();
        var kept = BlockItemState.properties(block);
        var fields = raw ? List.<Attribute>of() : def.getProperties().stream().map(p ->
                new Attribute(p.getName(), p.getPossibleValues().size(), value(state, p),
                        def.getProperties().indexOf(p) < def.getLegacyPropertyCount(), kept.contains(p))).toList();
        return new BlockDiagnostics(key, Highway.getBlockItem(block).map(BuiltInRegistries.ITEM::getKey),
                raw ? 16 : def.getStateCount(), state, fields, RuntimeStates.extended(block));
    }

    private static <T extends Comparable<T>> String value(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    public static Section section(ExtendedBlockStorage section) {
        return section == null ? new Section("absent", "none", 0) : ((WideSection) (Object) section).highway$layout();
    }
}
