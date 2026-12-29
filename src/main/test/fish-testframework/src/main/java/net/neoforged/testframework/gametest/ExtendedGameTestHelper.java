package net.neoforged.testframework.gametest;

import java.util.Objects;
import java.util.function.*;
import java.util.stream.*;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.minecraft.gametest.framework.GameTestHelper;

public record ExtendedGameTestHelper(GameTestHelper helper) {
    public void assertContainerContains(int x,int y,int z,Item item) {
        if(helper.getBlockEntity(x,y,z) instanceof IInventory inv)
            for(int i=0;i<inv.getSizeInventory();i++) {
                var stack=inv.getStackInSlot(i);
                if(stack!=null && stack.getItem()==item) return;
            }
        helper.fail("Missing "+item+" at "+x+","+y+","+z);
    }
    public void assertDropped(Item item,int count) {
        int found=helper.entities(EntityItem.class).stream().map(EntityItem::getEntityItem)
                .filter(s->s.getItem()==item).mapToInt(s->s.stackSize).sum();
        helper.assertTrue(found>=count,"Expected "+count+" drops of "+item+", got "+found);
    }

    public WorldServer getLevel() { return helper.getLevel(); }
    public long getTick() { return helper.getTick(); }
    public void succeed() { helper.succeed(); }
    public void fail(String message) { helper.fail(message); }
    public void assertTrue(boolean value, String message) { helper.assertTrue(value, message); }
    public void assertFalse(boolean value, String message) { assertTrue(!value, message); }
    public void assertNotNull(Object value, String message) { assertTrue(value != null, message); }
    public <T> void assertValueEqual(T actual, T expected, String message) {
        assertTrue(Objects.equals(actual, expected), message + " expected " + expected + ", got " + actual);
    }
    public void addEndListener(Consumer<Boolean> listener) { helper.onEnd(() -> listener.accept(helper.failure() == null)); }
    public ExtendedSequence startSequence() { return new ExtendedSequence(helper); }
    public <T> ParametrizedGameTestSequence<T> startSequence(Supplier<T> initial) { return startSequence().thenMap(initial); }

    public FakePlayer makeMockPlayer() { return helper.makeMockPlayer(); }
    public GameTestPlayer makeTickingMockServerPlayerInLevel(EnumGameType mode) {
        return new GameTestPlayer(helper, mode).moveToCentre();
    }
    public GameTestPlayer makeTickingMockServerPlayerInCorner(EnumGameType mode) {
        return new GameTestPlayer(helper, mode);
    }

