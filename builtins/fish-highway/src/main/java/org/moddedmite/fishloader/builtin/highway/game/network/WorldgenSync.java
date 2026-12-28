package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.*;
import java.security.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ConfigurationTask;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.WorldgenLayout;

/** One stop-and-wait transfer per connection. No global client state, including integrated play. */
final class WorldgenSync {
    static final int PAGE = 24 * 1024;
    private static final ConfigurationTask.Type TASK = new ConfigurationTask.Type("fish:worldgen_layout");

    record Page(long session, int index, int count, int size, byte[] digest, byte[] body) implements CustomPacketPayload {
        static final Type<Page> ID = new Type<>(Identifier.parse("fish:worldgen_layout"));
        public Type<Page> type() { return ID; }
        Page {
            if (session <= 0 || size <= 0 || size > PayloadParts.LIMIT || count != Math.ceilDiv(size,PAGE)
                    || index < 0 || index >= count || digest.length != 32
                    || body.length != Math.min(PAGE,size-index*PAGE))
                throw new IllegalArgumentException("Invalid worldgen page");
        }
    }
    record Ack(long session,int index) implements CustomPacketPayload {
        static final Type<Ack> ID = new Type<>(Identifier.parse("fish:worldgen_ack"));
        public Type<Ack> type() { return ID; }
    }
    sealed interface Clientbound extends CustomPacketPayload permits Switch,WorldgenStream.Column {
        Type<Clientbound> ID = new Type<>(Identifier.parse("fish:worldgen_chunk"));
        default Type<Clientbound> type() { return ID; }
    }
    sealed interface Serverbound extends CustomPacketPayload permits Ready,WorldgenStream.Request,WorldgenActions.Action {
        Type<Serverbound> ID = new Type<>(Identifier.parse("fish:worldgen_request"));
        default Type<Serverbound> type() { return ID; }
    }
    record Switch(long session,long epoch,int dimension) implements Clientbound {}
    record Ready(long session,long epoch,int dimension) implements Serverbound {}

    static final StreamCodec<StreamCodec.IO,Page> CODEC = StreamCodec.ofIO((out,p) -> {
        out.writeLong(p.session);
        out.writeByte(p.index);
        out.writeByte(p.count);
        out.writeInt(p.size);
        out.write(p.digest);
        out.writeShort(p.body.length);
        out.write(p.body);
    },in -> {
        long session = in.readLong();
        int index = in.readUnsignedByte(), count = in.readUnsignedByte(), size = in.readInt();
        byte[] digest = new byte[32];
        in.readFully(digest);
        int length = in.readUnsignedShort();
        if (length > PAGE) throw new IOException("Oversized worldgen page");
        byte[] body = new byte[length];
        in.readFully(body);
        return new Page(session,index,count,size,digest,body);
    });

    static void register(PayloadRegistrar registrar) {
        registrar.configurationToClient(Page.ID,CODEC,(page,ctx) -> {
            var sync = ((PayloadSession.Context)ctx).worldgen();
            ctx.reply(sync.receive(page,RegistryLayout.local().digest()));
        });
        registrar.configurationToServer(Ack.ID,StreamCodec.ofIO((out,a) -> {
            out.writeLong(a.session);
            out.writeByte(a.index);
        },in -> new Ack(in.readLong(),in.readUnsignedByte())),(ack,ctx) -> {
            var next = ((PayloadSession.Context)ctx).worldgen().acknowledge(ack);
            if (next == null) ctx.finishCurrentTask(TASK);
            else ctx.reply(next);
        });
        registrar.largeClientbound().playToClient(Clientbound.ID,WorldgenStream.CHUNK,(msg,ctx) -> {
            var sync = ((PayloadSession.Context)ctx).worldgen();
            if (msg instanceof Switch change) {
                var ready = sync.install(change,ctx.player().dimension);
                if (ready != null) {
                    ((WorldgenChunkData.Listener)ctx.listener()).highway$clearColumns();
                    ctx.reply(ready);
                }
            } else {
                sync.stream.receive((WorldgenStream.Column)msg,ctx.player().worldObj,
                        (WorldgenChunkData.Listener)ctx.listener(),ctx::reply);
            }
        });
        registrar.playToServer(Serverbound.ID,WorldgenStream.REQUEST,(msg,ctx) -> {
            var sync = ((PayloadSession.Context)ctx).worldgen();
            if (msg instanceof Ready ready) sync.confirm(ready);
            else if (msg instanceof WorldgenActions.Action action)
                sync.stream.handle(action,(net.minecraft.ServerPlayer)ctx.player());
            else sync.stream.request((WorldgenStream.Request)msg,(net.minecraft.ServerPlayer)ctx.player());
        });
    }

