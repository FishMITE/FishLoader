package net.minecraft.advancements;

import com.google.common.collect.Iterables;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;

public class AdvancementTree {
    private static final System.Logger LOGGER = System.getLogger(AdvancementTree.class.getName());
    private final Map<Identifier, AdvancementNode> nodes = new Object2ObjectLinkedOpenHashMap<>();

    private void remove(AdvancementNode node) {
        for (AdvancementNode child : node.children()) {
            this.remove(child);
        }

        LOGGER.log(System.Logger.Level.DEBUG, "Forgot about advancement {0}", node.holder());
        this.nodes.remove(node.holder().id());
    }

    public void remove(Set<Identifier> ids) {
        for (Identifier id : ids) {
            AdvancementNode advancement = this.nodes.get(id);
            if (advancement == null) {
                LOGGER.log(System.Logger.Level.WARNING, "Told to remove advancement {0} but I don't know what that is", id);
            } else {
                this.remove(advancement);
            }
        }
    }

    public void addAll(Iterable<AdvancementHolder> advancements) {
        List<AdvancementHolder> advancementsToAdd = new ArrayList<>();
        advancements.forEach(advancementsToAdd::add);

        while (!advancementsToAdd.isEmpty()) {
            if (!advancementsToAdd.removeIf(this::tryInsert)) {
                LOGGER.log(System.Logger.Level.ERROR, "Couldn't load advancements: {0}", advancementsToAdd);
                break;
            }
        }

        LOGGER.log(System.Logger.Level.DEBUG, "Loaded {0} advancements", this.nodes.size());
    }

    private boolean tryInsert(AdvancementHolder holder) {
        Identifier parentId = holder.value().parent().orElse(null);
        AdvancementNode parentNode;
        if (parentId != null) {
            parentNode = this.nodes.get(parentId);
            if (parentNode == null) {
                return false;
            }
        } else {
            parentNode = null;
        }

        AdvancementNode node = new AdvancementNode(holder, parentNode);
        if (parentNode != null) {
            parentNode.addChild(node);
        }

        this.nodes.put(holder.id(), node);
        return true;
    }

    public void clear() {
        this.nodes.clear();
    }

    public Iterable<AdvancementNode> roots() {
        return Iterables.filter(this.nodes(), AdvancementNode::isRoot);
    }

    public Iterable<AdvancementNode> tasks() {
        return Iterables.filter(this.nodes(), AdvancementNode::isTask);
    }

    public Collection<AdvancementNode> nodes() {
        return this.nodes.values();
    }

    public AdvancementNode get(Identifier id) {
        return this.nodes.get(id);
    }

    public AdvancementNode get(AdvancementHolder advancement) {
        return this.nodes.get(advancement.id());
    }

    public void repositionNodes() {
        for (AdvancementNode root : this.roots()) {
            if (root.holder().value().display().isPresent()) {
                TreeNodePosition.run(root);
            }
        }
    }
}
