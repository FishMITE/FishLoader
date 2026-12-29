package net.minecraft.world.entity;

/** Dimensions passed to R196's bounding box update. */
public record EntityDimensions(float width, float height) {
    public EntityDimensions {
        if (!Float.isFinite(width) || !Float.isFinite(height) || width < 0 || height < 0)
            throw new IllegalArgumentException("Invalid entity dimensions");
    }

    public EntityDimensions scale(float factor) { return new EntityDimensions(width * factor, height * factor); }
}
