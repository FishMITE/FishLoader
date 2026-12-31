package net.minecraft.server.packs.repository;

import com.mojang.serialization.Dynamic;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.world.flag.FeatureFlagSet;

/** Pack identity is the repository ID until R196 can represent PackLocationInfo and chat links. */
public class Pack {
    private final String id;
    private final Pack.ResourcesSupplier resources;
    private final Pack.Metadata metadata;
    private final PackSelectionConfig selectionConfig;
    private final List<Pack> children;

    public Pack(String id, Pack.ResourcesSupplier resources, Pack.Metadata metadata, PackSelectionConfig selectionConfig) {
        this(id, resources, metadata, selectionConfig, List.of());
    }

    /// Neo: internal constructor for handling hidden packs
    private Pack(String id, Pack.ResourcesSupplier resources, Pack.Metadata metadata, PackSelectionConfig selectionConfig, List<Pack> children) {
        List<Pack> flattenedChildren = new java.util.ArrayList<>();
        List<Pack> remainingChildren = children;
        // Neo: recursively flatten children
        while (!remainingChildren.isEmpty()) {
            List<Pack> oldChildren = remainingChildren;
            remainingChildren = new java.util.ArrayList<>();
            for (Pack child : oldChildren) {
                // Neo: adapts the child pack with the following changes:
                // - Must be hidden
                // - Must have no children
                Pack adaptedChild = new Pack(
                        child.id,
                        child.resources,
                        new Metadata(child.metadata.description, child.metadata.compatibility, child.metadata.requestedFeatures, child.metadata.overlays, true),
                        new PackSelectionConfig(false, child.selectionConfig.defaultPosition(), child.selectionConfig.fixedPosition()),
                        List.of()
                );
                flattenedChildren.add(adaptedChild);
                remainingChildren.addAll(child.getChildren());
            }
        }
        this.children = List.copyOf(flattenedChildren);
        this.id = java.util.Objects.requireNonNull(id);
        this.resources = resources;
        this.metadata = metadata;
        this.selectionConfig = selectionConfig;
    }

    public PackCompatibility getCompatibility() {
        return this.metadata.compatibility();
    }

    public FeatureFlagSet getRequestedFeatures() {
        return this.metadata.requestedFeatures();
    }

    public PackMetadataResources openMetadata() {
        return this.resources.openMetadata(this.id);
    }

    public Stream<PackResources> open() {
        return this.resources.openResources(this.id, this.metadata);
    }

    public String getId() {
        return this.id;
    }

    public PackSelectionConfig selectionConfig() {
        return this.selectionConfig;
    }

    public boolean isRequired() {
        return this.selectionConfig.required();
    }

    public boolean isFixedPosition() {
        return this.selectionConfig.fixedPosition();
    }

    public Pack.Position getDefaultPosition() {
        return this.selectionConfig.defaultPosition();
    }

    /// Neo: {@return whether this pack is hidden}
    public boolean isHidden() {
        return this.metadata.isHidden();
    }

    /// Neo: {@return the child packs of this pack}
    public List<Pack> getChildren() {
        return this.children;
    }

    /// Neo: {@return a stream of this pack and its children}
    public java.util.stream.Stream<Pack> streamSelfAndChildren() {
        return java.util.stream.Stream.concat(java.util.stream.Stream.of(this), this.children.stream());
    }

    /// Neo: {@return a copy of the pack with the provided children in place of any children this pack currently has}
    public Pack withChildren(List<Pack> children) {
        return new Pack(this.id, this.resources, this.metadata, this.selectionConfig, children);
    }

    /// Neo: {@return a copy of the pack that is hidden}
    public Pack hidden() {
        return new Pack(
                this.id,
                this.resources,
                new Metadata(this.metadata.description, this.metadata.compatibility, this.metadata.requestedFeatures, this.metadata.overlays, true),
                new PackSelectionConfig(this.selectionConfig.required(), this.selectionConfig.defaultPosition(), this.selectionConfig.fixedPosition()),
                this.children
        );
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        } else {
            return o instanceof Pack that ? this.id.equals(that.id) : false;
        }
    }

    @Override
    public int hashCode() {
        return this.id.hashCode();
    }

    // Keep the complete description tree. Component rendering is a separate host concern.
    public record Metadata(Dynamic<?> description, PackCompatibility compatibility, FeatureFlagSet requestedFeatures,
                           List<String> overlays, boolean isHidden) {
        public Metadata {
            overlays = List.copyOf(overlays);
        }
    }

    public enum Position {
        TOP,
        BOTTOM;

        public <T> int insert(List<T> list, T value, Function<T, PackSelectionConfig> converter, boolean reverse) {
            Pack.Position self = reverse ? this.opposite() : this;
            if (self == BOTTOM) {
                int index;
                for (index = 0; index < list.size(); index++) {
                    PackSelectionConfig pack = converter.apply(list.get(index));
                    if (!pack.fixedPosition() || pack.defaultPosition() != this) {
                        break;
                    }
                }

                list.add(index, value);
                return index;
            } else {
                int index;
                for (index = list.size() - 1; index >= 0; index--) {
                    PackSelectionConfig pack = converter.apply(list.get(index));
                    if (!pack.fixedPosition() || pack.defaultPosition() != this) {
                        break;
                    }
                }

                list.add(index + 1, value);
                return index + 1;
            }
        }

        public Pack.Position opposite() {
            return this == TOP ? BOTTOM : TOP;
        }
    }

    public interface ResourcesSupplier {
        PackMetadataResources openMetadata(String id);

        Stream<PackResources> openResources(String id, Pack.Metadata metadata);
    }
}
