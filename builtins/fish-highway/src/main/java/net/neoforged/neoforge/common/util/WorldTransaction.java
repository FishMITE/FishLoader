package net.neoforged.neoforge.common.util;

import java.util.List;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import org.moddedmite.fishloader.builtin.highway.game.events.WorldChanges;

/** Synchronous server-world edits. Close uncommitted scopes to undo them, innermost first. */
public interface WorldTransaction extends AutoCloseable {
    static WorldTransaction begin(World world) { return new WorldChanges(world); }

    /** Capture before mutating a tile's data in place. */
    void watch(BlockPos pos, int flags);
    /** Original snapshots for positions whose current state or serialized data differs. */
    List<BlockSnapshot> changes();
    void afterCommit(Runnable action);
    void afterRollback(Runnable action);
    enum State { OPEN, PREPARING, PUBLISHING, COMMITTED, ROLLED_BACK }
    State state();

    /** Changes are durable in memory. Never retry the action or refund its inputs. */
    final class PublicationException extends IllegalStateException {
        public PublicationException() { super("World committed with notification failures"); }
    }
    void commit();
    void rollback();
    @Override void close();
}
