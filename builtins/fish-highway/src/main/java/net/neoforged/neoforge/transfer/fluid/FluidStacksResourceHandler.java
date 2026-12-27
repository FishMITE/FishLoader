package net.neoforged.neoforge.transfer.fluid;

import java.util.*;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.transfer.*;
import net.neoforged.neoforge.transfer.transaction.*;

public class FluidStacksResourceHandler implements ResourceHandler<FluidResource>, net.neoforged.neoforge.common.util.ValueIOSerializable {
    protected int capacity;
    private final Tank[] tanks;

    public FluidStacksResourceHandler(int size, int capacity) {
        TransferPreconditions.checkNonNegative(size);
        TransferPreconditions.checkNonNegative(capacity);
        this.capacity = capacity;
        tanks = new Tank[size];
        Arrays.setAll(tanks, Tank::new);
    }

    public FluidStacksResourceHandler(List<FluidStack> stacks, int capacity) {
        this(stacks.size(), capacity);
        for (int i = 0; i < size(); i++) tanks[i].state = SimpleFluidContent.copyOf(stacks.get(i));
    }

    private final class Tank extends SnapshotJournal<SimpleFluidContent> {
        final int index;
        SimpleFluidContent state = SimpleFluidContent.EMPTY;
        Tank(int index) { this.index = index; }
        protected SimpleFluidContent createSnapshot() { return state; }
        protected void revertToSnapshot(SimpleFluidContent snapshot) { state = snapshot; }
        protected void onRootCommit(SimpleFluidContent before) {
            if (!state.equals(before)) onContentsChanged(index, before.copy());
        }
    }

    public int size() { return tanks.length; }
    public FluidResource getResource(int index) { return tanks[index].state.resource(); }
    public long getAmountAsLong(int index) { return tanks[index].state.amount(); }
    public boolean isValid(int index, FluidResource resource) { return true; }
    protected int getCapacity(int index, FluidResource resource) { return capacity; }
    protected void onContentsChanged(int index, FluidStack previousContents) {}

    public long getCapacityAsLong(int index, FluidResource resource) {
        Objects.checkIndex(index, size());
        return resource.isEmpty() || isValid(index, resource) ? getCapacity(index, resource) : 0;
    }

    public int insert(int index, FluidResource resource, int amount, TransactionContext tx) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        var tank = tanks[index];
        if (!tank.state.isEmpty() && !tank.state.resource().equals(resource)) return 0;
        int accepted = Math.min(amount, getCapacityAsInt(index, resource) - tank.state.amount());
        if (accepted <= 0) return 0;
        tank.updateSnapshots(tx);
        tank.state = new SimpleFluidContent(resource, tank.state.amount() + accepted);
        return accepted;
    }

    public int extract(int index, FluidResource resource, int amount, TransactionContext tx) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        var tank = tanks[index];
        if (!tank.state.resource().equals(resource) || amount == 0) return 0;
        int taken = Math.min(amount, tank.state.amount());
        tank.updateSnapshots(tx);
        int left = tank.state.amount() - taken;
        tank.state = left == 0 ? SimpleFluidContent.EMPTY : new SimpleFluidContent(resource, left);
        return taken;
    }

    private void checkDirectWrite() {
        if (Transaction.getLifecycle() != Transaction.Lifecycle.NONE)
            throw new IllegalStateException("Use insert/extract during a transaction");
    }

    public void set(int index, FluidResource resource, int amount) {
        checkDirectWrite();
        var before = tanks[index].state;
        tanks[index].state = amount == 0 ? SimpleFluidContent.EMPTY : new SimpleFluidContent(resource, amount);
        onContentsChanged(index, before.copy());
    }

    public List<FluidStack> copyToList() {
        return Arrays.stream(tanks).map(tank -> tank.state.copy()).toList();
    }

    public void serialize(ValueOutput output) {
        output.store(SimpleFluidContent.CODEC.listOf().fieldOf("stacks"),
                Arrays.stream(tanks).map(tank -> tank.state).toList());
    }

    public void deserialize(ValueInput input) {
        checkDirectWrite();
        input.read(SimpleFluidContent.CODEC.listOf().fieldOf("stacks")).ifPresent(values -> {
            if (values.size() != size()) throw new IllegalArgumentException("Tank count mismatch");
            for (int i = 0; i < size(); i++) tanks[i].state = values.get(i);
        });
    }
}
