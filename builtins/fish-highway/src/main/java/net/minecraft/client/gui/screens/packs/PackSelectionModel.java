package net.minecraft.client.gui.screens.packs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackRepository;

public class PackSelectionModel {
    private final PackRepository repository;
    private final List<Pack> selected;
    private final List<Pack> unselected;
    private final Consumer<PackSelectionModel.EntryBase> onListChanged;
    private final Consumer<PackRepository> output;

    public PackSelectionModel(
        Consumer<PackSelectionModel.EntryBase> onListChanged, PackRepository repository, Consumer<PackRepository> output
    ) {
        this.onListChanged = onListChanged;
        this.repository = repository;
        // Neo: exclude hidden packs from the pack lists
        this.selected = new ArrayList<>(repository.getSelectedPacks().stream().filter(p -> !p.isHidden()).toList());
        Collections.reverse(this.selected);
        // Neo: exclude hidden packs from the pack lists
        this.unselected = new ArrayList<>(repository.getAvailablePacks().stream().filter(p -> !p.isHidden()).toList());
        this.unselected.removeAll(this.selected);
        this.output = output;
    }

    public Stream<PackSelectionModel.Entry> getUnselected() {
        return this.unselected.stream().map(x$0 -> new PackSelectionModel.UnselectedPackEntry(x$0));
    }

    public Stream<PackSelectionModel.Entry> getSelected() {
        return this.selected.stream().map(x$0 -> new PackSelectionModel.SelectedPackEntry(x$0));
    }

    private void updateRepoSelectedList() {
        this.repository.setSelected(this.selected.reversed().stream().map(Pack::getId).toList());
    }

    public void commit() {
        this.updateRepoSelectedList();
        this.output.accept(this.repository);
    }

    public void findNewPacks() {
        this.repository.reload();
        this.selected.removeIf(pack -> !this.repository.isAvailable(pack.getId()));
        this.selected.replaceAll(pack -> this.repository.getPack(pack.getId()));
        this.unselected.clear();
        // Neo: exclude hidden packs from the pack lists
        this.unselected.addAll(this.repository.getAvailablePacks().stream().filter(p -> !p.isHidden()).toList());
        this.unselected.removeAll(this.selected);
    }

    public interface Entry {
        PackCompatibility getCompatibility();

        String getId();

        boolean isFixedPosition();

        boolean isRequired();

        void select();

        void unselect();

        void moveUp();

        void moveDown();

        boolean isSelected();

        default boolean canSelect() {
            return !this.isSelected();
        }

        default boolean canUnselect() {
            return this.isSelected() && !this.isRequired();
        }

        boolean canMoveUp();

        boolean canMoveDown();
    }

    public abstract class EntryBase implements PackSelectionModel.Entry {
        private final Pack pack;

        public EntryBase(Pack pack) {
            this.pack = pack;
        }

        protected abstract List<Pack> getSelfList();

        protected abstract List<Pack> getOtherList();

        @Override
        public PackCompatibility getCompatibility() {
            return this.pack.getCompatibility();
        }

        @Override
        public String getId() {
            return this.pack.getId();
        }

        @Override
        public boolean isFixedPosition() {
            return this.pack.isFixedPosition();
        }

        @Override
        public boolean isRequired() {
            return this.pack.isRequired();
        }

        protected void toggleSelection() {
            this.getSelfList().remove(this.pack);
            this.pack.getDefaultPosition().insert(this.getOtherList(), this.pack, Pack::selectionConfig, true);
            PackSelectionModel.this.onListChanged.accept(this);
            PackSelectionModel.this.updateRepoSelectedList();
        }

        protected void move(int direction) {
            List<Pack> list = this.getSelfList();
            int currentPos = list.indexOf(this.pack);
            list.remove(currentPos);
            list.add(currentPos + direction, this.pack);
            PackSelectionModel.this.onListChanged.accept(this);
        }

        @Override
        public boolean canMoveUp() {
            List<Pack> list = this.getSelfList();
            int index = list.indexOf(this.pack);
            return !this.isFixedPosition() && index > 0 && !list.get(index - 1).isFixedPosition();
        }

        @Override
        public void moveUp() {
            if (this.canMoveUp()) this.move(-1);
        }

        @Override
        public boolean canMoveDown() {
            List<Pack> list = this.getSelfList();
            int index = list.indexOf(this.pack);
            return !this.isFixedPosition() && index >= 0 && index < list.size() - 1 && !list.get(index + 1).isFixedPosition();
        }

        @Override
        public void moveDown() {
            if (this.canMoveDown()) this.move(1);
        }
    }

    private class SelectedPackEntry extends PackSelectionModel.EntryBase {
        public SelectedPackEntry(Pack pack) {
            super(pack);
        }

        @Override
        protected List<Pack> getSelfList() {
            return PackSelectionModel.this.selected;
        }

        @Override
        protected List<Pack> getOtherList() {
            return PackSelectionModel.this.unselected;
        }

        @Override
        public boolean isSelected() {
            return true;
        }

        @Override
        public void select() {
        }

        @Override
        public void unselect() {
            if (this.canUnselect()) this.toggleSelection();
        }
    }

    private class UnselectedPackEntry extends PackSelectionModel.EntryBase {
        public UnselectedPackEntry(Pack pack) {
            super(pack);
        }

        @Override
        protected List<Pack> getSelfList() {
            return PackSelectionModel.this.unselected;
        }

        @Override
        protected List<Pack> getOtherList() {
            return PackSelectionModel.this.selected;
        }

        @Override
        public boolean isSelected() {
            return false;
        }

        @Override
        public void select() {
            this.toggleSelection();
        }

        @Override
        public void unselect() {
        }
    }
}
