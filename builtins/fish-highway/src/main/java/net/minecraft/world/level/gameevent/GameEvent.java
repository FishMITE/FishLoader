package net.minecraft.world.level.gameevent;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.VanillaGameEvent;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

public record GameEvent(Identifier id, int radius) {
    private record Listener(BlockPos pos, Consumer<VanillaGameEvent> action) {}
    private static final Map<World,List<Listener>> listeners = new WeakHashMap<>();
    public static final GameEvent BLOCK_PLACE = key("block_place"), BLOCK_DESTROY = key("block_destroy"),
            CONTAINER_OPEN = key("container_open"), CONTAINER_CLOSE = key("container_close"),
            DRINK = key("drink"), CAST = key("projectile_shoot"), REEL = key("fishing_rod_reel_in");

    public static final GameEvent EAT = key("eat"), PROJECTILE_SHOOT = CAST,
            ENTITY_DAMAGE = key("entity_damage"), ENTITY_DIE = key("entity_die");
    public static void unload(World world) { listeners.remove(world); }

    public GameEvent(Identifier id) { this(id,16); }
    public GameEvent {
        Objects.requireNonNull(id);
        if (radius < 0) throw new IllegalArgumentException("Negative event radius");
    }
    private static GameEvent key(String path) { return new GameEvent(Identifier.parse("minecraft:" + path)); }

    /** Register and close on the server thread. Unloading the listener chunk also detaches it. */
    public static AutoCloseable listen(World level, BlockPos pos, Consumer<VanillaGameEvent> action) {
        if (level.isRemote || !level.blockExists(pos.getX(),pos.getY(),pos.getZ())) throw new IllegalArgumentException();
        var list = listeners.computeIfAbsent(level, w -> new ArrayList<>());
        var entry = new Listener(pos, action);
        list.add(entry);
        return () -> list.remove(entry);
    }
    public static void unload(Chunk chunk) {
        var list = listeners.get(chunk.worldObj);
        if (list != null) list.removeIf(l -> l.pos.getX() >> 4 == chunk.xPosition && l.pos.getZ() >> 4 == chunk.zPosition);
    }
    public void emit(Entity source) {
        emit(source.worldObj, new BlockPos((int)Math.floor(source.posX), (int)Math.floor(source.posY),
                (int)Math.floor(source.posZ)),source,null);
    }
    public void emit(World world, BlockPos pos, Entity source, BlockState state) {
        if (world.isRemote) return;
        var event = EVENT_BUS.post(new VanillaGameEvent(world,this,pos,source,state,radius));
        if (event.isCanceled() || !listeners.containsKey(world)) return;
        double radius = Math.max(0,event.getRadius());
        for (var listener : List.copyOf(listeners.get(world))) {
            var p = listener.pos;
            double x = p.getX()-pos.getX(), y = p.getY()-pos.getY(), z = p.getZ()-pos.getZ();
            if (x*x+y*y+z*z <= radius*radius && world.blockExists(p.getX(),p.getY(),p.getZ()))
                listener.action.accept(event);
        }
    }
}
