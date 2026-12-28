package org.moddedmite.fishloader.builtin.highway.game.network;

import java.util.*;
import java.util.function.Supplier;

/** Client game-thread sequencing. Preparing a detached update may pump another packet. */
final class ChunkSubscriptions {
    enum Kind { FULL, DELTA, LIGHT, BIOMES, DROP }
    enum Result { APPLIED, IGNORED, RESYNC }
    record Header(Kind kind,long session,long epoch,int dimension,int x,int z,long watch,long seq,long base) {
        Header {
            Objects.requireNonNull(kind);
            if (session<=0 || epoch<=0 || watch<=0 || seq<=0 || base<0
                    || (kind==Kind.FULL || kind==Kind.DROP ? base!=0 : seq-1!=base))
                throw new IllegalArgumentException("Invalid worldgen sequence");
        }
    }
    private record State(long watch,long seq,boolean dropped,boolean waiting) {}
    private final Map<Long,State> subscriptions = new HashMap<>();
    private WorldgenSync.Ready current;

    void reset(WorldgenSync.Ready next) {
        current = next;
        subscriptions.clear();
    }

    long activeWatch(int x,int z) {
        var state = subscriptions.get((long)x<<32 | (z&0xffffffffL));
        return state==null || state.waiting || state.dropped ? 0 : state.watch;
    }

    long sequence(Header h) {
        var state = subscriptions.get((long)h.x<<32 | (h.z&0xffffffffL));
        return state==null || state.watch!=h.watch ? 0 : state.seq;
    }

    Result apply(Header h,Supplier<Runnable> prepare) {
        var scope = current;
        if (scope==null || scope.session()!=h.session || scope.epoch()!=h.epoch || scope.dimension()!=h.dimension)
            return Result.IGNORED;
        long key = (long)h.x<<32 | (h.z&0xffffffffL);
        var old = subscriptions.get(key);
        if (old!=null && (h.watch<old.watch || h.watch==old.watch && (old.dropped || h.seq<=old.seq)))
            return Result.IGNORED;
        if (old==null && subscriptions.size()>=65536) throw new IllegalStateException("Too many chunk subscriptions");
        if (h.kind!=Kind.FULL && h.kind!=Kind.DROP) {
            if (old!=null && h.watch==old.watch && old.waiting) return Result.IGNORED;
            long seq = old!=null && h.watch==old.watch ? old.seq : 0;
            if (seq==0 || h.base!=seq) {
                subscriptions.put(key,new State(h.watch,seq,false,true));
                return Result.RESYNC;
            }
        }
        var commit = prepare.get();
        if (scope!=current || subscriptions.get(key)!=old) return Result.IGNORED;
        if (commit==null) {
            if (old==null || h.kind==Kind.FULL || h.kind==Kind.DROP)
                throw new IllegalStateException("Missing snapshot commit");
            subscriptions.put(key,new State(h.watch,old.seq,false,true));
            return Result.RESYNC;
        }
        commit.run();
        subscriptions.put(key,new State(h.watch,h.seq,h.kind==Kind.DROP,false));
        return Result.APPLIED;
    }
}
