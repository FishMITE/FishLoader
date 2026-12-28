package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.Chunk;
import net.minecraft.Packet53BlockChange;
import net.minecraft.ServerPlayer;
import net.minecraft.World;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.block.state.RuntimeStates;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;

import java.nio.ByteBuffer;

/** Protocol 8 uses the same packed local position and state for packets 52 and 97. */
public final class StateChanges {
    private StateChanges() {}
    public static final int SIZE = 6;

    public static void correct(ServerPlayer player,World world,int x,int y,int z) {
        if (player.playerNetServerHandler==null || player.worldObj!=world) return;
        var layout = ExtendedChunk.layout(world);
        if (layout==null) {
            if (y>=0 && y<256) player.sendPacket(new Packet53BlockChange(x,y,z,world));
        } else if (layout.physical().contains(y) && player.playerNetServerHandler.netManager instanceof PayloadSession.Access link) {
            link.highway$payloads().changedBlock(world.getDimensionId(),x,y,z);
        }
    }

    public interface Single {
        BlockState highway$state();
        void highway$state(BlockState state);
    }

    public interface Update {
        void apply(int x, int y, int z, BlockState state);
    }

    public static byte[] encode(Chunk chunk, short[] positions, int count) {
        if (count < 0 || count > 65535 || count > positions.length)
            throw new IllegalArgumentException("Invalid block change count");
        var out = ByteBuffer.allocate(count * SIZE);
        for (int i = 0; i < count; i++) {
            int pos = positions[i] & 65535;
            var section = chunk.getBlockStorageArray()[(pos >> 4) & 15];
            var state = section == null ? BlockState.AIR : ((WideSection) (Object) section)
                    .highway$state(pos >> 12, pos & 15, (pos >> 8) & 15);
            out.putShort(positions[i]).putInt(RuntimeStates.get().encode(state));
        }
        return out.array();
    }

    public static void decode(byte[] data, int count, int chunkX, int chunkZ, Update update) {
        if (count < 0 || count > 65535 || data == null || data.length != count * SIZE)
            throw new IllegalArgumentException("Invalid block change length");
        var input = ByteBuffer.wrap(data);
        var states = new BlockState[count];
        for (int i = 0; i < count; i++) states[i] = RuntimeStates.get().decode(input.getInt(i * SIZE + 2));
        for (int i = 0; i < count; i++) {
            int pos = input.getShort(i * SIZE) & 65535;
            update.apply(chunkX * 16 + (pos >> 12), pos & 255, chunkZ * 16 + ((pos >> 8) & 15), states[i]);
        }
    }
}