    private BlockPos checked(BlockPos p) { return helper.checked(p.getX(), p.getY(), p.getZ()); }
    private RightClickFilter interact(BlockPos pos, EntityPlayer player, ItemStack stack, Direction direction, int actions) {
        var p = checked(pos);
        if (player.worldObj != getLevel()) throw new IllegalArgumentException("Foreign player");
        var neighbor = helper.absolutePos(pos.relative(direction));
        int x = p.getX(), y = p.getY(), z = p.getZ();
        int dx = neighbor.getX() - x, dy = neighbor.getY() - y, dz = neighbor.getZ() - z;
        var face = EnumFace.get(java.util.Arrays.stream(Direction.values())
                .filter(d -> d.getStepX() == dx && d.getStepY() == dy && d.getStepZ() == dz)
                .findFirst().orElseThrow().get3DDataValue());
        var hit = new RaycastCollision(new Raycast(getLevel()), x, y, z, face,
                Vec3.createVectorHelper(x + .5 + dx * .5, y + .5 + dy * .5, z + .5 + dz * .5));
        player.setHeldItemStack(stack);
        var filter = new RightClickFilter(actions);
        return player instanceof FakePlayer fake ? fake.use(hit, filter)
                : player.onPlayerRightClickChecked(hit, filter, 1, false);
    }
    public RightClickFilter useOn(BlockPos pos, ItemStack item, EntityPlayer player, Direction direction) {
        return interact(pos, player, item, direction, RightClickFilter.ON_ITEM_RIGHT_CLICK);
    }
    public RightClickFilter useBlock(BlockPos pos, EntityPlayer player, ItemStack item) {
        return useBlock(pos, player, item, Direction.UP);
    }
    public RightClickFilter useBlock(BlockPos pos, EntityPlayer player, ItemStack item, Direction direction) {
        return interact(pos, player, item, direction, RightClickFilter.BLOCK_ACTIVATION | RightClickFilter.ON_ITEM_RIGHT_CLICK);
    }
    public boolean breakBlock(BlockPos pos, ItemStack tool, ServerPlayer player) {
        var p = checked(pos);
        if (player == null) player = makeMockPlayer();
        if (player.worldObj != getLevel()) throw new IllegalArgumentException("Foreign player");
        player.setHeldItemStack(tool);
        return player instanceof FakePlayer fake ? fake.harvest(p)
                : player.theItemInWorldManager.tryHarvestBlock(p.getX(), p.getY(), p.getZ());
    }
    public void pulseRedstone(int x, int y, int z, long delay) {
        if (delay < 0) throw new IllegalArgumentException("Negative pulse");
        var p = helper.checked(x, y, z);
        assertTrue(getLevel().isAirBlock(p.getX(), p.getY(), p.getZ()), "Pulse requires air");
        helper.setBlock(x, y, z, Block.blockRedstone);
        Runnable remove = () -> {
            if (getLevel().getBlock(p.getX(), p.getY(), p.getZ()) == Block.blockRedstone)
                getLevel().setBlockToAir(p.getX(), p.getY(), p.getZ());
        };
        var active = new boolean[]{true};
        helper.runAfterDelay(delay, () -> {
            active[0] = false;
            remove.run();
        });
        helper.onEnd(() -> { if (active[0]) remove.run(); });
    }
    public Stream<BlockPos> blocksBetween(int x, int y, int z, int length, int height, int width) {
        return IntStream.range(0, length).boxed().flatMap(i -> IntStream.range(0, height).boxed()
                .flatMap(j -> IntStream.range(0, width).mapToObj(k -> new BlockPos(x+i, y+j, z+k))));
    }
    public void assertBlock(BlockPos pos, Predicate<Block> test, String message) {
        var p = checked(pos);
        assertTrue(test.test(getLevel().getBlock(p.getX(), p.getY(), p.getZ())), message + " at " + pos);
    }
    public <T extends TileEntity> T getBlockEntity(int x, int y, int z, Class<T> type) {
        var tile = helper.getBlockEntity(x, y, z);
        assertTrue(type.isInstance(tile), "Expected " + type.getName() + " at " + x + "," + y + "," + z);
        return type.cast(tile);
    }
    public void assertContainerEmpty(int x, int y, int z) {
        var tile = helper.getBlockEntity(x, y, z);
        if (!(tile instanceof IInventory inv)) { fail("Missing container"); return; }
        for (int i = 0; i < inv.getSizeInventory(); i++)
            assertTrue(inv.getStackInSlot(i) == null, "Occupied slot " + i);
    }
    public void assertPlayerHasItem(EntityPlayer player, Item item) {
        var inv = player.inventory;
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            var stack = inv.getStackInSlot(i);
            if (stack != null && stack.stackSize > 0 && stack.getItem() == item) return;
        }
        fail("Player lacks " + item);
    }
    public <E extends Entity> E requireEntityAt(Class<E> type, BlockPos pos) {
        var p = checked(pos);
        var found = helper.entities(type).stream().filter(e -> Math.floor(e.posX) == p.getX()
                && Math.floor(e.posY) == p.getY() && Math.floor(e.posZ) == p.getZ()).toList();
        assertValueEqual(found.size(), 1, "Entity count at " + pos);
        return found.getFirst();
    }
    public <E extends Entity> void assertEntityProperty(E entity, Predicate<E> test, String message) {
        assertTrue(test.test(entity), message);
    }
    public <T,E extends Entity> void assertEntityProperty(E entity, Function<E,T> property, String name, T expected) {
        assertValueEqual(property.apply(entity), expected, name);
    }
    public <T,E extends Entity> void assertEntityProperty(E entity, Function<E,T> property, String name, T expected, BiPredicate<T,T> test) {
        var actual = property.apply(entity);
        assertTrue(test.test(actual, expected), name + " expected " + expected + ", got " + actual);
    }

    public void assertItemEntityCountIsAtLeast(Item item, BlockPos pos, double range, int lowerLimit) {
        var p = checked(pos);
        int count = helper.entities(EntityItem.class).stream()
                .filter(e -> e.getDistanceSq(p.getX()+.5, p.getY()+.5, p.getZ()+.5) <= range * range)
                .map(EntityItem::getEntityItem).filter(s -> s.getItem() == item).mapToInt(s -> s.stackSize).sum();
        assertTrue(count >= lowerLimit, "Expected at least " + lowerLimit + " of " + item + ", got " + count);
    }
    public <E extends Entity> E requireEntityAt(Class<E> type, int x, int y, int z) {
        return requireEntityAt(type, new BlockPos(x, y, z));
    }
    public <T extends net.neoforged.bus.api.Event> void addTemporaryListener(Class<T> type, Consumer<T> listener) {
        helper.addTemporaryListener(type, listener);
    }
    public void assertMobEffectPresent(EntityLivingBase target, Potion effect, String message) {
        assertTrue(target.isPotionActive(effect), message);
    }
    public void assertMobEffectAbsent(EntityLivingBase target, Potion effect, String message) {
        assertFalse(target.isPotionActive(effect), message);
    }
}
