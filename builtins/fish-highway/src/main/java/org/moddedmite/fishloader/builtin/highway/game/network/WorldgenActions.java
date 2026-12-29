package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.*;
import java.util.function.Consumer;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.events.DigEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.reload.ReloadSync;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** Main-hand block actions. The client supplies intent, never a player pose or inventory stack. */
final class WorldgenActions {
    enum Intent { START, CANCEL, FINISH, USE }
    record Action(long session,long epoch,int dimension,long watch,long sequence,Intent intent,
                  BlockPos pos,int face,int slot,String item,boolean ctrl) implements WorldgenSync.Serverbound {
        Action {
            if (session<=0 || epoch<=0 || watch<=0 || sequence<=0 || slot<0 || slot>8
                    || (intent==WorldgenActions.Intent.START || intent==WorldgenActions.Intent.USE ? face<0 || face>5 : face!=-1)
                    || (ctrl && intent!=WorldgenActions.Intent.USE))
                throw new IllegalArgumentException("Invalid worldgen action");
        }
    }
    private static final StreamCodec<StreamCodec.IO,String> NAME = ByteBufCodecs.stringUtf8(512);
    static void write(DataOutput out,Action a) throws IOException {
        out.writeLong(a.session);
        out.writeLong(a.epoch);
        out.writeInt(a.dimension);
        out.writeLong(a.watch);
        out.writeLong(a.sequence);
        out.writeByte(a.intent.ordinal());
        out.writeInt(a.pos.getX());
        out.writeInt(a.pos.getY());
        out.writeInt(a.pos.getZ());
        out.writeByte(a.face);
        out.writeByte(a.slot);
        NAME.encode(StreamCodec.IO.writing(out),a.item);
        out.writeBoolean(a.ctrl);
    }

    static Action read(DataInput in) throws IOException {
        long session=in.readLong(), epoch=in.readLong();
        int dimension=in.readInt();
        long watch=in.readLong(), sequence=in.readLong();
        int intent=in.readUnsignedByte();
        if (intent>=Intent.values().length) throw new IOException("Invalid action type");
        var pos = new BlockPos(in.readInt(),in.readInt(),in.readInt());
        int face=in.readByte(), slot=in.readUnsignedByte();
        String item = NAME.decode(StreamCodec.IO.reading(in));
        int ctrl = in.readUnsignedByte();
        if (ctrl>1) throw new IOException("Invalid action flags");
        return new Action(session,epoch,dimension,watch,sequence,Intent.values()[intent],pos,face,slot,item,ctrl==1);
    }

    private static String held(EntityPlayer player) {
        var stack = player.getHeldItemStack();
        return stack==null ? "" : ITEM.getKey(stack.getItem()).toString();
    }

    private record Dig(Action start,long tick,int id,int meta,float speed) {}
    private long sequence;
    private Dig digging;

    void reset() { sequence=0; digging=null; }
    void cancel() { digging=null; }

    void send(WorldgenSync.Ready scope,long watch,EntityPlayer player,Intent intent,BlockPos pos,EnumFace face,
              boolean ctrl,Consumer<WorldgenSync.Serverbound> send) {
        if (scope==null || watch==0 || player.dimension!=scope.dimension()) return;
        send.accept(new Action(scope.session(),scope.epoch(),scope.dimension(),watch,++sequence,intent,pos,
                face==null ? -1 : face.ordinal(),player.inventory.currentItem,held(player),ctrl));
    }

    private static boolean editable(ServerPlayer player,WorldServer world,int x,int y,int z) {
        return world.isWithinBlockBounds(x,y,z) && world.getPlayerManager().isPlayerWatchingChunk(player,x>>4,z>>4)
                && Dimensions.getChunkNow(world,x>>4,z>>4)!=null && world.canMineBlock(player,x,y,z)
                && player.canPlayerEdit(x,y,z,player.getHeldItemStack());
    }

    void handle(Action a,ServerPlayer player,WorldgenStream stream) {
        if (a.sequence<=sequence) return;
        int x=a.pos.getX(), y=a.pos.getY(), z=a.pos.getZ();
        if (!(player.worldObj instanceof WorldServer world) || player.dimension!=a.dimension
                || world.getDimensionId()!=a.dimension || !stream.watching(x>>4,z>>4,a.watch)) return;
        sequence = a.sequence;
        var previous = digging;
        digging = null;
        // Repair local prediction on success, rejection and event cancellation alike.
        stream.changed(a.dimension,x,y,z);
        if (a.intent==Intent.CANCEL) {
            ((DigEvents)player.theItemInWorldManager).highway$abort(a.pos);
            return;
        }
        if (!player.isEntityAlive() || player.isSleeping()
                || ReloadSync.waiting(player.playerNetServerHandler.netManager)
                || a.slot!=player.inventory.currentItem || !a.item.equals(held(player))) return;
        double dx=player.posX-x-.5, dy=player.posY+1.5-y-.5, dz=player.posZ-z-.5;
        if (!(dx*dx+dy*dy+dz*dz<=256) || !editable(player,world,x,y,z)) return;
        var hit = player.getSelectedObject(1,false,false,null);
        if (hit==null || !hit.isBlock() || hit.block_hit_x!=x || hit.block_hit_y!=y || hit.block_hit_z!=z
                || hit.face_hit==null || (a.face>=0 && hit.face_hit.ordinal()!=a.face)) return;
        int nx=hit.neighbor_block_x, ny=hit.neighbor_block_y, nz=hit.neighbor_block_z;
        var manager = player.theItemInWorldManager;
        if (manager.theWorld!=world) return;
        if (a.intent==Intent.USE) {
            stream.changed(a.dimension,nx,ny,nz);
            if (!editable(player,world,nx,ny,nz) || !stream.watched(nx>>4,nz>>4)) return;
            var filter = new RightClickFilter(RightClickFilter.BLOCK_ACTIVATION | RightClickFilter.ON_ITEM_RIGHT_CLICK);
            player.onPlayerRightClickChecked(hit,filter,1,a.ctrl);
            return;
        }
        if (manager.getGameType().isAdventure() && !player.isCurrentToolAdventureModeExempt(x,y,z)) return;
        int id=world.getBlockId(x,y,z), meta=world.getBlockMetadata(x,y,z);
        if (id==0) return;
        long tick=world.getTotalWorldTime();
        if (a.intent==Intent.START) {
            float speed=player.getDamageVsBlock(x,y,z,true);
            if (!manager.isCreative() && speed>0 && speed<1) digging = new Dig(a,tick,id,meta,speed);
            manager.onBlockClicked(x,y,z,hit.face_hit);
        } else if (previous!=null && previous.start.pos.equals(a.pos) && previous.start.watch==a.watch
                && previous.start.slot==a.slot && previous.start.item.equals(a.item)
                && previous.id==id && previous.meta==meta && tick>=previous.tick) {
            float speed = Math.min(previous.speed,player.getDamageVsBlock(x,y,z,true));
            if ((tick-previous.tick+1)*speed>=1 && ((DigEvents)manager).highway$finish(a.pos)) manager.tryHarvestBlock(x,y,z);
        }
    }
}