    final WorldgenStream stream = new WorldgenStream();
    private long session,epoch;
    private int index;
    private byte[] bytes,digest;
    private WorldgenLayout layout;
    private Ready pending;
    WorldgenLayout layout() { return layout; }

    void configure(RegisterConfigurationTasksEvent event,Set<Identifier> config,Set<Identifier> play) throws IOException {
        var table = WorldgenLayout.snapshot();
        if (table.dimensions().isEmpty()) return;
        requireChannels(config,play);
        var encoded = table.encode(RegistryLayout.local().digest());
        event.register(new ConfigurationTask() {
            public Type type() { return TASK; }
            public void start(Consumer<CustomPacketPayload> sender) {
                sender.accept(begin(new SecureRandom().nextLong(1,Long.MAX_VALUE),table,encoded));
            }
        });
    }

    static void requireChannels(Set<Identifier> config,Set<Identifier> play) throws IOException {
        if (!config.containsAll(Set.of(Page.ID.id(),Ack.ID.id())) || !play.containsAll(Set.of(Switch.ID.id(),Ready.ID.id())))
            throw new IOException("This save requires Fish worldgen layout and chunk synchronization");
    }

    private static byte[] hash(byte[] data) {
        try { return MessageDigest.getInstance("SHA-256").digest(data); }
        catch (NoSuchAlgorithmException ex) { throw new AssertionError(ex); }
    }

    Page begin(long id,WorldgenLayout table,byte[] encoded) {
        if (session != 0) throw new IllegalStateException("Duplicate worldgen transfer");
        layout = table;
        session = id;
        bytes = encoded;
        digest = hash(bytes);
        return page();
    }

    private Page page() {
        return new Page(session,index,Math.ceilDiv(bytes.length,PAGE),bytes.length,digest,
                Arrays.copyOfRange(bytes,index*PAGE,Math.min(bytes.length,(index+1)*PAGE)));
    }

    Page acknowledge(Ack ack) {
        if (bytes == null || ack.session!=session || ack.index!=index)
            throw new IllegalStateException("Unexpected worldgen acknowledgement");
        if (++index*PAGE < bytes.length) return page();
        bytes = digest = null;
        return null;
    }

    Ack receive(Page p,byte[] registry) {
        if (session==0 && p.index==0) {
            session = p.session;
            bytes = new byte[p.size];
            digest = p.digest.clone();
        }
        if (bytes==null || session!=p.session || index!=p.index || bytes.length!=p.size || !Arrays.equals(digest,p.digest))
            throw new IllegalStateException("Unexpected worldgen page");
        System.arraycopy(p.body,0,bytes,index*PAGE,p.body.length);
        if (++index==p.count) {
            if (!Arrays.equals(digest,hash(bytes))) throw new IllegalStateException("Worldgen layout digest mismatch");
            try { layout = WorldgenLayout.decode(bytes,registry); }
            catch (IOException ex) { throw new UncheckedIOException(ex); }
            bytes = digest = null;
        }
        return new Ack(session,p.index);
    }

    Switch switchTo(int dimension) {
        if (layout == null || bytes != null) throw new IllegalStateException("Layout not established");
        stream.reset(null,null);
        pending = new Ready(session,++epoch,dimension);
        return new Switch(session,epoch,dimension);
    }

    Ready install(Switch msg,int current) {
        if (msg.session!=session || msg.epoch<=epoch) return null;
        if (layout==null || msg.dimension!=current || msg.epoch!=epoch+1)
            throw new IllegalStateException("Unexpected worldgen dimension");
        epoch = msg.epoch;
        var ready = new Ready(session,epoch,current);
        stream.reset(ready,layout);
        return ready;
    }

    void confirm(Ready msg) {
        if (msg.session!=session || msg.epoch<epoch) return;
        if (!msg.equals(pending)) throw new IllegalStateException("Unexpected worldgen ready");
        stream.reset(msg,layout);
        pending = null;
    }

    void clear() {
        bytes = digest = null;
        stream.reset(null,null);
        layout = null;
        pending = null;
        session = epoch = index = 0;
    }
}
