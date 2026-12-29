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
    private record State(long watch,long seq,boolean preparing,boolean waiting) {}
    private final Map<Long,State> subscriptions = new HashMap<>();
    // WorldgenStream assigns monotonically increasing watch IDs on this ordered channel.
    // Only live coordinates need per-watch sequence numbers.
    private long highestWatch;
    private WorldgenSync.Ready current;
    int size() { return subscriptions.size(); }

    void reset(WorldgenSync.Ready next) {
        current = next;
        highestWatch = 0;
        subscriptions.clear();
    }

    long activeWatch(int x,int z) {
        var state = subscriptions.get((long)x<<32 | (z&0xffffffffL));
        return state==null || state.waiting || state.preparing ? 0 : state.watch;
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
        boolean fresh = old==null || h.watch!=old.watch;
        if (fresh) {
            if (h.watch<=highestWatch || old!=null && h.watch<old.watch) return Result.IGNORED;
            if (old==null && subscriptions.size()>=65536) throw new IllegalStateException("Too many active chunk subscriptions");
        } else if (h.seq<=old.seq) return Result.IGNORED;
        if (h.kind!=Kind.FULL && h.kind!=Kind.DROP) {
            if (!fresh && old.waiting) return Result.IGNORED;
            long seq = fresh || old.preparing ? 0 : old.seq;
            if (seq==0 || h.base!=seq) {
                subscriptions.put(key,new State(h.watch,seq,false,true));
                highestWatch = Math.max(highestWatch,h.watch);
                return Result.RESYNC;
            }
        }
        // A nested DROP must invalidate even a first FULL (absent -> absent).
        var token = fresh ? new State(h.watch,0,true,false) : old;
        if (fresh) subscriptions.put(key,token);
        try {
            var commit = prepare.get();
            if (scope!=current || subscriptions.get(key)!=token) return Result.IGNORED;
            if (commit==null) {
                if (h.kind==Kind.FULL || h.kind==Kind.DROP)
                    throw new IllegalStateException("Missing snapshot commit");
                subscriptions.put(key,new State(h.watch,old.seq,false,true));
                return Result.RESYNC;
            }
            commit.run();
            if (scope!=current || subscriptions.get(key)!=token) return Result.IGNORED;
            highestWatch = Math.max(highestWatch,h.watch);
            if (h.kind==Kind.DROP) subscriptions.remove(key);
            else subscriptions.put(key,new State(h.watch,h.seq,false,false));
            return Result.APPLIED;
        } finally {
            if (fresh && scope==current && subscriptions.get(key)==token) {
                if (old==null) subscriptions.remove(key);
                else subscriptions.put(key,old);
            }
        }
    }
}
