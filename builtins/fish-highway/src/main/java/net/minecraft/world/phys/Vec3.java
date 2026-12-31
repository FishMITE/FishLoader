package net.minecraft.world.phys;

import net.minecraft.core.Vec3i;

/** Immutable positions retained across navigation ticks. R196 pooled vectors cannot be retained. */
public final class Vec3 {
    public static final Vec3 ZERO = new Vec3(0, 0, 0);
    public final double x, y, z;

    public Vec3(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public static Vec3 atBottomCenterOf(Vec3i pos) {
        return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
    }

    public static Vec3 atCenterOf(Vec3i pos) {
        return new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    public Vec3 add(Vec3 other) { return new Vec3(x + other.x, y + other.y, z + other.z); }
    public Vec3 vectorTo(Vec3 other) { return other.subtract(this); }
    public Vec3 multiply(double dx, double dy, double dz) { return new Vec3(x * dx, y * dy, z * dz); }
    public Vec3 subtract(Vec3 other) { return new Vec3(x - other.x, y - other.y, z - other.z); }
    public Vec3 scale(double factor) { return new Vec3(x * factor, y * factor, z * factor); }
    public double dot(Vec3 other) { return x * other.x + y * other.y + z * other.z; }
    public double lengthSqr() { return dot(this); }
    public double length() { return Math.sqrt(lengthSqr()); }
    public double distanceToSqr(Vec3 other) { return subtract(other).lengthSqr(); }
    public double distanceTo(Vec3 other) { return Math.sqrt(distanceToSqr(other)); }
    public boolean closerThan(Vec3 other, double distance) { return distanceToSqr(other) < distance * distance; }

    public Vec3 normalize() {
        double length = length();
        return length < 1.0E-4 ? ZERO : scale(1.0 / length);
    }
}
