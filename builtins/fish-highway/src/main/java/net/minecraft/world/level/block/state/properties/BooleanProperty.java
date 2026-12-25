package net.minecraft.world.level.block.state.properties;

import java.util.List;

public final class BooleanProperty extends Property<Boolean> {
    private static final List<Boolean> VALUES = List.of(false, true);
    private BooleanProperty(String name) { super(name, Boolean.class); }
    public static BooleanProperty create(String name) { return new BooleanProperty(name); }
    @Override public List<Boolean> getPossibleValues() { return VALUES; }
    @Override public String getName(Boolean value) { if (value == null) throw new IllegalArgumentException("null boolean"); return value.toString(); }
}
