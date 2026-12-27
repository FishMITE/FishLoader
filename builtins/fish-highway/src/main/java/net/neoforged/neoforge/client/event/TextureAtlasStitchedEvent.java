package net.neoforged.neoforge.client.event;

import net.minecraft.*;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import java.util.*;
import java.util.function.*;

public final class TextureAtlasStitchedEvent extends Event implements IModBusEvent {

    private final boolean block;
    private final Function<String,Icon> lookup;
    public TextureAtlasStitchedEvent(boolean block, Function<String,Icon> lookup) {
        this.block = block;
        this.lookup = lookup;
    }
    public boolean isBlockAtlas() { return block; }
    public Icon getSprite(String name) { return lookup.apply(name); }
}
