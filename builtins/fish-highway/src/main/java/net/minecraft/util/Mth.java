package net.minecraft.util;

public final class Mth {
    private static final float[] SIN = new float[65536];
    static {
        for (int i = 0; i < SIN.length; i++) {
            SIN[i] = (float)Math.sin(i / 10430.378350470453);
        }

        SIN[0] = 0.0F;
        SIN[16384] = 1.0F;
        SIN[32768] = 0.0F;
        SIN[49152] = -1.0F;
    }

    public static float sin(double i) {
        return i >= 0.0 ? SIN[(int)((long)(i * 10430.378350470453 + 0.5) & 65535L)] : -SIN[(int)((long)(-i * 10430.378350470453 + 0.5) & 65535L)];
    }

    public static float cos(double i) {
        return i >= 0.0
            ? SIN[(int)((long)(i * 10430.378350470453 + 16384.0 + 0.5) & 65535L)]
            : SIN[(int)((long)(-i * 10430.378350470453 + 16384.0 + 0.5) & 65535L)];
    }

    public static float abs(float v) {
        return Math.abs(v);
    }

    public static int floor(double v) {
        return (int)Math.floor(v);
    }

    public static double clampedMap(double value, double fromMin, double fromMax, double toMin, double toMax) {
        double alpha = (value - fromMin) / (fromMax - fromMin);
        return alpha < 0 ? toMin : alpha > 1 ? toMax : toMin + alpha * (toMax - toMin);
    }

    private Mth() {}

    public static int nextInt(RandomSource random, int minInclusive, int maxInclusive) {
        return minInclusive >= maxInclusive ? minInclusive : random.nextInt(maxInclusive - minInclusive + 1) + minInclusive;
    }

    public static int randomBetweenInclusive(RandomSource random, int min, int maxInclusive) {
        return random.nextInt(maxInclusive - min + 1) + min;
    }

    public static float randomBetween(RandomSource random, float min, float maxExclusive) {
        return random.nextFloat() * (maxExclusive - min) + min;
    }

    public static float normal(RandomSource random, float mean, float deviation) {
        return mean + (float)random.nextGaussian() * deviation;
    }

    public static int ceil(float v) {
        return (int)Math.ceil(v);
    }

    public static boolean isMultipleOf(int dividend, int divisor) {
        return dividend % divisor == 0;
    }

    public static float wrapDegrees(float angle) {
        float normalizedAngle = angle % 360.0F;
        if (normalizedAngle >= 180.0F) {
            normalizedAngle -= 360.0F;
        }

        if (normalizedAngle < -180.0F) {
            normalizedAngle += 360.0F;
        }

        return normalizedAngle;
    }

    public static float degreesDifference(float fromAngle, float toAngle) {
        return wrapDegrees(toAngle - fromAngle);
    }

    public static float rotateIfNecessary(float baseAngle, float targetAngle, float maxAngleDiff) {
        float deltaAngle = degreesDifference(baseAngle, targetAngle);
        float deltaAngleClamped = Math.clamp(deltaAngle, -maxAngleDiff, maxAngleDiff);
        return targetAngle - deltaAngleClamped;
    }
    public static float lerp(float alpha, float from, float to) {
        return from + alpha * (to - from);
    }

    public static int lerpInt(float alpha, int from, int to) {
        return from + floor(alpha * (to - from));
    }
    public static float square(float value) { return value * value; }
    public static float cube(float value) { return value * value * value; }
}
