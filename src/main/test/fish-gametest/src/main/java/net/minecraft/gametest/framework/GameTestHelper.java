package net.minecraft.gametest.framework;

import java.util.*;
import java.util.function.*;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.util.FakePlayer;

public class GameTestHelper implements AutoCloseable {
    private final WorldServer level;
    private final BlockPos origin;
    private final TestData data;
    private final TreeMap<Long,List<Runnable>> tasks = new TreeMap<>();
    private final Deque<Runnable> cleanup = new ArrayDeque<>();
    private final List<Runnable> perTick = new ArrayList<>();
    public void onEachTick(Runnable action) { perTick.add(Objects.requireNonNull(action)); }
    public GameTestTemplate template() { return Objects.requireNonNull(data.template(), "No template"); }
    private long tick;
    private boolean done, closed;
    private Throwable failure;
    private Supplier<String> check=()->null;
    public void onFailureCheck(Supplier<String> check) { this.check=check; }
    private GameTestAssertException last;

    public GameTestHelper(WorldServer level, BlockPos origin, TestData data) {
        this.level=level;
        this.origin=origin;
        this.data=data;
    }
    public WorldServer getLevel() { return level; }
    public long getTick() { return tick; }
    public BlockPos absolutePos(BlockPos p) {
        int x=p.getX(), z=p.getZ();
        for(int i=0;i<data.rotationSteps();i++) { int t=x; x=-z; z=t; }
        return origin.offset(x,p.getY(),z);
    }
    public BlockPos relativePos(BlockPos p) {
        int x=p.getX()-origin.getX(), z=p.getZ()-origin.getZ();
        for(int i=0;i<data.rotationSteps();i++) { int t=x; x=z; z=-t; }
        return new BlockPos(x,p.getY()-origin.getY(),z);
    }
    void retry(GameTestAssertException assertion) { last = assertion; }

    public BlockPos checked(int x,int y,int z) {
        var t=data.template();
        if(closed || t==null || x<0 || x>=t.width() || y<0 || y>=t.height() || z<0 || z>=t.depth())
            throw new IllegalArgumentException("Outside active template "+x+","+y+","+z);
        return absolutePos(new BlockPos(x,y,z));
    }
    public void setBlock(int x,int y,int z,Block block) { setBlock(x,y,z,block,0); }
    public void setBlock(int x,int y,int z,Block block,int metadata) {
        var p=checked(x,y,z);
        level.setBlock(p.getX(),p.getY(),p.getZ(),block.blockID,metadata,3);
    }
    public void assertBlockPresent(Block block,int x,int y,int z) {
        var p=checked(x,y,z);
        assertTrue(level.getBlock(p.getX(),p.getY(),p.getZ())==block,"Expected "+block+" at "+new BlockPos(x,y,z)+" absolute "+p);
    }
    public TileEntity getBlockEntity(int x,int y,int z) {
        var p=checked(x,y,z);
        return level.getBlockTileEntity(p.getX(),p.getY(),p.getZ());
    }
    public <T extends Entity> T spawn(T entity,int x,int y,int z) {
        var p=checked(x,y,z);
        entity.setPosition(p.getX()+0.5,p.getY(),p.getZ()+0.5);
        assertTrue(level.spawnEntityInWorld(entity),"Cannot spawn at "+p);
        onEnd(entity::setDead);
        return entity;
    }
    public <T extends Entity> List<T> entities(Class<T> type) {
        List<T> result=new ArrayList<>();
        for(Object o:level.loadedEntityList) if(type.isInstance(o)) {
            T e=type.cast(o);
            if(!e.isDead && Math.abs(e.posX-origin.getX())<34 && Math.abs(e.posZ-origin.getZ())<34
                    && e.posY>=origin.getY()-2 && e.posY<origin.getY()+50) result.add(e);
        }
        return result;
    }
    public FakePlayer makeMockPlayer() {
        var player=new FakePlayer(level,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"[GameTest]"));
        player.setPosition(origin.getX(),origin.getY()+1,origin.getZ());
        return player;
    }
    public void assertTrue(boolean value,String message) { if(!value) fail(message); }
    public void fail(String message) { throw new GameTestAssertException(message); }
    public void succeed() { done=true; }
    public void onEnd(Runnable action) { cleanup.push(action); }
    public <T extends Event> void addTemporaryListener(Class<T> type,Consumer<T> listener) {
        NeoForge.EVENT_BUS.addListener(type,listener);
        onEnd(()->NeoForge.EVENT_BUS.unregister(listener));
    }
    public void runAtTickTime(long at,Runnable task) {
        if(at<tick || closed) throw new IllegalArgumentException("Invalid tick "+at);
        tasks.computeIfAbsent(at,k->new ArrayList<>()).add(task);
    }
    public void runAfterDelay(long delay,Runnable task) { runAtTickTime(tick+delay,task); }
    public void succeedWhen(Runnable assertion) {
        runAfterDelay(0,()->{
            try { assertion.run(); succeed(); }
            catch(GameTestAssertException e) { last=e; runAfterDelay(1,()->succeedWhen(assertion)); }
        });
    }
    public GameTestSequence startSequence() { return new GameTestSequence(this); }
    public Throwable failure() { return failure; }
    public boolean advance(Consumer<GameTestHelper> body) {
        try {
            if(tick==0) body.accept(this);
            else for (var task : List.copyOf(perTick)) {
                if (done) break;
                task.run();
            }
            while(!done && !tasks.isEmpty() && tasks.firstKey()<=tick)
                for(var action:tasks.pollFirstEntry().getValue()) { if(done) break; action.run(); }
            String message=check.get();
            if(message!=null) fail(message);
            if(!done && ++tick>=data.timeoutTicks())
                throw new GameTestAssertException("Timeout at tick "+tick+(last==null?"":": "+last.getMessage()));
        } catch(Throwable e) { failure=e; done=true; }
        return done;
    }
    public void close() {
        closed=true;
        tasks.clear();
        perTick.clear();
        RuntimeException error=null;
        while(!cleanup.isEmpty()) try { cleanup.pop().run(); }
        catch(Throwable t) { if(error==null) error=new IllegalStateException("Cleanup failed"); error.addSuppressed(t); }
        if(data.template()!=null) entities(EntityItem.class).forEach(Entity::setDead);
        if(error!=null) throw error;
    }
}
