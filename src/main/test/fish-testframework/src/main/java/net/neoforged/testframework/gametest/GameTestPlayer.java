package net.neoforged.testframework.gametest;

import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.util.FakePlayer;

/** A test-scoped player. No login, persistent player data or remote connection. */
public final class GameTestPlayer extends FakePlayer {
    private final GameTestHelper helper;
    private final List<Packet> packets = new ArrayList<>();
    private boolean disconnected;

    GameTestPlayer(GameTestHelper helper, EnumGameType mode) {
        super(helper.getLevel(), new GameProfile(UUID.randomUUID(), "[GameTest]"));
        this.helper = helper;
        theItemInWorldManager.setGameType(mode);
        moveToCorner();
        helper.onEachTick(this::tick);
        helper.onEnd(this::disconnectGameTest);
    }

    public GameTestPlayer moveToCorner() { return moveTo(0, 0); }
    public GameTestPlayer moveToCentre() {
        var t = helper.template();
        return moveTo(t.width() / 2, t.depth() / 2);
    }
    private GameTestPlayer moveTo(int x, int z) {
        BlockPos p = helper.checked(x, 0, z);
        setPosition(p.getX() + .5, p.getY(), p.getZ() + .5);
        return this;
    }
    @Override public void sendPacket(Packet packet) {
        if (!disconnected && packets != null) packets.add(packet);
    }
    public <T extends Packet> Stream<T> getOutboundPackets(Class<T> type) {
        return packets.stream().filter(type::isInstance).map(type::cast);
    }
    public void clearOutboundPackets() { packets.clear(); }
    public void disconnectGameTest() {
        if (disconnected) return;
        disconnected = true;
        clearItemInUse();
        closeContainer();
        setDead();
    }
}
