package net.neoforged.neoforge.transfer;

import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.*;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

class TransferTest {
    enum Kind implements Resource {
        EMPTY, WATER;
        public boolean isEmpty() { return this == EMPTY; }
    }

    static class Tank extends SnapshotJournal<Integer> implements ResourceHandler<Kind> {
        int amount;
        int commits;

        Tank(int amount) { this.amount = amount; }
        protected Integer createSnapshot() { return amount; }
        protected void revertToSnapshot(Integer before) { amount = before; }
        protected void onRootCommit(Integer before) { commits++; }
        public int size() { return 1; }
        public Kind getResource(int index) { return amount == 0 ? Kind.EMPTY : Kind.WATER; }
        public long getCapacityAsLong(int index, Kind resource) { return 10; }
        public long getAmountAsLong(int index) { return amount; }
        public boolean isValid(int index, Kind resource) { return resource == Kind.WATER; }

        public int insert(int index, Kind resource, int count, TransactionContext tx) {
            int accepted = Math.min(count, 10 - amount);
            updateSnapshots(tx);
            amount += accepted;
            return accepted;
        }

        public int extract(int index, Kind resource, int count, TransactionContext tx) {
            int taken = Math.min(count, amount);
            updateSnapshots(tx);
            amount -= taken;
            return taken;
        }
    }

    @Test void partialTransferBelongsToParent() {
        var from = new Tank(8);
        var to = new Tank(7);
        try (var root = Transaction.openRoot()) {
            assertEquals(3, ResourceHandlerUtil.move(from, to, r -> true, 8, root));
            assertEquals(5, from.amount);
            assertEquals(10, to.amount);
            assertEquals(0, to.commits);
        }
        assertEquals(8, from.amount);
        assertEquals(7, to.amount);
        assertEquals(0, from.commits);
        assertEquals(3, ResourceHandlerUtil.moveFirst(from, to, r -> true, 8, null).amount());
        assertEquals(1, from.commits);
        assertEquals(1, to.commits);
    }

    @Test void failedInsertRollsBackBothSides() {
        var source = new Tank(9);
        var target = new Tank(0) {
            public int insert(int index, Kind resource, int count, TransactionContext tx) {
                super.insert(index, resource, count, tx);
                throw new IllegalArgumentException();
            }
        };
        assertThrows(IllegalStateException.class,
                () -> ResourceHandlerUtil.move(source, target, r -> true, 4, null));
        assertEquals(0, target.amount);
        assertEquals(9, source.amount);
        assertEquals(Transaction.Lifecycle.NONE, Transaction.getLifecycle());
    }

    @Test void stackingRangeAndFilter() {
        var a = new Tank(0);
        var b = new Tank(7);
        var both = new CombinedResourceHandler<>(a, b);
        var source = new InfiniteResourceHandler<>(Kind.WATER);
        assertEquals(0, ResourceHandlerUtil.move(source, both, r -> false, 2, null));
        assertEquals(4, ResourceHandlerUtil.moveStacking(source, both, r -> true, 4, null));
        assertEquals(1, a.amount);
        assertEquals(10, b.amount);
        var range = RangedResourceHandler.ofSingleIndex(both, 1);
        assertEquals(0, ResourceHandlerUtil.move(source, range, r -> true, 2, null));
        assertThrows(IndexOutOfBoundsException.class, () -> range.getResource(1));
    }

    @Test void transactionOwnershipAndLifetime() {
        var tank = new Tank(2);
        var old = Transaction.openRoot();
        old.close();
        try (var root = Transaction.openRoot()) {
            assertThrows(IllegalStateException.class, old::commit);
            assertThrows(IllegalStateException.class, Transaction::openRoot);
            CompletableFuture.runAsync(() -> assertThrows(IllegalStateException.class, root::commit)).join();
            tank.updateSnapshots(root);
            try (var child = Transaction.open(root)) {
                assertThrows(IllegalStateException.class, root::commit);
                assertThrows(IllegalStateException.class, () -> tank.updateSnapshots(root));
                tank.insert(Kind.WATER, 3, child);
            }
            assertEquals(2, tank.amount);
            root.commit();
        }
        assertThrows(IllegalStateException.class, old::commit);
    }

    @Test void reentrantCommitCoalescesNullSnapshots() {
        int[] calls = {0};
        var second = new RootCommitJournal(() -> calls[0]++);
        var first = new RootCommitJournal(() -> {
            assertEquals(Transaction.Lifecycle.ROOT_CLOSING, Transaction.getLifecycle());
            try (var next = Transaction.openRoot()) {
                second.updateSnapshots(next);
                next.commit();
            }
        });
        try (var tx = Transaction.openRoot()) {
            first.updateSnapshots(tx);
            second.updateSnapshots(tx);
            tx.commit();
        }
        assertEquals(1, calls[0]);
    }

    @Test void laterFailureCancelsEarlierSlots() {
        var first = new Tank(2);
        var second = new Tank(4) {
            public int extract(int index, Kind resource, int count, TransactionContext tx) {
                throw new IllegalArgumentException();
            }
        };
        var source = new CombinedResourceHandler<>(first, second);
        var target = new Tank(0);
        assertThrows(IllegalStateException.class,
                () -> ResourceHandlerUtil.moveFirst(source, target, r -> true, 6, null));
        assertEquals(2, first.amount);
        assertEquals(0, target.amount);
        assertEquals(0, first.commits);
    }
}
